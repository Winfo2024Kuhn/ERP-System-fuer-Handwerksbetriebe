package org.example.kalkulationsprogramm.service;

import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.example.kalkulationsprogramm.domain.Lohnabrechnung;
import org.example.kalkulationsprogramm.domain.LohnabrechnungStatus;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.repository.LohnabrechnungRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.service.lohn.LohnabrechnungDateiablage;
import org.example.kalkulationsprogramm.service.lohn.LohnabrechnungFassungen;
import org.example.kalkulationsprogramm.service.lohn.PdfSeitenAuswahl;
import org.example.kalkulationsprogramm.util.KiGeldbetrag;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Legt Lohnabrechnungen aus Steuerberater-PDFs ab: Sammel-PDF nach den Seitenbereichen
 * der KI aufteilen, jede Teil-PDF dem passenden Mitarbeiter zuweisen und speichern.
 * Korrektur-Läufe für denselben Monat aktualisieren den bestehenden Eintrag; der bisherige Stand (auch
 * eine von Hand korrigierte Abrechnung) wird vorher über {@link LohnabrechnungFassungen} als Fassung
 * gesichert, in derselben Transaktion. Keine Datei wird gelöscht.
 */
@Slf4j
@Service
public class SteuerberaterLohnabrechnungAblage {

    /** Steht bei Korrektur-Mails als „geändert von“ an der Fassung. */
    static final String KORREKTUR_VON = "Steuerberater";

    private final MitarbeiterRepository mitarbeiterRepository;
    private final LohnabrechnungRepository lohnabrechnungRepository;
    private final LohnabrechnungDateiablage dateiablage;
    private final LohnabrechnungFassungen fassungen;

    public SteuerberaterLohnabrechnungAblage(MitarbeiterRepository mitarbeiterRepository,
            LohnabrechnungRepository lohnabrechnungRepository, LohnabrechnungDateiablage dateiablage,
            LohnabrechnungFassungen fassungen) {
        this.mitarbeiterRepository = mitarbeiterRepository;
        this.lohnabrechnungRepository = lohnabrechnungRepository;
        this.dateiablage = dateiablage;
        this.fassungen = fassungen;
    }

    /** Was in eine Lohnabrechnung geschrieben wird. */
    private record Abrechnung(Mitarbeiter mitarbeiter, int jahr, int monat, BigDecimal brutto, BigDecimal netto) {
    }

    /**
     * Splittet die Sammel-PDF anhand der KI-Seitenbereiche und legt pro Mitarbeiter eine
     * Lohnabrechnung an. Abrechnungen ohne erkennbaren Mitarbeiter werden übersprungen.
     *
     * @param abrechnungen Array {@code abrechnungen} aus der KI-Antwort
     * @param aiResponse   rohe KI-Antwort, wird an der Lohnabrechnung gespeichert
     */
    public void legeSammelPdfAb(JsonNode abrechnungen, String aiResponse, byte[] fileBytes,
            SteuerberaterAnhang quelle) throws IOException {
        int erstellt = 0;
        int nichtZugeordnet = 0;

        try (PDDocument originalDoc = Loader.loadPDF(fileBytes)) {
            int totalPages = originalDoc.getNumberOfPages();

            for (JsonNode node : abrechnungen) {
                String mitarbeiterName = node.has("mitarbeiterName") ? node.get("mitarbeiterName").asString(null) : null;
                Mitarbeiter mitarbeiter = mitarbeiterName != null ? findMitarbeiterByName(mitarbeiterName) : null;
                if (mitarbeiter == null) {
                    nichtZugeordnet++;
                    log.warn("[Steuerberater] Kein Mitarbeiter gefunden für Abrechnung '{}' in {} – Segment übersprungen",
                            mitarbeiterName, quelle.originalDateiname());
                    continue;
                }

                String seiten = node.has("seiten") ? node.get("seiten").asString("") : "";
                byte[] teilPdf = PdfSeitenAuswahl.schneide(originalDoc,
                        PdfSeitenAuswahl.liesTolerant(seiten, totalPages));
                String gespeicherterName = dateiablage.speichere(teilPdf);

                SteuerberaterPeriode periode = periodeAus(node, quelle.originalDateiname());
                speichere(new Abrechnung(mitarbeiter, periode.jahr(), periode.monat(),
                                KiGeldbetrag.lese(node, "bruttolohn"), KiGeldbetrag.lese(node, "nettolohn")),
                        gespeicherterName, aiResponse, quelle);
                erstellt++;
            }
        }

        log.info("[Steuerberater] Sammel-PDF {} verarbeitet: {} Lohnabrechnung(en) erstellt, {} nicht zuordenbar",
                quelle.originalDateiname(), erstellt, nichtZugeordnet);
    }

