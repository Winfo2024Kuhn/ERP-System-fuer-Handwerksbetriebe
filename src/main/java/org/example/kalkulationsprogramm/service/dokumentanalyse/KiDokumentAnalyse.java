package org.example.kalkulationsprogramm.service.dokumentanalyse;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;

import org.example.kalkulationsprogramm.domain.AusgelesenePosition;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.service.LieferantDokumentPositionLeser;
import org.example.kalkulationsprogramm.service.LieferantDokumentPositionLeser.KiAntwort;
import org.example.kalkulationsprogramm.service.LieferantDokumentPositionService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/** Liest einen Beleg per KI aus: erster Versuch, Nachversuche und Prüfmarke, wenn Pflichtangaben fehlen. */
@Slf4j
@Component
@RequiredArgsConstructor
public class KiDokumentAnalyse {

    private final DokumentKiAufruf kiAufruf;
    private final KiAntwortLeser antwortLeser;
    private final LieferantDokumentPositionLeser positionLeser;
    private final ObjectMapper objectMapper;

    /**
     * Fallback: Analyse per KI mit Validierung und Retry bei unvollständigen
     * Daten. Bei fehlgeschlagener Validierung wird das Dokument trotzdem
     * gespeichert,
     * aber mit manuellePruefungErforderlich=true markiert.
     */
    public LieferantGeschaeftsdokument analysierePerKi(LieferantDokument dokument, Path dateiPfad) {
        // Ein Dokument mit Fachtyp (z. B. von Hand als Rechnung/Zeugnis eingestuft) darf
        // durch ein „Sonstiges“ der KI nicht seine Daten verlieren – dort bleibt der
        // alte Weg: Nachversuch, sonst Fehlschlag, und der Bestand bleibt stehen.
        LieferantDokumentTyp typ = dokument != null ? dokument.getTyp() : null;
        boolean sonstigesDarfAbkuerzen = typ == null || typ == LieferantDokumentTyp.SONSTIG;
        return analysierePerKi(dateiPfad, AnalyseDateiZugriff.mimeTyp(dokument.getEffektiverDateiname()),
                dokument != null ? dokument.getId() : null,
                sonstigesDarfAbkuerzen);
    }

