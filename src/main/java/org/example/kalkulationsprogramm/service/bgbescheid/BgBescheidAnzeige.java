package org.example.kalkulationsprogramm.service.bgbescheid;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.BgBeitragsbescheid;
import org.example.kalkulationsprogramm.dto.bgbescheid.BgBescheidDto;
import org.example.kalkulationsprogramm.repository.BgBeitragsbescheidFassungRepository;
import org.example.kalkulationsprogramm.repository.BgBeitragsbescheidRepository;
import org.example.kalkulationsprogramm.service.pdf.AbgelegtePdf;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Baut {@link BgBescheidDto}s (mit Satz und Anzahl Fassungen – für eine ganze Seite in einer
 * Gruppen-Abfrage, kein N+1) und findet die PDF eines Bescheids.
 */
@Component
@RequiredArgsConstructor
public class BgBescheidAnzeige {

    static final String PDF_ERSATZNAME = "bg-bescheid.pdf";

    private final BgBeitragsbescheidRepository bescheidRepository;
    private final BgBeitragsbescheidFassungRepository fassungRepository;
    private final BgBescheidDateiablage dateiablage;

    public BgBescheidDto dto(BgBeitragsbescheid bescheid) {
        return dtos(List.of(bescheid)).get(bescheid.getJahr());
    }

    /** DTOs je Jahr; die Fassungen aller Bescheide werden in einer Abfrage gezählt. */
    public Map<Integer, BgBescheidDto> dtos(List<BgBeitragsbescheid> bescheide) {
        Map<Integer, BgBescheidDto> jeJahr = new HashMap<>();
        if (bescheide.isEmpty()) {
            return jeJahr;
        }
        Map<Long, Long> anzahl = anzahlFassungen(bescheide);
        for (BgBeitragsbescheid b : bescheide) {
            jeJahr.put(b.getJahr(), new BgBescheidDto(b.getId(), b.getJahr(), b.getBeitrag(), b.getLohnsumme(),
                    BgSatzRegel.satz(b.getBeitrag(), b.getLohnsumme()), b.getPdfOriginalname(), b.getEingetragenAm(),
                    b.getGeaendertAm(), b.getGeaendertVon(), anzahl.getOrDefault(b.getId(), 0L)));
        }
        return jeJahr;
    }

    /** Die PDF eines Bescheids; leer ohne Bescheid, ohne Datei oder bei ungültigem Pfad. */
    @Transactional(readOnly = true)
    public Optional<AbgelegtePdf> pdf(Long bescheidId) {
        if (bescheidId == null) {
            return Optional.empty();
        }
        return bescheidRepository.findById(bescheidId).flatMap(b -> dateiablage.finde(b.getPdfDateiname())
                .map(pfad -> new AbgelegtePdf(pfad, anzeigeName(b.getPdfOriginalname()))));
    }

    static String anzeigeName(String originalname) {
        return originalname != null && !originalname.isBlank() ? originalname : PDF_ERSATZNAME;
    }

    private Map<Long, Long> anzahlFassungen(List<BgBeitragsbescheid> bescheide) {
        List<Long> ids = bescheide.stream().map(BgBeitragsbescheid::getId).toList();
        Map<Long, Long> anzahl = new HashMap<>();
        for (Object[] zeile : fassungRepository.anzahlJeBescheid(ids)) {
            if (zeile != null && zeile.length >= 2 && zeile[0] instanceof Long id && zeile[1] instanceof Number n) {
                anzahl.put(id, n.longValue());
            }
        }
        return anzahl;
    }
}
