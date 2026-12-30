package org.example.kalkulationsprogramm.service;

import java.time.Clock;
import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Mitarbeiter.MitarbeiterErstellenDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.MitarbeiterPositionRepository;
import org.example.kalkulationsprogramm.service.austritt.AustrittRegel;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/** Überträgt Position, Austrittsdatum und aktiv/nicht aktiv aus dem Mitarbeiter-Formular. */
@Component
@RequiredArgsConstructor
class PositionUndAustritt {

    private final MitarbeiterPositionRepository positionen;
    private final Clock clock;

    /**
     * Erst aufrufen, wenn das neue Eintrittsdatum schon gesetzt ist. Felder, die im JSON fehlen, bleiben unverändert.
     *
     * @throws UngueltigeEingabeException bei unbekannter Position oder unpassendem Austrittsdatum
     */
    void uebernehme(MitarbeiterErstellenDto dto, Mitarbeiter m) {
        if (dto.isPositionGesendet()) {
            m.setPosition(dto.getPositionId() == null ? null : positionen.findById(dto.getPositionId()).orElseThrow(
                    () -> new UngueltigeEingabeException("Diese Position gibt es nicht mehr. Bitte wähle eine andere.")));
        }
        LocalDate bisher = m.getAustrittsdatum();
        LocalDate austritt = dto.isAustrittsdatumGesendet() ? dto.getAustrittsdatum() : bisher;
        AustrittRegel.pruefeZeitraum(m.getEintrittsdatum(), austritt);
        boolean gewuenscht = dto.getAktiv() == null || dto.getAktiv();
        boolean warAktiv = !Boolean.FALSE.equals(m.getAktiv());
        m.setAktiv(AustrittRegel.aktivNachSpeichern(gewuenscht, warAktiv, bisher, austritt, LocalDate.now(clock)));
        m.setAustrittsdatum(austritt);
    }
}