    /**
     * @param sonstigesDarfAbkuerzen erkennt die KI klar „Sonstiges“, gilt das als Ergebnis
     *                               (ein Aufruf, keine Prüfung) – nur für neue Dokumente und
     *                               solche, die selbst noch „Sonstiges“ sind
     */
    public LieferantGeschaeftsdokument analysierePerKi(Path dateiPfad, String mimeType, Long docIdForLog,
            boolean sonstigesDarfAbkuerzen) {
        try {
            byte[] bytes = Files.readAllBytes(dateiPfad);
            // mimeType ist bereits übergeben

            // Erster Versuch mit Standard-Model (Retry-Logik ist in rufDokumentAnalyse eingebaut)
            KiAntwort ersteAntwort = kiAufruf.rufDokumentAnalyseMitStatus(bytes, mimeType, false, false);
            String jsonResponse = ersteAntwort != null ? ersteAntwort.text() : null;
            // true, sobald die verwendete Antwort ohne Positionen angefordert wurde
            boolean ohnePositionen = false;
            if (jsonResponse == null) {
                log.warn(
                        "[KI-Analyse] Keine API-Antwort für Dokument {} - erstelle leeres Geschäftsdokument zur manuellen Prüfung",
                        docIdForLog);
                // Erstelle leeres Geschäftsdokument mit Flag für manuelle Prüfung
                LieferantGeschaeftsdokument emptyResult = new LieferantGeschaeftsdokument();
                // emptyResult.setDokument(dokument); // NICHT SETZEN, da wir noch kein Dokument
                // haben!
                emptyResult.setManuellePruefungErforderlich(true);
                emptyResult.setDatenquelle("AI_FAILED");
                emptyResult.setAnalysiertAm(LocalDateTime.now());
                return emptyResult;
            }

            // Prüfe ob JSON abgeschnitten wurde (häufig bei vielen Artikelpositionen).
            // Der Anbieter meldet das selbst (abgeschnitten); die Klammerprüfung bleibt als Rückfall.
            boolean jsonTruncated = ersteAntwort.abgeschnitten() || isJsonTruncated(jsonResponse);
            if (jsonTruncated) {
                log.warn(
                        "[KI-Analyse] JSON-Antwort wurde abgeschnitten für Dokument {}. Kopfdaten ohne Positionen, Positionen seitenweise...",
                        docIdForLog);
                // Retry mit Flag um Artikelpositionen zu überspringen
                jsonResponse = kiAufruf.rufDokumentAnalyse(bytes, mimeType, false, true); // skipArtikelPositionen=true
                if (jsonResponse == null || isJsonTruncated(jsonResponse)) {
                    log.warn("[KI-Analyse] Auch vereinfachte Anfrage abgeschnitten - versuche Pro-Model...");
                    jsonResponse = kiAufruf.rufDokumentAnalyse(bytes, mimeType, true, true); // Pro-Model + skipArtikelPositionen
                }
                ohnePositionen = true;
            }

            LieferantGeschaeftsdokument result = antwortLeser.mapJsonToData(jsonResponse);

            // „Sonstiges“ (Widerrufsbelehrung, AGB …) ist erkannt, nicht kaputt
            if (result == null && sonstigesDarfAbkuerzen && antwortLeser.istKlaresSonstiges(jsonResponse)) {
                log.info("[KI-Analyse] Dokument {} ist kein Geschäftsdokument - als Sonstiges ohne Prüfung",
                        docIdForLog);
                return KiAntwortLeser.sonstigesErgebnis(jsonResponse);
            }

            // Wenn Parsing fehlgeschlagen, prüfe ob JSON abgeschnitten und retry
            if (result == null) {
                if (isJsonTruncated(jsonResponse)) {
                    log.warn(
                            "[KI-Analyse] JSON nach wie vor abgeschnitten - versuche nochmal mit Pro-Model ohne Artikel...");
                    jsonResponse = kiAufruf.rufDokumentAnalyse(bytes, mimeType, true, true);
                    result = jsonResponse != null ? antwortLeser.mapJsonToData(jsonResponse) : null;
                    ohnePositionen = true;
                } else {
                    // isJsonTruncated() kann false-negative liefern wenn die KI beim Ausgabelimit
                    // eine schließende } anhängt, der JSON-Inhalt aber intern unvollständig ist.
                    // In diesem Fall noch einmal mit Pro-Model versuchen.
                    log.warn(
                            "[KI-Analyse] JSON-Parsing fehlgeschlagen für Dokument {} trotz scheinbar vollständiger Antwort - Pro-Model Fallback...",
                            docIdForLog);
                    KiAntwort proAntwort = kiAufruf.rufDokumentAnalyseMitStatus(bytes, mimeType, true, false);
                    if (proAntwort != null && !proAntwort.abgeschnitten()) {
                        result = antwortLeser.mapJsonToData(proAntwort.text());
                        ohnePositionen = false;
                    }
                }

                if (result == null) {
                    log.warn(
                            "[KI-Analyse] JSON-Parsing fehlgeschlagen für Dokument {} - erstelle zur manuellen Prüfung",
                            docIdForLog);
                    result = new LieferantGeschaeftsdokument();
                    result.setManuellePruefungErforderlich(true);
                    result.setDatenquelle("AI_PARSE_FAILED");
                    result.setAiRawJson(jsonResponse);
                    result.setAnalysiertAm(LocalDateTime.now());
                    return result;
                }
            }

            // Validiere die extrahierten Daten gegen die Pflichtfelder des von der KI erkannten Typs
            // (ohne erkannten Typ oder bei „Sonstiges“: allgemein auf Dokumentnummer)
            boolean validierungBestanden = PflichtfelderPruefung.validiereGeschaeftsdaten(result,
                    PflichtfelderPruefung.pruefTyp(result));

            if (!validierungBestanden && !kiAufruf.hatEigenesProModel()) {
                // Pro-Model ist auf dasselbe Model konfiguriert: ein zweiter, identischer Aufruf
                // (temperature 0) liefert dasselbe Ergebnis und kostet nur Zeit und Geld.
                log.warn(
                        "[KI-Analyse] Datenvalidierung fehlgeschlagen für Dokument {} (Typ {}) - markiere zur manuellen Prüfung (kein eigenes Pro-Model konfiguriert)",
                        docIdForLog, result.getDetectedTyp());
                result.setManuellePruefungErforderlich(true);
            } else if (!validierungBestanden) {
                log.warn(
                        "[KI-Analyse] Datenvalidierung fehlgeschlagen für Dokument {} (Typ {}). Versuche mit Pro-Model...",
                        docIdForLog, result.getDetectedTyp());

                // Retry mit Pro-Model; eine abgeschnittene Antwort hätte eine halbe Positionsliste
                KiAntwort proAntwort = kiAufruf.rufDokumentAnalyseMitStatus(bytes, mimeType, true, false);
                jsonResponse = proAntwort != null && !proAntwort.abgeschnitten() ? proAntwort.text() : null;
                if (jsonResponse != null) {
                    LieferantGeschaeftsdokument retryResult = antwortLeser.mapJsonToData(jsonResponse);
                    if (retryResult != null && PflichtfelderPruefung.validiereGeschaeftsdaten(retryResult,
                            PflichtfelderPruefung.pruefTyp(retryResult))) {
                        log.info("[KI-Analyse] Pro-Model erfolgreich - Datenvalidierung bestanden");
                        retryResult.setManuellePruefungErforderlich(false);
                        return retryResult;
                    }
                    // Pro-Model hat auch nicht alle Daten - benutze das bessere Ergebnis
                    if (retryResult != null) {
                        result = retryResult;
                        ohnePositionen = false;
                    }
                }

                // Beide Models konnten nicht alle Pflichtfelder extrahieren - Flag setzen
                log.warn(
                        "[KI-Analyse] Auch Pro-Model konnte keine vollständigen Daten extrahieren - markiere zur manuellen Prüfung");
                result.setManuellePruefungErforderlich(true);
            } else {
                // Validierung bestanden
                result.setManuellePruefungErforderlich(false);
            }

            if (ohnePositionen) {
                ergaenzePositionenSeitenweise(result, bytes, mimeType, docIdForLog);
            }
            return result;

        } catch (Exception e) {
            // Nur ID und Fehlerart: Lesefehler nennen Serverpfad und Dateinamen.
            log.error("KI-Analyse fehlgeschlagen für Dokument {}: {}", docIdForLog, e.getClass().getSimpleName());
            // Auch bei Exception: Dokument mit Flag erstellen
            LieferantGeschaeftsdokument errorResult = new LieferantGeschaeftsdokument();
            errorResult.setManuellePruefungErforderlich(true);
            errorResult.setDatenquelle("AI_ERROR");
            errorResult.setAnalysiertAm(LocalDateTime.now());
            return errorResult;
        }
    }

