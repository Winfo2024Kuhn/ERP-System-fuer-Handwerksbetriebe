package org.example.kalkulationsprogramm.service.lohn;

import java.util.List;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.LohnabrechnungVorschlagDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.service.ki.KiFunktion;
import org.example.kalkulationsprogramm.service.lohn.LohnabrechnungEingaben.LohnPdf;
import org.example.kalkulationsprogramm.service.pdf.PdfSeitenAuswahl;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * KI-Vorschlag für „Lohnabrechnung nachtragen“: In einer (Sammel-)PDF vom Steuerberater sucht die KI
 * ({@link KiFunktion#LOHN_AUSLESEN} über {@link LohnKiAuslesen}) die Abrechnung einer Person und liest Seiten,
 * Bruttolohn, Monat und Jahr. <b>Speichert nichts</b> – der Nutzer prüft den Vorschlag und speichert
 * selbst über Nachtragen bzw. Bearbeiten.
 *
 * <p>Den KI-Aufruf samt Hinweisen (KI aus, PDF ab 14 MB zu groß für die KI, KI-Fehler,
 * Zeitüberschreitung, unbrauchbare Antwort) übernimmt {@link LohnKiAuslesen}; auch Seiten, die es nicht
 * gibt, ergeben den Hinweis „KI-Fehler“. Läuft ohne Transaktion, damit während des KI-Aufrufs keine
 * Datenbankverbindung belegt ist.</p>
 */
@Service
@RequiredArgsConstructor
public class LohnabrechnungVorschlag {

    static final String ANWEISUNG = """
            Du bekommst eine PDF mit Lohn- bzw. Gehaltsabrechnungen eines Handwerksbetriebs. Oft ist es eine
            Sammel-PDF vom Steuerberater mit den Abrechnungen mehrerer Mitarbeiter hintereinander
            (meist 1-2 Seiten je Person). Suche die Abrechnung der Person, die im Text genannt ist.
            Achte auf den Namen im Kopf jeder Abrechnung: Ein neuer Name bedeutet eine neue Abrechnung.
            Vor- und Nachname müssen zur gesuchten Person passen.

            Antworte NUR mit JSON (kein Markdown):
            {
              "gefunden": true oder false,
              "name": "Name, wie er in der PDF steht",
              "seiten": "3-4",
              "bruttolohn": Zahl,
              "monat": 1-12,
              "jahr": JJJJ
            }
            Regeln:
            """ + LohnKiAntwort.FELD_REGELN + """
            - Steht die Person nicht in der PDF: "gefunden": false, alles andere null.
            """;

    private final LohnKiAuslesen kiAuslesen;
    private final MitarbeiterRepository mitarbeiterRepository;

    /**
     * @param jahr  erwartetes Jahr (optional, nur für den Hinweis „anderer Monat“ und als Hilfe für die KI)
     * @param monat erwarteter Monat 1–12 (optional, wie {@code jahr})
     */
    public LohnabrechnungVorschlagDto vorschlag(MultipartFile datei, Long mitarbeiterId, Integer jahr,
            Integer monat) {
        pruefeEingaben(datei, mitarbeiterId, jahr, monat);
        LohnPdf pdf = LohnabrechnungEingaben.pdfAus(datei, null);
        Mitarbeiter mitarbeiter = mitarbeiterRepository.findById(mitarbeiterId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Mitarbeiter nicht gefunden."));
        int seitenGesamt = pdf.seitenGesamt();
        String name = LohnMonatEingabe.personName(mitarbeiter);
        LohnKiAuslesen.Antwort antwort = kiAuslesen.frage(pdf.inhalt(), ANWEISUNG, anfrageText(name, jahr, monat));
        if (antwort.hinweis() != null) {
            return nurHinweis(antwort, seitenGesamt);
        }
        return auswerten(LohnKiAntwort.aus(antwort.json()), seitenGesamt, name, jahr, monat);
    }

    private static void pruefeEingaben(MultipartFile datei, Long mitarbeiterId, Integer jahr, Integer monat) {
        if (datei == null || datei.isEmpty()) {
            throw new UngueltigeEingabeException(LohnabrechnungEingaben.KEINE_PDF);
        }
        if (mitarbeiterId == null) {
            throw new UngueltigeEingabeException(LohnMonatEingabe.MITARBEITER_FEHLT);
        }
        LohnMonatEingabe.pruefeFallsAngegeben(jahr, monat);
    }

    private static String anfrageText(String name, Integer jahr, Integer monat) {
        StringBuilder text = new StringBuilder("Gesuchte Person: ").append(name).append('.');
        if (jahr != null && monat != null) {
            text.append(" Erwarteter Abrechnungsmonat: ").append(LohnMonatEingabe.monatJahr(jahr, monat)).append('.');
        }
        return text.toString();
    }

    private static LohnabrechnungVorschlagDto auswerten(LohnKiAntwort antwort, int seitenGesamt, String name,
            Integer jahr, Integer monat) {
        if (!antwort.gefunden()) {
            return new LohnabrechnungVorschlagDto(true, seitenGesamt, null, null, null, null, null,
                    name + " wurde in der PDF nicht gefunden. Bitte die Seiten selbst angeben.");
        }
        String seiten;
        if (seitenGesamt == 1) {
            seiten = "1";
        } else {
            try {
                List<Integer> auswahl = PdfSeitenAuswahl.lies(antwort.seiten(), seitenGesamt);
                if (auswahl.isEmpty()) {
                    return kiFehler(seitenGesamt);
                }
                seiten = PdfSeitenAuswahl.alsText(auswahl);
            } catch (UngueltigeEingabeException e) {
                return kiFehler(seitenGesamt);
            }
        }
        return new LohnabrechnungVorschlagDto(true, seitenGesamt, seiten, antwort.bruttolohn(), antwort.monat(),
                antwort.jahr(), antwort.name(), monatHinweis(antwort, jahr, monat));
    }

    /** Hinweis, wenn der gelesene Monat nicht zum erwarteten passt; sonst {@code null}. */
    private static String monatHinweis(LohnKiAntwort antwort, Integer jahr, Integer monat) {
        if (!LohnMonatEingabe.weichtAb(antwort.jahr(), antwort.monat(), jahr, monat)) {
            return null;
        }
        return "Die Abrechnung ist laut PDF für " + LohnMonatEingabe.monatJahr(antwort.jahr(), antwort.monat())
                + ". Bitte Monat prüfen.";
    }

    private static LohnabrechnungVorschlagDto nurHinweis(LohnKiAuslesen.Antwort antwort, int seitenGesamt) {
        return new LohnabrechnungVorschlagDto(antwort.kiVerfuegbar(), seitenGesamt, null, null, null, null, null,
                antwort.hinweis());
    }

    private static LohnabrechnungVorschlagDto kiFehler(int seitenGesamt) {
        return new LohnabrechnungVorschlagDto(true, seitenGesamt, null, null, null, null, null,
                LohnKiAuslesen.KI_FEHLER);
    }
}
