package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.NummernBereich;
import org.example.kalkulationsprogramm.domain.NummernZaehler;
import org.hibernate.dialect.PostgreSQLDialect;
import org.hibernate.engine.spi.SessionFactoryImplementor;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
class NummernZaehlerErweiterungImpl implements NummernZaehlerErweiterung {

    /**
     * Zwei gleichzeitige Erste eines Monats: Der zweite Befehl wartet auf den ersten und legt dann nichts an.
     * Ohne ON CONFLICT bräche PostgreSQL die zweite Transaktion ab.
     */
    private static final String ANLEGEN = "INSERT INTO nummern_zaehler (bereich, zeitraum, kunde_id, naechste) "
            + "VALUES (:bereich, :zeitraum, :kundeId, :naechste) ON CONFLICT (bereich, zeitraum, kunde_id) DO NOTHING";

    /** H2-Testdatenbank kennt ON CONFLICT nicht; Unit-Tests laufen ohne Gleichzeitigkeit. */
    private static final String H2_ANLEGEN = "INSERT INTO nummern_zaehler (bereich, zeitraum, kunde_id, naechste) "
            + "SELECT :bereich, :zeitraum, :kundeId, :naechste WHERE NOT EXISTS (SELECT 1 FROM nummern_zaehler z "
            + "WHERE z.bereich = :bereich AND z.zeitraum = :zeitraum AND z.kunde_id = :kundeId)";

    private final EntityManager entityManager;

    @Override
    public NummernZaehler sperreOderLegeAn(NummernBereich bereich, String zeitraum, long kundeId, long ersteZahl) {
        entityManager.createNativeQuery(istPostgreSql() ? ANLEGEN : H2_ANLEGEN)
                .setParameter("bereich", bereich.name())
                .setParameter("zeitraum", zeitraum)
                .setParameter("kundeId", kundeId)
                .setParameter("naechste", ersteZahl)
                .executeUpdate();
        NummernZaehler zaehler = entityManager.createQuery("SELECT z FROM NummernZaehler z WHERE z.bereich = :bereich "
                + "AND z.zeitraum = :zeitraum AND z.kundeId = :kundeId", NummernZaehler.class)
                .setParameter("bereich", bereich)
                .setParameter("zeitraum", zeitraum)
                .setParameter("kundeId", kundeId)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                .getSingleResult();
        // Hat dieselbe Sitzung den Zähler vorher schon geladen, liefert die Abfrage das alte Objekt
        entityManager.refresh(zaehler);
        return zaehler;
    }

    private boolean istPostgreSql() {
        return entityManager.getEntityManagerFactory().unwrap(SessionFactoryImplementor.class)
                .getJdbcServices().getDialect() instanceof PostgreSQLDialect;
    }
}
