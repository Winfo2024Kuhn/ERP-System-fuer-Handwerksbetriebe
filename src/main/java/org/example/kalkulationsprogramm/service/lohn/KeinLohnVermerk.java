package org.example.kalkulationsprogramm.service.lohn;

import java.time.Clock;

import org.example.kalkulationsprogramm.domain.LohnabrechnungKeinLohn;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.repository.LohnabrechnungKeinLohnRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Vermerk „Kein Lohn in diesem Monat“ setzen und entfernen. Beides ist idempotent: zweimal setzen
 * legt keinen zweiten Vermerk an, entfernen ohne Vermerk ist kein Fehler. Setzen geht bis zum
 * laufenden Monat, nicht für künftige.
 */
@Service
@RequiredArgsConstructor
public class KeinLohnVermerk {

    private final MitarbeiterRepository mitarbeiterRepository;
    private final LohnabrechnungKeinLohnRepository repository;
    private final Clock clock;

    @Transactional
    public void setzen(Long mitarbeiterId, Integer jahr, Integer monat) {
        LohnMonatEingabe.pruefe(mitarbeiterId, jahr, monat);
        LohnMonatEingabe.nichtInDerZukunft(jahr, monat, clock);
        Mitarbeiter mitarbeiter = mitarbeiterRepository.findById(mitarbeiterId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Mitarbeiter nicht gefunden."));
        if (!repository.existsByMitarbeiterIdAndJahrAndMonat(mitarbeiterId, jahr, monat)) {
            repository.save(new LohnabrechnungKeinLohn(mitarbeiter, jahr, monat));
        }
    }

    @Transactional
    public void entfernen(Long mitarbeiterId, Integer jahr, Integer monat) {
        LohnMonatEingabe.pruefe(mitarbeiterId, jahr, monat);
        repository.deleteByMitarbeiterIdAndJahrAndMonat(mitarbeiterId, jahr, monat);
    }
}