    /**
     * Die Kopfdaten kamen ohne Positionen (Antwort war zu lang). Statt sie ganz
     * wegzulassen, liest der {@link LieferantDokumentPositionLeser} sie
     * seitenweise nach und schreibt sie in die KI-Antwort – dort liest sie auch
     * die Preisübernahme. Gelingt das nicht vollständig, bleibt es bei "nicht
     * ausgelesen" ({@code null}); eine halbe Liste wird nie gespeichert.
     */
    private void ergaenzePositionenSeitenweise(LieferantGeschaeftsdokument gd, byte[] bytes, String mimeType,
            Long docIdForLog) {
        gd.setAusgelesenePositionen(null);
        if (!LieferantDokumentPositionService.hatPositionen(gd.getDetectedTyp())) {
            return;
        }
        List<AusgelesenePosition> positionen =
                positionLeser.leseSeitenweise(bytes, mimeType, kiAufruf::rufNurPositionen);
        if (positionen == null) {
            log.warn("[KI-Analyse] Positionen für Dokument {} nicht vollständig lesbar – später nachlesbar",
                    docIdForLog);
            return;
        }
        String mitPositionen = LieferantDokumentPositionService.mitPositionen(gd.getAiRawJson(), positionen,
                objectMapper);
        if (mitPositionen != null) {
            gd.setAiRawJson(mitPositionen);
        }
        gd.setAusgelesenePositionen(positionen);
        log.info("[KI-Analyse] Dokument {}: {} Positionen seitenweise gelesen", docIdForLog, positionen.size());
    }

    /**
     * Prüft ob ein JSON-String abgeschnitten wurde (unvollständig ist).
     * Das passiert wenn die API-Antwort das maxOutputTokens-Limit erreicht.
     */
    static boolean isJsonTruncated(String json) {
        if (json == null || json.isBlank()) {
            return true;
        }
        String trimmed = json.trim();
        // Gültiges JSON muss mit } oder ] enden
        if (!trimmed.endsWith("}") && !trimmed.endsWith("]")) {
            return true;
        }
        // Zusätzlich: Prüfe ob Klammern balanciert sind
        int openBraces = 0;
        int openBrackets = 0;
        boolean inString = false;
        char prevChar = 0;
        for (char c : trimmed.toCharArray()) {
            if (c == '"' && prevChar != '\\') {
                inString = !inString;
            }
            if (!inString) {
                if (c == '{')
                    openBraces++;
                else if (c == '}')
                    openBraces--;
                else if (c == '[')
                    openBrackets++;
                else if (c == ']')
                    openBrackets--;
            }
            prevChar = c;
        }
        return openBraces != 0 || openBrackets != 0;
    }
}
