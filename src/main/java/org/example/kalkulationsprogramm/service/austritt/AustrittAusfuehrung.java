package org.example.kalkulationsprogramm.service.austritt;

import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.event.SignaturAngabenGeaendert;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Stellt einen Mitarbeiter in eigener Transaktion auf nicht aktiv, mit denselben Folgen wie das Speichern von Hand
 * ({@code MitarbeiterService.save}): Signaturen werden erneuert, und über die Entity merkt das FRITZ!Box-Telefonbuch
 * die Änderung ({@code TelefonbuchAenderungsBeobachter}). Deshalb kein Massen-UPDATE.
 */
@Component
@RequiredArgsConstructor
public class AustrittAusfuehrung {

    private final MitarbeiterRepository repository;
    private final ApplicationEventPublisher ereignisse;

    /**
     * Prüft noch einmal: Seit der Abfrage kann das Datum herausgenommen worden sein.
     *
     * @return ob der Mitarbeiter dadurch nicht mehr aktiv ist
     */
    @Transactional
    public boolean stelleAufNichtAktiv(Long id, LocalDate heute) {
        Mitarbeiter m = repository.findById(id).orElse(null);
        if (m == null || Boolean.FALSE.equals(m.getAktiv()) || !AustrittRegel.ausgeschieden(m.getAustrittsdatum(), heute)) {
            return false;
        }
        m.setAktiv(false);
        repository.save(m);
        ereignisse.publishEvent(SignaturAngabenGeaendert.mitarbeiter(id));
        return true;
    }
}
