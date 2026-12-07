package org.example.kalkulationsprogramm.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MonatsSaldo;
import org.example.kalkulationsprogramm.repository.MonatsSaldoRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

/**
 * Die eine Sperre je Mitarbeiter für Monats-Salden: Cache schreiben, Cache invalidieren, Monat abschließen
 * und öffnen sperren dieselbe Mitarbeiter-Zeile ({@code PESSIMISTIC_WRITE}). So kann ein Abschluss nie einen
 * gerade geschriebenen Cache-Stand überholen und umgekehrt. Läuft immer in der Transaktion des Aufrufers.
 */
@Component
@RequiredArgsConstructor
public class MonatsSaldoSperre {

    private final EntityManager entityManager;
    private final MonatsSaldoRepository monatsSaldoRepository;

    /** Sperrt den Mitarbeiter bis zum Ende der laufenden Transaktion; unbekannt → 404. */
    public Mitarbeiter sperreMitarbeiter(Long id) {
        Mitarbeiter mitarbeiter = entityManager.find(Mitarbeiter.class, id, LockModeType.PESSIMISTIC_WRITE);
        if (mitarbeiter == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Mitarbeiter nicht gefunden");
        }
        return mitarbeiter;
    }

    /** Liest den gespeicherten Monat frisch und gesperrt – nur unter {@link #sperreMitarbeiter} aufrufen. */
    public Optional<MonatsSaldo> gesperrterSaldo(Long id, int jahr, int monat) {
        // Bulk-Invalidierung erhöht @Version außerhalb des Persistence Context.
        // Vor einem Lock-Upgrade zunächst die bekannte Entity auffrischen.
        Optional<MonatsSaldo> verwaltet = monatsSaldoRepository.findByMitarbeiterIdAndJahrAndMonat(id, jahr, monat);
        if (verwaltet.isPresent()) {
            entityManager.refresh(verwaltet.get(), LockModeType.PESSIMISTIC_WRITE);
            return verwaltet;
        }
        // Locking read sieht auch seit dem Snapshot neu angelegte Zeilen.
        Optional<MonatsSaldo> saldo = monatsSaldoRepository.findGesperrt(id, jahr, monat);
        saldo.ifPresent(ms -> entityManager.refresh(ms, LockModeType.PESSIMISTIC_WRITE));
        return saldo;
    }
}
