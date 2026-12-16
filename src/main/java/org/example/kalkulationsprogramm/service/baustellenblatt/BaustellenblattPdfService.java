package org.example.kalkulationsprogramm.service.baustellenblatt;

import java.time.Clock;
import java.time.LocalDate;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.example.kalkulationsprogramm.service.pdf.PdfFirmenDesign;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Baustellenblatt eines Projekts oder einer Anfrage als PDF zum Ausdrucken: Kopfangaben (Projekt,
 * Auftragsnummer bzw. Anfrage-Nr., Kunde, Adresse, Kundennummer, Druckdatum), darunter ein
 * Karo für Skizzen und Notizen von Hand. Das PDF wird nur ausgeliefert, nirgends gespeichert.
 * Druckdatum aus der injizierten {@link Clock} (Berliner Zeit).
 */
@Service
@RequiredArgsConstructor
public class BaustellenblattPdfService {

    private static final int MAX_NAMENSTEIL = 60;

    private final ProjektRepository projektRepository;
    private final AnfrageRepository anfrageRepository;
    private final PdfFirmenDesign pdfFirmenDesign;
    private final Clock clock;

    @Transactional(readOnly = true)
    public BaustellenblattPdf fuerProjekt(Long projektId) {
        Projekt projekt = projektRepository.findById(projektId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Projekt nicht gefunden."));
        BaustellenblattDaten daten = BaustellenblattDaten.ausProjekt(projekt, heute());
        String namensteil = sichererNamensteil(projekt.getAuftragsnummer());
        String dateiname = "Baustellenblatt_" + (namensteil != null ? namensteil : String.valueOf(projekt.getId())) + ".pdf";
        return new BaustellenblattPdf(BaustellenblattLayout.zeichne(daten, pdfFirmenDesign.laden()), dateiname);
    }

    @Transactional(readOnly = true)
    public BaustellenblattPdf fuerAnfrage(Long anfrageId) {
        Anfrage anfrage = anfrageRepository.findById(anfrageId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Anfrage nicht gefunden."));
        BaustellenblattDaten daten = BaustellenblattDaten.ausAnfrage(anfrage, heute());
        return new BaustellenblattPdf(BaustellenblattLayout.zeichne(daten, pdfFirmenDesign.laden()),
                "Baustellenblatt_Anfrage_" + anfrage.getId() + ".pdf");
    }

    private LocalDate heute() {
        return LocalDate.now(clock);
    }

    /** Nur {@code A–Z a–z 0–9 _ -}, alles andere wird „_“; {@code null}, wenn nichts bleibt. */
    static String sichererNamensteil(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String sicher = text.strip().replaceAll("[^A-Za-z0-9_-]", "_");
        return sicher.length() > MAX_NAMENSTEIL ? sicher.substring(0, MAX_NAMENSTEIL) : sicher;
    }
}
