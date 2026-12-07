package org.example.kalkulationsprogramm.service.lohn;

import org.example.kalkulationsprogramm.service.ki.KiAnfrage;
import org.example.kalkulationsprogramm.service.ki.KiDienst;
import org.example.kalkulationsprogramm.service.ki.KiFunktion;
import org.example.kalkulationsprogramm.service.ki.KiNichtVerfuegbar;
import org.example.kalkulationsprogramm.service.ki.KiTeil;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Gemeinsamer KI-Aufruf für „Lohnabrechnungen auslesen“ ({@link KiFunktion#LOHN_AUSLESEN}) – für den
 * Vorschlag einer Person ({@link LohnabrechnungVorschlag}), den einer ganzen Sammel-PDF
 * ({@link LohnSammelVorschlag}) und den eines BG-Beitragsbescheids ({@code BgBescheidVorschlag}, mit
 * eigenen {@link Hinweise}n).
 *
 * <p>Gibt nie einen Fehler weiter, sondern eine {@link Antwort} mit Hinweis: KI aus, PDF zu groß für
 * die KI (ab {@value #MAX_KI_GROESSE} Bytes geht sie gar nicht erst raus – als Base64 läge sie über der
 * Inline-Grenze der Anbieter), Anbieterfehler, Zeitüberschreitung ({@link KiAnfrage#zeitlimit()},
 * Standard des KiDienstes) oder eine Antwort, die kein JSON-Objekt ist. Ins Log kommt nur die Art des
 * Fehlers, nie Namen, Beträge oder die Antwort der KI (DSGVO).</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LohnKiAuslesen {

    /**
     * Sätze für den Nutzer, wenn die KI nicht hilft – je Dokumentart, damit sie sagen, was selbst
     * einzutragen ist.
     *
     * @param ohneKi   keine KI eingerichtet bzw. gerade aus
     * @param kiFehler Anbieterfehler, Zeitüberschreitung oder unbrauchbare Antwort
     * @param zuGross  PDF ab {@value #MAX_KI_GROESSE} Bytes
     */
    public record Hinweise(String ohneKi, String kiFehler, String zuGross) {
    }

    /** 14 MB: größere PDFs gehen nicht an die KI. */
    static final int MAX_KI_GROESSE = 14 * 1024 * 1024;

    static final String OHNE_KI =
            "Zum Auslesen ist keine KI eingerichtet. Bitte Seiten und Bruttolohn selbst eintragen.";
    static final String KI_FEHLER =
            "Die KI konnte die PDF gerade nicht auslesen. Bitte Seiten und Bruttolohn selbst eintragen.";
    static final String ZU_GROSS_FUER_KI =
            "Die PDF ist zu groß zum Auslesen durch die KI. Bitte Seiten und Bruttolohn selbst eintragen.";

    /** Hinweise für Lohnabrechnungen. */
    static final Hinweise LOHN = new Hinweise(OHNE_KI, KI_FEHLER, ZU_GROSS_FUER_KI);

    private final KiDienst kiDienst;
    private final ObjectMapper objectMapper;

    /**
     * Ergebnis eines KI-Aufrufs.
     *
     * @param kiVerfuegbar {@code false}, wenn für „Lohnabrechnungen auslesen“ keine KI eingerichtet ist
     * @param json         das JSON-Objekt der KI; {@code null}, wenn es einen Hinweis gibt
     * @param hinweis      Satz für den Nutzer oder {@code null}
     */
    public record Antwort(boolean kiVerfuegbar, JsonNode json, String hinweis) {
    }

    /**
     * Schickt die ganze PDF mit Anweisung und Text an die KI und liest die Antwort als JSON-Objekt.
     * Ohne Transaktion aufrufen, damit während des KI-Aufrufs keine Datenbankverbindung belegt ist.
     */
    Antwort frage(byte[] pdf, String anweisung, String text) {
        return frage(pdf, anweisung, text, LOHN);
    }

    /** Wie {@link #frage(byte[], String, String)}, mit eigenen Hinweisen für andere Dokumente. */
    public Antwort frage(byte[] pdf, String anweisung, String text, Hinweise hinweise) {
        if (!kiDienst.verfuegbar(KiFunktion.LOHN_AUSLESEN)) {
            return new Antwort(false, null, hinweise.ohneKi());
        }
        if (pdf.length >= MAX_KI_GROESSE) {
            return new Antwort(true, null, hinweise.zuGross());
        }
        try {
            KiAnfrage anfrage = KiAnfrage.mitAnweisung(anweisung)
                    .nutzer(KiTeil.datei(pdf, "application/pdf"), KiTeil.text(text))
                    .json()
                    .temperatur(0)
                    .bauen();
            JsonNode json = jsonObjekt(kiDienst.sende(KiFunktion.LOHN_AUSLESEN, anfrage).text());
            return new Antwort(true, json, null);
        } catch (KiNichtVerfuegbar e) {
            return new Antwort(false, null, hinweise.ohneKi());
        } catch (RuntimeException e) {
            log.warn("[KI-Auslesen] fehlgeschlagen ({})", e.getClass().getSimpleName());
            return new Antwort(true, null, hinweise.kiFehler());
        }
    }

    /**
     * @throws tools.jackson.core.JacksonException bei kaputtem JSON
     * @throws IllegalArgumentException            wenn die Antwort kein JSON-Objekt ist
     */
    private JsonNode jsonObjekt(String text) {
        String json = text == null ? "" : text.replace("```json", "").replace("```", "").strip();
        if (!json.startsWith("{")) {
            throw new IllegalArgumentException("Keine JSON-Antwort");
        }
        JsonNode root = objectMapper.readTree(json);
        if (root == null || !root.isObject()) {
            throw new IllegalArgumentException("Kein JSON-Objekt");
        }
        return root;
    }
}
