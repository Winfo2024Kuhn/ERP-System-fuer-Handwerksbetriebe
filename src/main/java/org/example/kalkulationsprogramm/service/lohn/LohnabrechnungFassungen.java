package org.example.kalkulationsprogramm.service.lohn;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Lohnabrechnung;
import org.example.kalkulationsprogramm.domain.LohnabrechnungFassung;
import org.example.kalkulationsprogramm.dto.LohnabrechnungFassungDto;
import org.example.kalkulationsprogramm.repository.LohnabrechnungFassungRepository;
import org.example.kalkulationsprogramm.repository.LohnabrechnungRepository;
import org.example.kalkulationsprogramm.service.LohnabrechnungService.PdfDatei;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Frühere Fassungen von Lohnabrechnungen: Bevor {@link LohnabrechnungBearbeiten} oder eine Korrektur-Mail
 * des Steuerberaters ({@code SteuerberaterLohnabrechnungAblage}) Bruttolohn oder PDF ändert, sichert
 * {@link #sichere} den bisherigen Stand (Datei, Dateiname, Brutto, Netto) mit Zeitpunkt
 * und Benutzer. Keine Datei wird gelöscht; die PDF einer Fassung liefert {@link #pdf}.
 */
@Service
@RequiredArgsConstructor
public class LohnabrechnungFassungen {

    static final int MAX_BENUTZER = 200;
    private static final String NICHT_GEFUNDEN = "Lohnabrechnung nicht gefunden.";

    private final LohnabrechnungFassungRepository fassungRepository;
    private final LohnabrechnungRepository lohnabrechnungRepository;
    private final LohnabrechnungDateiablage dateiablage;
    private final Clock clock;

    /**
     * Speichert den jetzigen Stand der Abrechnung als Fassung. In der Transaktion der Änderung aufrufen,
     * damit beides zusammen gespeichert oder zurückgerollt wird.
     *
     * @param ersetztVon Anzeigename des angemeldeten Benutzers; leer = unbekannt
     */
    public LohnabrechnungFassung sichere(Lohnabrechnung abrechnung, String ersetztVon) {
        LohnabrechnungFassung fassung = new LohnabrechnungFassung();
        fassung.setLohnabrechnung(abrechnung);
        fassung.setGespeicherterDateiname(abrechnung.getGespeicherterDateiname());
        fassung.setOriginalDateiname(abrechnung.getOriginalDateiname());
        fassung.setBruttolohn(abrechnung.getBruttolohn());
        fassung.setNettolohn(abrechnung.getNettolohn());
        fassung.setErsetztAm(LocalDateTime.now(clock));
        fassung.setErsetztVon(benutzer(ersetztVon));
        return fassungRepository.save(fassung);
    }

    /** Alle Fassungen einer Abrechnung, die neueste zuerst; 404, wenn es die Abrechnung nicht gibt. */
    @Transactional(readOnly = true)
    public List<LohnabrechnungFassungDto> liste(Long lohnabrechnungId) {
        if (lohnabrechnungId == null || !lohnabrechnungRepository.existsById(lohnabrechnungId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, NICHT_GEFUNDEN);
        }
        return fassungRepository.findByLohnabrechnungIdOrderByErsetztAmDescIdDesc(lohnabrechnungId).stream()
                .map(LohnabrechnungFassungen::dto)
                .toList();
    }

    /** Die PDF einer Fassung; leer, wenn es die Fassung, ihre Datei oder einen gültigen Pfad nicht gibt. */
    @Transactional(readOnly = true)
    public Optional<PdfDatei> pdf(Long fassungId) {
        if (fassungId == null) {
            return Optional.empty();
        }
        return fassungRepository.findById(fassungId).flatMap(f -> dateiablage.finde(f.getGespeicherterDateiname())
                .map(pfad -> new PdfDatei(pfad,
                        f.getOriginalDateiname() != null ? f.getOriginalDateiname() : "lohnabrechnung.pdf")));
    }

    private static LohnabrechnungFassungDto dto(LohnabrechnungFassung f) {
        boolean hatPdf = f.getGespeicherterDateiname() != null && !f.getGespeicherterDateiname().isBlank();
        return new LohnabrechnungFassungDto(f.getId(), f.getErsetztAm(), f.getErsetztVon(), f.getBruttolohn(),
                f.getNettolohn(), f.getOriginalDateiname(), hatPdf,
                hatPdf ? "/api/lohnabrechnungen/fassungen/" + f.getId() + "/download" : null);
    }

    private static String benutzer(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        String ohneSteuerzeichen = name.replaceAll("\\p{Cntrl}", " ").strip();
        return ohneSteuerzeichen.length() > MAX_BENUTZER ? ohneSteuerzeichen.substring(0, MAX_BENUTZER)
                : ohneSteuerzeichen;
    }
}
