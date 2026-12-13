package org.example.kalkulationsprogramm.repository;

import java.time.LocalDate;
import java.util.List;

import org.hibernate.dialect.PostgreSQLDialect;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
class KiTagesverbrauchRepositoryErweiterungImpl implements KiTagesverbrauchRepositoryErweiterung {

    /**
     * Ein Befehl, atomar: legt die Zeile mit 1 an oder zählt hoch, aber nur unter der Grenze. Bei
     * erreichter Grenze liefert {@code RETURNING} keine Zeile – auch bei gleichzeitigen Aufrufen.
     */
    private static final String UPSERT = "INSERT INTO ki_tagesverbrauch (funktion, tag, anzahl) "
            + "VALUES (:funktion, :tag, 1) "
            + "ON CONFLICT (funktion, tag) DO UPDATE SET anzahl = ki_tagesverbrauch.anzahl + 1 "
            + "WHERE ki_tagesverbrauch.anzahl < :grenze RETURNING anzahl";

    /** H2-Testdatenbank: erst hochzählen, sonst anlegen (Unit-Tests laufen ohne Gleichzeitigkeit). */
    private static final String H2_HOCHZAEHLEN = "UPDATE ki_tagesverbrauch SET anzahl = anzahl + 1 "
            + "WHERE funktion = :funktion AND tag = :tag AND anzahl < :grenze";
    private static final String H2_ANLEGEN = "INSERT INTO ki_tagesverbrauch (funktion, tag, anzahl) "
            + "SELECT :funktion, :tag, 1 WHERE NOT EXISTS "
            + "(SELECT 1 FROM ki_tagesverbrauch v WHERE v.funktion = :funktion AND v.tag = :tag)";

    private final EntityManager entityManager;

    @Override
    @Transactional
    public boolean reserviere(String funktion, LocalDate tag, int grenze) {
        if (grenze <= 0) {
            return false;
        }
        if (istPostgreSql()) {
            List<?> zeilen = entityManager.createNativeQuery(UPSERT)
                    .setParameter("funktion", funktion)
                    .setParameter("tag", tag)
                    .setParameter("grenze", grenze)
                    .getResultList();
            return !zeilen.isEmpty();
        }
        int hochgezaehlt = entityManager.createNativeQuery(H2_HOCHZAEHLEN)
                .setParameter("funktion", funktion)
                .setParameter("tag", tag)
                .setParameter("grenze", grenze)
                .executeUpdate();
        if (hochgezaehlt > 0) {
            return true;
        }
        return entityManager.createNativeQuery(H2_ANLEGEN)
                .setParameter("funktion", funktion)
                .setParameter("tag", tag)
                .executeUpdate() > 0;
    }

    private boolean istPostgreSql() {
        return entityManager.getEntityManagerFactory().unwrap(SessionFactoryImplementor.class)
                .getJdbcServices().getDialect() instanceof PostgreSQLDialect;
    }
}
