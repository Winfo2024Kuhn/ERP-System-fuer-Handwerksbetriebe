package org.example.kalkulationsprogramm.service.dokumentanalyse;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.example.kalkulationsprogramm.domain.BankverbindungQuelle;
import org.example.kalkulationsprogramm.domain.GelesenesBankkonto;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.service.LieferantDokumentAbgleich;
import org.example.kalkulationsprogramm.service.LieferantDokumentPositionService;
import org.example.kalkulationsprogramm.util.MwstSatz;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Macht aus der JSON-Antwort der KI die Geschäftsdaten, die gespeichert werden. */
@Slf4j
@Component
@RequiredArgsConstructor
public class KiAntwortLeser {

    private final ObjectMapper objectMapper;

    LieferantGeschaeftsdokument mapJsonToData(String jsonString) {
        try {
            JsonNode json = objectMapper.readTree(jsonString);

            // Kein Geschäftsdokument (Widerrufsbelehrung, AGB, Datenblatt …)
            if (istKeinGeschaeftsdokument(json)) {
                log.info("KI klassifiziert Dokument als SONSTIG (kein Geschäftsdokument)");
                return null;
            }

            // Neues Geschaeftsdokument erstellen
            LieferantGeschaeftsdokument gd = new LieferantGeschaeftsdokument();
            gd.setAiRawJson(jsonString);
            gd.setAnalysiertAm(LocalDateTime.now());

            // Dokumenttyp aus KI-Response
            if (json.has("dokumentTyp") && !json.get("dokumentTyp").isNull()) {
                String typString = json.get("dokumentTyp").asString("").toUpperCase();
                LieferantDokumentTyp typ = typAusKiAntwort(typString);
                if (typ != null) {
                    gd.setDetectedTyp(typ);
                    log.info("KI erkannte Dokumenttyp: {}", typ);
                } else {
                    log.debug("Unbekannter Dokumenttyp von KI: {}", typString);
                }
            }

            // Dokumentnummer
            if (json.has("dokumentNummer") && !json.get("dokumentNummer").isNull()) {
                gd.setDokumentNummer(LieferantDokumentAbgleich.bereinigeNummernfeld(json.get("dokumentNummer").asString("")));
            }

            // Datum
            if (json.has("dokumentDatum") && !json.get("dokumentDatum").isNull()) {
                try {
                    gd.setDokumentDatum(
                            LocalDate.parse(json.get("dokumentDatum").asString(""), DateTimeFormatter.ISO_LOCAL_DATE));
                } catch (Exception e) {
                    log.debug("Konnte Datum nicht parsen: {}", json.get("dokumentDatum").asString(""));
                }
            }

            // Beträge
            if (json.has("betragNetto") && !json.get("betragNetto").isNull()) {
                gd.setBetragNetto(new BigDecimal(json.get("betragNetto").asString("")));
            }
            if (json.has("betragBrutto") && !json.get("betragBrutto").isNull()) {
                gd.setBetragBrutto(new BigDecimal(json.get("betragBrutto").asString("")));
            }
            if (json.has("mwstSatz") && !json.get("mwstSatz").isNull()) {
                gd.setMwstSatz(MwstSatz.alsAnteil(new BigDecimal(json.get("mwstSatz").asString(""))));
            }

            // Liefertermin
            if (json.has("liefertermin") && !json.get("liefertermin").isNull()) {
                try {
                    gd.setLiefertermin(
                            LocalDate.parse(json.get("liefertermin").asString(""), DateTimeFormatter.ISO_LOCAL_DATE));
                } catch (Exception e) {
                    log.debug("Konnte Liefertermin nicht parsen: {}", json.get("liefertermin").asString(""));
                }
            }

            // Bestellnummer und Referenznummer
            if (json.has("bestellnummer") && !json.get("bestellnummer").isNull()) {
                gd.setBestellnummer(LieferantDokumentAbgleich.bereinigeNummernfeld(json.get("bestellnummer").asString("")));
            }
            if (json.has("referenzNummer") && !json.get("referenzNummer").isNull()) {
                gd.setReferenzNummer(LieferantDokumentAbgleich.bereinigeNummernfeld(json.get("referenzNummer").asString("")));
            }

            // Zahlungsziel
            LocalDate zahlungszielDatum = null;
            if (json.has("zahlungsziel") && !json.get("zahlungsziel").isNull()) {
                try {
                    zahlungszielDatum = LocalDate.parse(json.get("zahlungsziel").asString(""),
                            DateTimeFormatter.ISO_LOCAL_DATE);
                    gd.setZahlungsziel(zahlungszielDatum);
                } catch (Exception e) {
                    log.debug("Konnte Zahlungsziel nicht parsen: {}", json.get("zahlungsziel").asString(""));
                }
            }

            // Skonto-Konditionen parsen
            Integer skontoTage = null;
            BigDecimal skontoProzent = null;
            Integer nettoTage = null;

            if (json.has("skontoTage") && !json.get("skontoTage").isNull()) {
                skontoTage = json.get("skontoTage").asInt(0);
                gd.setSkontoTage(skontoTage);
                log.info("Skonto erkannt: {} Tage", skontoTage);
            }
            if (json.has("skontoProzent") && !json.get("skontoProzent").isNull()) {
                skontoProzent = new BigDecimal(json.get("skontoProzent").asString(""));
                gd.setSkontoProzent(skontoProzent);
                log.info("Skonto Prozent: {}%", skontoProzent);
            }
            if (json.has("nettoTage") && !json.get("nettoTage").isNull()) {
                nettoTage = json.get("nettoTage").asInt(0);
                gd.setNettoTage(nettoTage);
                log.info("Netto Tage: {}", nettoTage);
            } else {
                // Normal bei Lieferscheinen und Zeugnissen, deshalb nur debug
                log.debug("Kein nettoTage in KI-Antwort gefunden");
            }

            // Fallback: Berechne zahlungsziel aus nettoTage wenn nicht vorhanden
            if (zahlungszielDatum == null && nettoTage != null && gd.getDokumentDatum() != null) {
                zahlungszielDatum = gd.getDokumentDatum().plusDays(nettoTage);
                gd.setZahlungsziel(zahlungszielDatum);
                log.debug("Zahlungsziel aus nettoTage berechnet: {} + {} Tage = {}",
                        gd.getDokumentDatum(), nettoTage, zahlungszielDatum);
            }

            // Bereits gezahlt (Vorauskasse etc.)
            if (json.has("bereitsGezahlt") && !json.get("bereitsGezahlt").isNull()) {
                boolean bereitsGezahlt = json.get("bereitsGezahlt").asBoolean(false);
                if (bereitsGezahlt) {
                    gd.markiereAutomatischBezahlt(LocalDate.now());
                } else {
                    gd.setBereitsGezahlt(false);
                }
            }
            if (json.has("zahlungsart") && !json.get("zahlungsart").isNull()) {
                gd.setZahlungsart(KiAntwortFelder.normalizeZahlungsart(json.get("zahlungsart").asString("")));
            }
            gd.setGelesenesBankkonto(GelesenesBankkonto.vonWennIban(KiAntwortFelder.textOderNull(json, "iban"),
                    KiAntwortFelder.textOderNull(json, "bic"), KiAntwortFelder.textOderNull(json, "kontoinhaber"),
                    BankverbindungQuelle.KI));

            // Confidence
            if (json.has("confidence") && !json.get("confidence").isNull()) {
                gd.setAiConfidence(json.get("confidence").asDouble(0.0));
            }

            // Positionen fuer die Speicherung mitgeben. Die Preisuebernahme passiert
            // in analysiereDokument(), sobald auch der Lieferant vorliegt.
            gd.setAusgelesenePositionen(LieferantDokumentPositionService.ausKiAntwort(json));
            return gd;

        } catch (Exception e) {
            // Nie die Antwort selbst: sie enthält die Rechnungsdaten.
            log.error("Fehler beim Parsen der KI-Response ({} Zeichen): {}",
                    jsonString != null ? jsonString.length() : 0, e.getClass().getSimpleName());
            return null;
        }
    }

