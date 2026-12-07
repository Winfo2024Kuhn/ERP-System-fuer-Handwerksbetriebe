package org.example.kalkulationsprogramm.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.domain.Lohnabrechnung;
import org.example.kalkulationsprogramm.dto.LohnabrechnungDto;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.repository.LohnabrechnungRepository;
import org.example.kalkulationsprogramm.service.lohn.LohnabrechnungAnzeige;
import org.example.kalkulationsprogramm.service.lohn.LohnabrechnungDateiablage;
import org.example.kalkulationsprogramm.util.SeitenAnfrage;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * Service für Lohnabrechnungs-Verwaltung. Listen tragen die Zahl der früheren Fassungen
 * ({@link LohnabrechnungAnzeige}). Löschen entfernt die Abrechnung samt Fassungen (ON DELETE CASCADE),
 * die PDF-Dateien bleiben im Ordner.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LohnabrechnungService {

    private final LohnabrechnungRepository lohnabrechnungRepository;
    private final LohnabrechnungAnzeige anzeige;
    private final LohnabrechnungDateiablage dateiablage;

    /**
     * Findet alle Lohnabrechnungen eines Mitarbeiters.
     */
    @Transactional(readOnly = true)
    public List<LohnabrechnungDto> findByMitarbeiterId(Long mitarbeiterId) {
        return anzeige.dtos(lohnabrechnungRepository.findByMitarbeiterIdOrderByJahrDescMonatDesc(mitarbeiterId));
    }

    /**
     * Liste „Lohnabrechnungen im System“: ein Jahr, wahlweise ein Monat (1 … 12) und ein Steuerberater
     * ({@code null} = alle), seitenweise aus der Datenbank.
     */
    @Transactional(readOnly = true)
    public Seite<LohnabrechnungDto> suche(int jahr, Integer monat, Long steuerberaterId, int seite,
            int groesse) {
        if (monat != null && (monat < 1 || monat > 12)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bitte einen Monat zwischen 1 und 12 angeben.");
        }
        Page<Lohnabrechnung> treffer = lohnabrechnungRepository.suche(jahr, monat, steuerberaterId,
                SeitenAnfrage.von(seite, groesse, SeitenAnfrage.MAX_GROESSE, null));
        return new Seite<>(anzeige.dtos(treffer.getContent()), treffer.getTotalElements(), treffer.getNumber(),
                treffer.getSize());
    }

    /**
     * Findet alle verfügbaren Jahre.
     */
    @Transactional(readOnly = true)
    public List<Integer> findAvailableYears() {
        return lohnabrechnungRepository.findDistinctJahre();
    }

    /**
     * Findet eine Lohnabrechnung nach ID.
     */
    @Transactional(readOnly = true)
    public LohnabrechnungDto findById(Long id) {
        return lohnabrechnungRepository.findById(id)
                .map(anzeige::dto)
                .orElse(null);
    }

    /**
     * Speichert eine Lohnabrechnung.
     */
    @Transactional
    public Lohnabrechnung save(Lohnabrechnung lohnabrechnung) {
        return lohnabrechnungRepository.save(lohnabrechnung);
    }

    /**
     * PDF-Datei einer Lohnabrechnung mit Anzeigename für den Download.
     */
    public record PdfDatei(Path pfad, String anzeigeName) {}

    /**
     * Löst die PDF-Datei einer Lohnabrechnung auf ({@link LohnabrechnungDateiablage#finde}: Lohnabrechnungs-
     * Ordner, ältere Importe noch im E-Mail-Anhang-Ordner). Leer ohne Datei.
     */
    @Transactional(readOnly = true)
    public Optional<PdfDatei> findPdf(Long id) {
        return lohnabrechnungRepository.findById(id).flatMap(la -> {
            String gespeichert = la.getGespeicherterDateiname();
            Optional<Path> datei = dateiablage.finde(gespeichert);
            if (datei.isEmpty() && gespeichert != null && !gespeichert.isBlank()) {
                log.warn("[Lohnabrechnung] PDF-Datei nicht gefunden für ID {}", id);
            }
            return datei.map(pfad -> new PdfDatei(pfad,
                    la.getOriginalDateiname() != null ? la.getOriginalDateiname() : "lohnabrechnung.pdf"));
        });
    }

    /**
     * Löscht eine Lohnabrechnung.
     */
    @Transactional
    public void delete(Long id) {
        lohnabrechnungRepository.deleteById(id);
    }
}
