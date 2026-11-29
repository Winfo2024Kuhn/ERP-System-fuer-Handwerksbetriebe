package org.example.kalkulationsprogramm.service.bwa;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.domain.BwaDokumentArt;
import org.example.kalkulationsprogramm.domain.BwaKontenrahmen;
import org.example.kalkulationsprogramm.service.bwa.SummenSaldenTextLeser.Ergebnis;
import org.example.kalkulationsprogramm.service.bwa.SummenSaldenTextLeser.Zeile;
import org.example.kalkulationsprogramm.service.ki.KiAnfrage;
import org.example.kalkulationsprogramm.service.ki.KiDienst;
import org.example.kalkulationsprogramm.service.ki.KiFunktion;
import org.example.kalkulationsprogramm.service.ki.KiTeil;
import org.example.kalkulationsprogramm.util.KiGeldbetrag;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Lässt eine KI die Kontozeilen einer BWA-PDF lesen – nur über {@link KiFunktion#BWA_AUSLESEN},
 * die ohne ausdrückliche Zustimmung des Admins aus ist ({@link KiDienst}). Wird nur aufgerufen,
 * wenn das lokale Lesen nichts Verwertbares fand ({@link BwaLeseService}).
 *
 * <p>Die KI liefert alle Konten; was nicht zu den laufenden Kosten gehört (Löhne, Privat, Erlöse,
 * Material), verwirft {@link BwaLeseService} vor dem Speichern über {@link KontenrahmenZuordnung}.
 * Die rohe Antwort wird weder gespeichert noch geloggt.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BwaKiLeser {

    static final int MAX_ZEILEN = 500;

    static final String ANWEISUNG = """
            Du liest eine Summen- und Saldenliste (oder BWA) eines deutschen Handwerksbetriebs.
            Gib NUR JSON zurück, ohne Markdown:
            {
              "dokumentArt": "SUMMEN_SALDEN" | "AUSWERTUNG" | null,
              "kontenrahmen": "SKR03" | "SKR04" | null,
              "jahr": JJJJ oder null,
              "monat": 1-12 oder null,
              "zeilen": [
                {"konto": "4360", "bezeichnung": "Versicherungen",
                 "betragMonat": Zahl oder null, "betragKumuliert": Zahl oder null}
              ]
            }
            Regeln:
            - Eine Zeile je Sachkonto mit vierstelliger Kontonummer, so wie es in der Liste steht.
            - betragMonat: Soll minus Haben im Monat der Auswertung. betragKumuliert: Soll minus Haben
              seit Jahresbeginn (bzw. der Saldo). Punkt als Dezimaltrenner, ohne Tausenderpunkte.
            - Haben-Salden negativ. Fehlt ein Wert, null (nicht 0).
            - Keine Zusammenfassungen, keine Summenzeilen, keine Personenkonten (fünfstellig).
            """;

    private final KiDienst kiDienst;
    private final ObjectMapper objectMapper;

    /** Leer, wenn die KI aus ist, nicht antwortet oder nichts Verwertbares liefert. */
    public Optional<Ergebnis> lies(byte[] pdf) {
        if (pdf == null || !kiDienst.verfuegbar(KiFunktion.BWA_AUSLESEN)) {
            return Optional.empty();
        }
        try {
            KiAnfrage anfrage = KiAnfrage.mitAnweisung(ANWEISUNG)
                    .nutzer(KiTeil.datei(pdf, "application/pdf"),
                            KiTeil.text("Lies die Kontozeilen dieser Datei."))
                    .json()
                    .zeitlimit(Duration.ofSeconds(180))
                    .bauen();
            String antwort = kiDienst.sende(KiFunktion.BWA_AUSLESEN, anfrage).text();
            return Optional.ofNullable(auswerten(antwort));
        } catch (RuntimeException e) {
            log.warn("[BWA] KI-Lesen fehlgeschlagen ({})", e.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    Ergebnis auswerten(String antwort) {
        if (antwort == null) {
            return null;
        }
        String json = antwort.replace("```json", "").replace("```", "").strip();
        if (!json.startsWith("{")) {
            return null;
        }
        JsonNode root = objectMapper.readTree(json);
        List<Zeile> zeilen = new ArrayList<>();
        JsonNode liste = root.path("zeilen");
        if (liste.isArray()) {
            for (JsonNode z : liste) {
                if (zeilen.size() >= MAX_ZEILEN) {
                    break;
                }
                String konto = z.path("konto").asString("").strip();
                String bezeichnung = z.path("bezeichnung").asString("").strip();
                BigDecimal monat = betrag(z, "betragMonat");
                BigDecimal kumuliert = betrag(z, "betragKumuliert");
                if (!konto.isEmpty() && (monat != null || kumuliert != null)) {
                    zeilen.add(new Zeile(konto, bezeichnung, monat, kumuliert));
                }
            }
        }
        Integer jahr = ganzzahl(root, "jahr", 2000, 2100);
        Integer monat = ganzzahl(root, "monat", 1, 12);
        return new Ergebnis(art(root.path("dokumentArt").asString("")), rahmen(root.path("kontenrahmen").asString("")),
                jahr, monat, false, List.copyOf(zeilen));
    }

    /** Vorzeichenrichtig: {@link KiGeldbetrag} liest tolerant, liefert aber den Betrag ohne Vorzeichen. */
    private static BigDecimal betrag(JsonNode zeile, String feld) {
        BigDecimal betrag = KiGeldbetrag.lese(zeile, feld);
        if (betrag == null) {
            return null;
        }
        JsonNode wert = zeile.get(feld);
        boolean negativ = wert.isNumber() ? wert.asDouble(0.0) < 0 : wert.asString("").contains("-");
        BigDecimal gerundet = betrag.setScale(2, RoundingMode.HALF_UP);
        return negativ ? gerundet.negate() : gerundet;
    }

    private static Integer ganzzahl(JsonNode root, String feld, int min, int max) {
        int wert = root.path(feld).asInt(0);
        return wert >= min && wert <= max ? wert : null;
    }

    private static BwaDokumentArt art(String wert) {
        BwaDokumentArt art = BwaDokumentArt.lies(wert);
        return art == null ? BwaDokumentArt.UNBEKANNT : art;
    }

    private static BwaKontenrahmen rahmen(String wert) {
        return switch (wert.strip().toUpperCase(Locale.ROOT)) {
            case "SKR03" -> BwaKontenrahmen.SKR03;
            case "SKR04" -> BwaKontenrahmen.SKR04;
            default -> BwaKontenrahmen.UNBEKANNT;
        };
    }
}
