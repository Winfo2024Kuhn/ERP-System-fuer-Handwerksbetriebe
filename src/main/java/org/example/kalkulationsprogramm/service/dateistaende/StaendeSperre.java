package org.example.kalkulationsprogramm.service.dateistaende;

import java.util.Optional;

import org.example.kalkulationsprogramm.domain.DateiStaende;
import org.example.kalkulationsprogramm.repository.DateiStaendeRepository;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.stereotype.Component;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;

/**
 * Lässt Schalten, Sichern, Wiederherstellen und Löschen der Stände einer Datei nacheinander laufen. Anzeige und
 * Download lesen ohne Sperre.
 */
@Component
@RequiredArgsConstructor
class StaendeSperre {

    private final DateiStaendeRepository koepfe;
    private final EntityManager entityManager;

    /**
     * Sperrt den Kopfsatz bis zum Ende der laufenden Transaktion; wartet höchstens
     * {@link DateiStaendeRepository#SPERRE_WARTEN_MS} ms, sonst 409. Gibt es keinen Kopfsatz, ist das Ergebnis leer
     * und nichts gesperrt: Ein anderer Aufruf kann ihn gleich danach anlegen.
     */
    Optional<DateiStaende> sperre(String dateiname) {
        try {
            Optional<DateiStaende> kopf = koepfe.findMitSperre(dateiname);
            // Hat dieselbe Transaktion den Satz schon geladen, liefert die Abfrage die alten Werte von vor dem Warten.
            // Neu lesen, solange noch nichts daran geändert ist.
            kopf.ifPresent(entityManager::refresh);
            return kopf;
        } catch (PessimisticLockingFailureException e) {
            throw StaendeFehler.wirdBearbeitet();
        }
    }
}
