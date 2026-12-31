package org.example.kalkulationsprogramm.service.lohn;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.LohnSammelVorschlagDto;
import org.example.kalkulationsprogramm.dto.LohnSammelVorschlagDto.Zuordnung;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.LohnabrechnungRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.service.ki.KiFunktion;
import org.example.kalkulationsprogramm.service.lohn.LohnabrechnungEingaben.LohnPdf;
import org.example.kalkulationsprogramm.service.pdf.PdfSeitenAuswahl;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.JsonNode;

/**
 * KI-Vorschlag für „Sammel-PDF zuordnen“: Die KI ({@link KiFunktion#LOHN_AUSLESEN} über
 * {@link LohnKiAuslesen}) listet jede Lohnabrechnung der Sammel-PDF mit Name, Seiten, Bruttolohn, Monat
 * und Jahr; {@link LohnNamensAbgleich} ordnet die Namen aktiven Mitarbeitern zu. <b>Speichert nichts</b> –
 * gespeichert wird erst über {@link LohnSammelAblage}, nachdem der Nutzer die Liste geprüft hat.
 *
 * <p>Die ganze PDF geht an die KI, also die Lohndaten aller darin genannten Mitarbeiter. Hinweise wie
 * beim Einzel-Vorschlag (KI aus, PDF ab 14 MB, KI-Fehler); unbrauchbare Seiten eines Eintrags werden
 * {@code null}, der Rest bleibt. Höchstens {@value #MAX_ABRECHNUNGEN} Einträge. Läuft ohne Transaktion
 * (keine Datenbankverbindung während des KI-Aufrufs).</p>
 */
@Service
@RequiredArgsConstructor
public class LohnSammelVorschlag {

    static final int MAX_ABRECHNUNGEN = 200;
    static final String NICHTS_GEFUNDEN =
            "Die KI hat in der PDF keine Lohnabrechnung gefunden. Bitte Seiten und Bruttolohn selbst eintragen.";

    /** Vorbild: {@code SteuerberaterEmailProcessingService.KLASSIFIZIERUNGS_PROMPT} (alle Abrechnungen mit Seiten). */
    static final String ANWEISUNG = """
            Du bekommst eine Sammel-PDF, die ein Steuerberater einem Handwerksbetrieb geschickt hat. Sie
            enthält die Lohn- bzw. Gehaltsabrechnungen MEHRERER Mitarbeiter hintereinander (meist 1-2 Seiten
            je Person). Finde JEDE einzelne Abrechnung und gib ihre Seiten an. Achte auf den Namen im Kopf
            jeder Abrechnung: Ein neuer Name bedeutet eine neue Abrechnung.

            Antworte NUR mit JSON (kein Markdown):
            {
              "abrechnungen": [
                {
                  "name": "Vor- und Nachname, wie er in der PDF steht",
                  "seiten": "1-2",
                  "bruttolohn": Zahl,
                  "monat": 1-12,
                  "jahr": JJJJ
                }
              ]
            }
            Regeln:
            """ + LohnKiAntwort.FELD_REGELN + """
            - Enthält die PDF keine Lohnabrechnung: "abrechnungen": [].
            """;

    private final LohnKiAuslesen kiAuslesen;
    private final MitarbeiterRepository mitarbeiterRepository;
    private final LohnabrechnungRepository lohnabrechnungRepository;

    /**
     * @param jahr  erwartetes Jahr (optional; Hilfe für die KI, Ersatz, wenn die PDF keinen Monat nennt)
     * @param monat erwarteter Monat 1–12 (optional, wie {@code jahr})
     */
    public LohnSammelVorschlagDto vorschlag(MultipartFile datei, Integer jahr, Integer monat) {
        LohnMonatEingabe.pruefeFallsAngegeben(jahr, monat);
        LohnPdf pdf = LohnabrechnungEingaben.pdfAus(datei, null);
        if (pdf == null) {
            throw new UngueltigeEingabeException(LohnabrechnungEingaben.KEINE_PDF);
        }
        int seitenGesamt = pdf.seitenGesamt();
        LohnKiAuslesen.Antwort antwort = kiAuslesen.frage(pdf.inhalt(), ANWEISUNG, anfrageText(jahr, monat));
        if (antwort.hinweis() != null) {
            return new LohnSammelVorschlagDto(antwort.kiVerfuegbar(), seitenGesamt, monat, jahr, antwort.hinweis(),
                    List.of());
        }
        JsonNode abrechnungen = antwort.json().path("abrechnungen");
        if (!abrechnungen.isArray()) {
            return new LohnSammelVorschlagDto(true, seitenGesamt, monat, jahr, LohnKiAuslesen.KI_FEHLER, List.of());
        }
        List<LohnKiAntwort> gelesen = new ArrayList<>();
        for (JsonNode eintrag : abrechnungen) {
            if (gelesen.size() >= MAX_ABRECHNUNGEN) {
                break;
            }
            gelesen.add(LohnKiAntwort.aus(eintrag));
        }
        return auswerten(gelesen, seitenGesamt, jahr, monat);
    }

