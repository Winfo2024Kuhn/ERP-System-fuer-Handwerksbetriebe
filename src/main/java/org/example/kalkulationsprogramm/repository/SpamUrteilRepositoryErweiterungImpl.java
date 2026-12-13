package org.example.kalkulationsprogramm.repository;

import java.time.LocalDateTime;

import org.hibernate.dialect.PostgreSQLDialect;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
class SpamUrteilRepositoryErweiterungImpl implements SpamUrteilRepositoryErweiterung {

    private static final String STILL_EINFUEGEN = "INSERT INTO spam_urteil (email_id, urteil, quelle, erstellt_am) "
            + "SELECT :emailId, 'KEIN_SPAM', 'STILL', :jetzt "
            + "WHERE NOT EXISTS (SELECT 1 FROM spam_urteil u WHERE u.email_id = :emailId)";

    /**
     * Fängt auf PostgreSQL den gleichzeitigen Lauf (Antwort und 03:10-Nachlauf) ab, ohne die
     * Transaktion abzubrechen. Die H2-Testdatenbank kennt das nicht – dort genügt das {@code NOT EXISTS}.
     */
    private static final String NUR_POSTGRESQL = " ON CONFLICT (email_id) DO NOTHING";

    private final EntityManager entityManager;

    @Override
    @Transactional
    public int urteileStillFallsOhneUrteil(Long emailId, LocalDateTime jetzt) {
        String sql = istPostgreSql() ? STILL_EINFUEGEN + NUR_POSTGRESQL : STILL_EINFUEGEN;
        return entityManager.createNativeQuery(sql)
                .setParameter("emailId", emailId)
                .setParameter("jetzt", jetzt)
                .executeUpdate();
    }

    private boolean istPostgreSql() {
        return entityManager.getEntityManagerFactory().unwrap(SessionFactoryImplementor.class)
                .getJdbcServices().getDialect() instanceof PostgreSQLDialect;
    }
}