    /**
     * Dokumenttyp aus der KI-Antwort. Kopien, Entwürfe und Abschriften meldet die
     * KI mit dem Vermerk " (Kopie)". Angebot, AB, Lieferschein und Werkstoffzeugnis
     * bekommen trotzdem ihren Typ – sie gehören in die Dokumentenkette, und Zeugnisse
     * tragen den Vermerk „Kopie“ fast immer. Rechnungs- und
     * Gutschrift-Kopien bleiben ohne Typ, damit keine Kopie in den offenen Posten
     * landet.
     */
    static LieferantDokumentTyp typAusKiAntwort(String typString) {
        if (typString == null || typString.isBlank()) {
            return null;
        }
        String roh = typString.trim().toUpperCase(Locale.ROOT);
        boolean kopie = roh.endsWith("(KOPIE)");
        String basis = kopie ? roh.substring(0, roh.length() - "(KOPIE)".length()).trim() : roh;
        LieferantDokumentTyp typ;
        try {
            typ = LieferantDokumentTyp.valueOf(basis);
        } catch (IllegalArgumentException e) {
            return null;
        }
        if (kopie && (typ == LieferantDokumentTyp.RECHNUNG || typ == LieferantDokumentTyp.GUTSCHRIFT
                || typ == LieferantDokumentTyp.SONSTIG)) {
            return null;
        }
        return typ;
    }