    private LohnSammelVorschlagDto auswerten(List<LohnKiAntwort> gelesen, int seitenGesamt, Integer jahr,
            Integer monat) {
        LohnKiAntwort mitMonat = gelesen.stream()
                .filter(a -> a.monat() != null && a.jahr() != null)
                .min(Comparator.comparingInt(a -> ersteSeite(seiten(a, seitenGesamt))))
                .orElse(null);
        Integer monatPdf = mitMonat != null ? mitMonat.monat() : monat;
        Integer jahrPdf = mitMonat != null ? mitMonat.jahr() : jahr;

        List<Mitarbeiter> aktive = mitarbeiterRepository.findAktiveMenschen();
        List<Long> ids = new ArrayList<>();
        for (LohnKiAntwort a : gelesen) {
            ids.add(LohnNamensAbgleich.finde(a.name(), aktive).map(Mitarbeiter::getId).orElse(null));
        }
        Set<Long> vorhanden = schonVorhanden(ids, jahrPdf, monatPdf);

        List<Zuordnung> zuordnungen = new ArrayList<>();
        for (int i = 0; i < gelesen.size(); i++) {
            LohnKiAntwort a = gelesen.get(i);
            Long id = ids.get(i);
            zuordnungen.add(new Zuordnung(id, a.name(), seiten(a, seitenGesamt), a.bruttolohn(),
                    id != null && vorhanden.contains(id)));
        }
        zuordnungen.sort(Comparator.comparingInt(z -> ersteSeite(z.seiten())));

        String hinweis = null;
        if (zuordnungen.isEmpty()) {
            hinweis = NICHTS_GEFUNDEN;
        } else if (mitMonat != null && LohnMonatEingabe.weichtAb(jahrPdf, monatPdf, jahr, monat)) {
            hinweis = "Die Abrechnungen sind laut PDF für " + LohnMonatEingabe.monatJahr(jahrPdf, monatPdf)
                    + ". Bitte Monat prüfen.";
        }
        return new LohnSammelVorschlagDto(true, seitenGesamt, monatPdf, jahrPdf, hinweis, zuordnungen);
    }

    private Set<Long> schonVorhanden(List<Long> ids, Integer jahr, Integer monat) {
        List<Long> bekannte = ids.stream().filter(Objects::nonNull).distinct().toList();
        if (jahr == null || monat == null || bekannte.isEmpty()) {
            return Set.of();
        }
        return new HashSet<>(lohnabrechnungRepository.mitarbeiterIdsMitBrutto(jahr, monat, bekannte));
    }

    /** Geprüfte Seiten wie {@code "2-3"}; {@code null}, wenn die Angabe der KI unbrauchbar ist. */
    private static String seiten(LohnKiAntwort antwort, int seitenGesamt) {
        if (seitenGesamt == 1) {
            return "1";
        }
        try {
            List<Integer> auswahl = PdfSeitenAuswahl.lies(antwort.seiten(), seitenGesamt);
            return auswahl.isEmpty() ? null : PdfSeitenAuswahl.alsText(auswahl);
        } catch (UngueltigeEingabeException e) {
            return null;
        }
    }

    /** Erste Seite für die Sortierung; ohne Seiten ganz hinten. */
    private static int ersteSeite(String seiten) {
        if (seiten == null) {
            return Integer.MAX_VALUE;
        }
        int ende = 0;
        while (ende < seiten.length() && Character.isDigit(seiten.charAt(ende))) {
            ende++;
        }
        return ende == 0 ? Integer.MAX_VALUE : Integer.parseInt(seiten.substring(0, ende));
    }

    private static String anfrageText(Integer jahr, Integer monat) {
        if (jahr != null && monat != null) {
            return "Erwarteter Abrechnungsmonat: " + LohnMonatEingabe.monatJahr(jahr, monat) + ".";
        }
        return "Bitte alle Abrechnungen der PDF auflisten.";
    }
}
