package org.example.kalkulationsprogramm.service.bgbescheid;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Year;
import java.util.regex.Pattern;

import org.example.kalkulationsprogramm.dto.bgbescheid.BgBescheidVorschlagDto;
import org.example.kalkulationsprogramm.service.ki.KiFunktion;
import org.example.kalkulationsprogramm.service.lohn.LohnKiAuslesen;
import org.example.kalkulationsprogramm.service.pdf.HochgeladenePdf;
import org.example.kalkulationsprogramm.util.KiGeldbetrag;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.JsonNode;

/**
 * KI-Vorschlag für einen BG-Beitragsbescheid: liest Jahr, Beitrag und Lohnsumme aus der PDF
 * ({@link KiFunktion#LOHN_AUSLESEN} über {@link LohnKiAuslesen}). <b>Speichert nichts</b> und wird nur
 * aufgerufen, wenn der Nutzer „Mit KI auslesen“ wählt. Läuft ohne Transaktion. Unplausible Werte werden
 * {@code null} (Jahr außerhalb 2000 … laufendes Jahr + 1, Beträge ≤ 0 oder über dem Höchstwert beim
 * Eintragen); Beträge werden tolerant gelesen (Zahl oder „3.786,00“). Kaputte PDF → 400 wie beim Speichern.
 */
@Service
@RequiredArgsConstructor
public class BgBescheidVorschlag {

    private static final String SELBST = " Bitte Jahr, Beitrag und Lohnsumme selbst eintragen.";

    static final LohnKiAuslesen.Hinweise HINWEISE = new LohnKiAuslesen.Hinweise(
            "Zum Auslesen ist keine KI eingerichtet." + SELBST,
            "Die KI konnte den Bescheid gerade nicht auslesen." + SELBST,
            "Die PDF ist zu groß zum Auslesen durch die KI." + SELBST);

    static final String NICHTS_GEFUNDEN = "Die KI hat im Bescheid keine Werte gefunden." + SELBST;

    /** Betrag als Text: nur Ziffern und Trenner, höchstens „€“ oder „EUR“ dahinter – sonst kein Vorschlag. */
    private static final Pattern BETRAG_ALS_TEXT = Pattern.compile("\\s*+\\d[\\d.,\\s]*+(?:€|EUR)?+\\s*+");

    static final String ANWEISUNG = """
            Du bekommst den Beitragsbescheid einer Berufsgenossenschaft (gesetzliche Unfallversicherung)
            für einen Handwerksbetrieb. Lies daraus:
            - jahr: das Beitragsjahr, für das der Beitrag berechnet ist (nicht das Datum des Schreibens).
            - beitrag: der gesamte zu zahlende Beitrag für dieses Jahr mit allen Zuschlägen und Umlagen
              (z. B. Lastenverteilung, Insolvenzgeld-Umlage), vor Abzug von Vorschüssen.
            - lohnsumme: die Lohnsumme bzw. das Arbeitsentgelt, auf das der Beitrag berechnet wurde.
            Beträge als Zahl mit Punkt als Dezimaltrenner, ohne Tausenderpunkte. Fehlt ein Wert, null.

            Antworte NUR mit JSON (kein Markdown):
            { "jahr": JJJJ, "beitrag": Zahl, "lohnsumme": Zahl }
            """;

    private final LohnKiAuslesen kiAuslesen;
    private final Clock clock;

    public BgBescheidVorschlagDto vorschlag(MultipartFile datei) {
        HochgeladenePdf.Geprueft pdf = HochgeladenePdf.pruefe(datei);
        LohnKiAuslesen.Antwort antwort = kiAuslesen.frage(pdf.inhalt(), ANWEISUNG,
                "Bitte Jahr, Beitrag und Lohnsumme aus diesem Bescheid lesen.", HINWEISE);
        if (antwort.hinweis() != null) {
            return new BgBescheidVorschlagDto(antwort.kiVerfuegbar(), null, null, null, antwort.hinweis());
        }
        JsonNode json = antwort.json();
        Integer jahr = jahr(json);
        BigDecimal beitrag = betrag(json, "beitrag", BgBescheidEingaben.MAX_BEITRAG);
        BigDecimal lohnsumme = betrag(json, "lohnsumme", BgBescheidEingaben.MAX_LOHNSUMME);
        boolean nichts = jahr == null && beitrag == null && lohnsumme == null;
        return new BgBescheidVorschlagDto(true, jahr, beitrag, lohnsumme, nichts ? NICHTS_GEFUNDEN : null);
    }

    private Integer jahr(JsonNode json) {
        int jahr = json.path("jahr").asInt(0);
        int letztes = Year.now(clock).getValue() + 1;
        return jahr >= BgBescheidEingaben.ERSTES_JAHR && jahr <= letztes ? jahr : null;
    }

    private static BigDecimal betrag(JsonNode json, String feld, BigDecimal max) {
        JsonNode knoten = json.path(feld);
        boolean unbrauchbar = knoten.isNumber() ? knoten.asDouble(0.0) <= 0
                : knoten.isString() && !BETRAG_ALS_TEXT.matcher(knoten.asString("")).matches();
        if (unbrauchbar) {
            return null;
        }
        BigDecimal wert = KiGeldbetrag.lese(json, feld);
        if (wert == null) {
            return null;
        }
        wert = wert.setScale(2, RoundingMode.HALF_UP);
        return wert.signum() > 0 && wert.compareTo(max) <= 0 ? wert : null;
    }
}
