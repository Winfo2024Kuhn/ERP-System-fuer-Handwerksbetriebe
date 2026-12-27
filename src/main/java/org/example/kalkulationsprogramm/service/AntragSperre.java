package org.example.kalkulationsprogramm.service;

import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Urlaubsantrag;
import org.example.kalkulationsprogramm.repository.UrlaubsantragRepository;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Der eine Weg, einen Antrag zum Ändern zu laden: erst den Mitarbeiter sperren, dann den Antrag. Lange Krankheit,
 * stündlicher Lauf und Monatsabschluss sperren ebenfalls zuerst den Mitarbeiter; in anderer Reihenfolge warten zwei
 * Transaktionen aufeinander. Kalendertage und Monatsabschluss erst danach lesen, dann gilt der neueste Stand.
 */
@Component
@RequiredArgsConstructor
public class AntragSperre {

    private final UrlaubsantragRepository antraege;
    private final MonatsSaldoSperre sperre;

    /** Beide Sperren halten bis zum Ende der laufenden Transaktion; leer, wenn es den Antrag nicht gibt. */
    Optional<Urlaubsantrag> zumAendern(Long antragId) {
        antraege.findMitarbeiterId(antragId).ifPresent(sperre::sperreMitarbeiter);
        return antraege.findMitSperreById(antragId);
    }

    /** Vor dem Anlegen eines Antrags, der sofort Kalendertage bucht. */
    void sperreMitarbeiter(Long mitarbeiterId) {
        sperre.sperreMitarbeiter(mitarbeiterId);
    }
}
