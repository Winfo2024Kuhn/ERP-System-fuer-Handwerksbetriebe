package org.example.kalkulationsprogramm.service;

import jakarta.persistence.EntityManager;
import org.example.kalkulationsprogramm.repository.AbwesenheitRepository;
import org.example.kalkulationsprogramm.repository.MonatsSaldoRepository;
import org.example.kalkulationsprogramm.repository.ZeitbuchungRepository;
import org.example.kalkulationsprogramm.repository.ZeitkontoKorrekturRepository;

/**
 * Baut Monats-Saldo-Cache, Rechnung und Sperre für Unit-Tests aus gemockten Repositories zusammen –
 * so prüfen die Tests das echte Zusammenspiel von {@link MonatsSaldoService}, {@link MonatsSaldoBerechnung}
 * und {@link MonatsSaldoSperre}, ohne Spring.
 */
public record MonatsSaldoTestAufbau(MonatsSaldoBerechnung berechnung, MonatsSaldoSperre sperre,
                                   MonatsSaldoService saldoService) {

    public static MonatsSaldoTestAufbau aus(MonatsSaldoRepository monatsSaldoRepository,
                                            ZeitbuchungRepository zeitbuchungRepository,
                                            AbwesenheitRepository abwesenheitRepository,
                                            ZeitkontoKorrekturRepository korrekturRepository,
                                            ZeitkontoService zeitkontoService,
                                            TagesSollService tagesSollService,
                                            EntityManager entityManager) {
        MonatsSaldoBerechnung berechnung = new MonatsSaldoBerechnung(zeitbuchungRepository, abwesenheitRepository,
                korrekturRepository, zeitkontoService, tagesSollService);
        MonatsSaldoSperre sperre = new MonatsSaldoSperre(entityManager, monatsSaldoRepository);
        return new MonatsSaldoTestAufbau(berechnung, sperre,
                new MonatsSaldoService(monatsSaldoRepository, berechnung, sperre));
    }
}