    /** Die KI sagt ausdrücklich: kein Geschäftsdokument bzw. Typ SONSTIG. */
    static boolean istKeinGeschaeftsdokument(JsonNode json) {
        if (json == null) {
            return false;
        }
        if (json.has("istGeschaeftsdokument") && !json.get("istGeschaeftsdokument").asBoolean(false)) {
            return true;
        }
        return json.has("dokumentTyp") && !json.get("dokumentTyp").isNull()
                && "SONSTIG".equals(json.get("dokumentTyp").asString("").toUpperCase());
    }

    /**
     * „Sonstiges“ ohne jedes Belegmerkmal. Nennt die KI trotzdem eine Belegnummer oder
     * einen Betrag, ist sie sich nicht sicher – dann lieber der alte Weg mit Prüfung, damit
     * keine echte Rechnung still als „Sonstiges“ verschwindet. Unlesbar heißt nein.
     */
    boolean istKlaresSonstiges(String jsonString) {
        try {
            JsonNode json = objectMapper.readTree(jsonString);
            return istKeinGeschaeftsdokument(json)
                    && !hatWert(json, "dokumentNummer")
                    && !hatWert(json, "betragNetto")
                    && !hatWert(json, "betragBrutto");
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean hatWert(JsonNode json, String feld) {
        JsonNode wert = json.get(feld);
        return wert != null && !wert.isNull() && !wert.asString("").isBlank();
    }

    /**
     * Ergebnis für ein Dokument, das die KI als „Sonstiges“ erkannt hat. Das ist kein
     * Lesefehler: kein zweiter KI-Aufruf und keine manuelle Prüfung.
     */
    static LieferantGeschaeftsdokument sonstigesErgebnis(String jsonString) {
        LieferantGeschaeftsdokument gd = new LieferantGeschaeftsdokument();
        gd.setDetectedTyp(LieferantDokumentTyp.SONSTIG);
        gd.setManuellePruefungErforderlich(false);
        gd.setAiRawJson(jsonString);
        gd.setAnalysiertAm(LocalDateTime.now());
        return gd;
    }
}
