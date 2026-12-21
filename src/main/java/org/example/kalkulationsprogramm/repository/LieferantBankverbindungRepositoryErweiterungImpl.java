package org.example.kalkulationsprogramm.repository;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.hibernate.dialect.PostgreSQLDialect;
import org.hibernate.engine.spi.SessionFactoryImplementor;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
class LieferantBankverbindungRepositoryErweiterungImpl implements LieferantBankverbindungRepositoryErweiterung {

    private static final String SPALTEN = "INSERT INTO lieferant_bankverbindung (lieferant_id, iban, bic, kontoinhaber, "
            + "bestaetigt, zuletzt_gesehen_am, quelle, aktiv, standard, erstellt_am) ";

    /** PostgreSQL: atomar, eine gleichzeitig angelegte gleiche IBAN gewinnt still. */
    static final String UPSERT = SPALTEN
            + "VALUES (:lieferantId, :iban, :bic, :kontoinhaber, FALSE, :gesehenAm, :quelle, TRUE, FALSE, :erstelltAm) "
            + "ON CONFLICT (lieferant_id, iban) DO NOTHING";

    /** H2-Testdatenbank (ohne Gleichzeitigkeit). */
    private static final String H2_ANLEGEN = SPALTEN
            + "SELECT :lieferantId, :iban, :bic, :kontoinhaber, FALSE, :gesehenAm, :quelle, TRUE, FALSE, :erstelltAm "
            + "WHERE NOT EXISTS (SELECT 1 FROM lieferant_bankverbindung b "
            + "WHERE b.lieferant_id = :lieferantId AND b.iban = :iban)";

    private final EntityManager entityManager;

    @Override
    public int legeUnbestaetigtAn(Long lieferantId, String iban, String bic, String kontoinhaber, String quelle,
            LocalDate gesehenAm, LocalDateTime erstelltAm) {
        return entityManager.createNativeQuery(istPostgreSql() ? UPSERT : H2_ANLEGEN)
                .setParameter("lieferantId", lieferantId)
                .setParameter("iban", iban)
                .setParameter("bic", bic)
                .setParameter("kontoinhaber", kontoinhaber)
                .setParameter("quelle", quelle)
                .setParameter("gesehenAm", gesehenAm)
                .setParameter("erstelltAm", erstelltAm)
                .executeUpdate();
    }

    private boolean istPostgreSql() {
        return entityManager.getEntityManagerFactory().unwrap(SessionFactoryImplementor.class)
                .getJdbcServices().getDialect() instanceof PostgreSQLDialect;
    }
}
