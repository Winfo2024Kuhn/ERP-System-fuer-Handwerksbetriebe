package org.example.kalkulationsprogramm.service.skonto;

import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.domain.Skonto;
import org.example.kalkulationsprogramm.domain.SkontoModus;
import org.example.kalkulationsprogramm.dto.Skonto.SkontoEinstellungDto;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Liest und speichert die Skonto-Vorgabe der Firma. Eigener Weg neben den Firmendaten, weil nur Admins sie ändern
 * dürfen; bestehende Entwürfe und gebuchte Rechnungen ändert sie nie.
 */
@Service
@RequiredArgsConstructor
public class SkontoEinstellungService {

    static final String MODUS_UNBEKANNT = "Bitte auswählen, für wen das Skonto gilt.";

    private final FirmeninformationRepository firmeninformationen;

    @Transactional(readOnly = true)
    public SkontoEinstellungDto lese() {
        return firmeninformationen.findFirmeninformation().map(SkontoEinstellungService::alsDto)
                .orElse(new SkontoEinstellungDto(SkontoModus.AUS.name(), null, null));
    }

    /** @throws ResponseStatusException 400 bei unbekanntem Modus oder ungültigen Werten */
    @Transactional
    public SkontoEinstellungDto speichere(SkontoEinstellungDto eingabe) {
        SkontoModus modus = modus(eingabe.modus());
        Skonto skonto = modus == SkontoModus.FUER_ALLE ? SkontoEingabe.geprueft(eingabe.prozent(), eingabe.tage())
                : SkontoEingabe.geprueftOderKeines(eingabe.prozent(), eingabe.tage());
        Firmeninformation firma = firmeninformationen.getOrCreate();
        firma.setSkontoModus(modus);
        firma.setSkontoProzent(skonto.prozent());
        firma.setSkontoTage(skonto.tage());
        return alsDto(firmeninformationen.save(firma));
    }

    private static SkontoEinstellungDto alsDto(Firmeninformation firma) {
        Skonto skonto = firma.skonto();
        return new SkontoEinstellungDto(firma.getSkontoModus().name(), skonto.prozent(), skonto.tage());
    }

    private static SkontoModus modus(String text) {
        for (SkontoModus modus : SkontoModus.values()) {
            if (modus.name().equals(text)) {
                return modus;
            }
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, MODUS_UNBEKANNT);
    }
}