    /**
     * Rückfall ohne brauchbare KI-Antwort: ganze PDF als eine Abrechnung,
     * Mitarbeiter und Periode aus dem Dateinamen.
     */
    public void legeNachDateinamenAb(String aiResponse, byte[] fileBytes, SteuerberaterAnhang quelle)
            throws IOException {
        Mitarbeiter mitarbeiter = findMitarbeiterFromFilename(quelle.originalDateiname());
        if (mitarbeiter == null) {
            log.warn("[Steuerberater] Auch im Dateinamen kein Mitarbeiter erkennbar: {} – manuell prüfen!",
                    quelle.originalDateiname());
            return;
        }

        SteuerberaterPeriode periode = SteuerberaterPeriode.ausDateiname(quelle.originalDateiname());
        String gespeicherterName = dateiablage.speichere(fileBytes);
        speichere(new Abrechnung(mitarbeiter, periode.jahr(), periode.monat(), null, null),
                gespeicherterName, aiResponse, quelle);
    }

    /**
     * Jahr und Monat aus der KI-Antwort; fehlende oder ungültige Werte aus dem Dateinamen.
     */
    private static SteuerberaterPeriode periodeAus(JsonNode node, String dateiname) {
        Integer jahr = node.has("jahr") && node.get("jahr").canConvertToInt() ? node.get("jahr").asInt(0) : null;
        Integer monat = node.has("monat") && node.get("monat").canConvertToInt() ? node.get("monat").asInt(0) : null;
        boolean monatGueltig = monat != null && monat >= 1 && monat <= 12;
        if (jahr != null && monatGueltig) {
            return new SteuerberaterPeriode(jahr, monat);
        }
        SteuerberaterPeriode ausDatei = SteuerberaterPeriode.ausDateiname(dateiname);
        return new SteuerberaterPeriode(
                jahr != null ? jahr : ausDatei.jahr(),
                monatGueltig ? monat : ausDatei.monat());
    }

    /**
     * Legt eine Lohnabrechnung an oder aktualisiert die bestehende desselben Mitarbeiters für denselben
     * Monat (Korrektur-Mail vom Steuerberater); deren alter Stand wird vorher als Fassung gesichert.
     */
    private void speichere(Abrechnung abrechnung, String gespeicherterDateiname, String aiResponse,
            SteuerberaterAnhang quelle) {
        Mitarbeiter mitarbeiter = abrechnung.mitarbeiter();
        Lohnabrechnung la = lohnabrechnungRepository
                .findByMitarbeiterIdAndJahrAndMonat(mitarbeiter.getId(), abrechnung.jahr(), abrechnung.monat())
                .orElseGet(Lohnabrechnung::new);

        boolean ersetzt = la.getId() != null;
        if (ersetzt) {
            fassungen.sichere(la, KORREKTUR_VON);
        }

        la.setMitarbeiter(mitarbeiter);
        la.setSteuerberater(quelle.steuerberater());
        la.setJahr(abrechnung.jahr());
        la.setMonat(abrechnung.monat());
        la.setOriginalDateiname(quelle.originalDateiname());
        la.setGespeicherterDateiname(gespeicherterDateiname);
        la.setSourceEmail(quelle.email());
        la.setAiRawJson(aiResponse);
        la.setStatus(LohnabrechnungStatus.ANALYSIERT);
        la.setBruttolohn(abrechnung.brutto());
        la.setNettolohn(abrechnung.netto());
        la.setImportDatum(LocalDateTime.now());

        lohnabrechnungRepository.save(la);
        log.info("[Steuerberater] Lohnabrechnung {} ({}/{}) {}",
                la.getId(), abrechnung.monat(), abrechnung.jahr(),
                ersetzt ? "aktualisiert (Korrektur, alter Stand als Fassung)" : "erstellt");
    }

    /**
     * Findet Mitarbeiter anhand des von der KI extrahierten Namens.
     * Erst Vor- und Nachname, dann eindeutiger Nachname-Match.
     */
    private Mitarbeiter findMitarbeiterByName(String name) {
        String cleanName = name.toLowerCase();
        List<Mitarbeiter> aktive = mitarbeiterRepository.findAktiveMenschen();

        for (Mitarbeiter m : aktive) {
            if (cleanName.contains(m.getNachname().toLowerCase())
                    && cleanName.contains(m.getVorname().toLowerCase())) {
                return m;
            }
        }

        // Nachname allein reicht, wenn er eindeutig ist (KI kürzt Vornamen manchmal ab)
        Mitarbeiter einziger = null;
        for (Mitarbeiter m : aktive) {
            if (cleanName.contains(m.getNachname().toLowerCase())) {
                if (einziger != null) {
                    return null; // mehrdeutig
                }
                einziger = m;
            }
        }
        return einziger;
    }

    /**
     * Findet Mitarbeiter anhand des Nachnamens im Dateinamen.
     */
    private Mitarbeiter findMitarbeiterFromFilename(String filename) {
        if (filename == null) {
            return null;
        }
        String cleanFilename = filename.toLowerCase()
                .replaceAll("[_\\-.]", " ")
                .replaceAll("\\s+", " ");

        for (Mitarbeiter ma : mitarbeiterRepository.findAktiveMenschen()) {
            if (cleanFilename.contains(ma.getNachname().toLowerCase())) {
                return ma;
            }
        }
        return null;
    }
}
