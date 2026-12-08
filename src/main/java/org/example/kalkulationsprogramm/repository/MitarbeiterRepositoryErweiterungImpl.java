package org.example.kalkulationsprogramm.repository;

import java.util.List;

import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
class MitarbeiterRepositoryErweiterungImpl implements MitarbeiterRepositoryErweiterung {

    private static final String KEIN_SYSTEM = "(%s.art IS NULL OR %s.art <> 'SYSTEM')";

    private static final String ALTE_CODES = """
            SELECT m.id, m.login_token FROM mitarbeiter m
             WHERE m.login_token IS NOT NULL
               AND %s
               AND m.id > :nachId
             ORDER BY m.id
             LIMIT :anzahl
            """.formatted(KEIN_SYSTEM.formatted("m", "m"));

    private static final String DOPPELTE_VERWERFEN = """
            UPDATE mitarbeiter m
               SET login_token = NULL
             WHERE m.login_token IS NOT NULL
               AND m.anmelde_code_hash IS NULL
               AND %s
               AND EXISTS (SELECT 1 FROM mitarbeiter a
                            WHERE a.id <> m.id
                              AND %s
                              AND lower(a.login_token) = lower(m.login_token))
            """.formatted(KEIN_SYSTEM.formatted("m", "m"), KEIN_SYSTEM.formatted("a", "a"));

    /** Hash nur ergänzen, Verschlüsselung nur passend zum gültigen Hash – ein neu erzeugter Code gewinnt. */
    private static final String UMSTELLEN = """
            UPDATE mitarbeiter
               SET anmelde_code_verschluesselt = CASE
                       WHEN anmelde_code_verschluesselt IS NULL
                            AND (anmelde_code_hash IS NULL OR anmelde_code_hash = :hash)
                       THEN :verschluesselt ELSE anmelde_code_verschluesselt END,
                   anmelde_code_hash = COALESCE(anmelde_code_hash, :hash),
                   login_token = NULL
             WHERE id = :id
            """;

    private static final String UMSTELLEN_OHNE_SCHLUESSEL = """
            UPDATE mitarbeiter
               SET anmelde_code_hash = COALESCE(anmelde_code_hash, :hash),
                   login_token = NULL
             WHERE id = :id
            """;

    private static final String NUR_LOESCHEN = "UPDATE mitarbeiter SET login_token = NULL WHERE id = :id";

    private final EntityManager entityManager;

    @Override
    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public List<AlterAnmeldeCode> alteAnmeldeCodes(long nachId, int anzahl) {
        List<Object[]> zeilen = entityManager.createNativeQuery(ALTE_CODES)
                .setParameter("nachId", nachId)
                .setParameter("anzahl", anzahl)
                .getResultList();
        return zeilen.stream()
                .map(z -> new AlterAnmeldeCode(((Number) z[0]).longValue(), (String) z[1]))
                .toList();
    }

    @Override
    @Transactional
    public int verwirfAlteCodesMitDoppelterSchreibweise() {
        return entityManager.createNativeQuery(DOPPELTE_VERWERFEN).executeUpdate();
    }

    @Override
    @Transactional
    public void stelleAltenAnmeldeCodeUm(long id, String hash, String verschluesselt) {
        var abfrage = entityManager.createNativeQuery(verschluesselt == null ? UMSTELLEN_OHNE_SCHLUESSEL : UMSTELLEN)
                .setParameter("id", id)
                .setParameter("hash", hash);
        if (verschluesselt != null) {
            abfrage.setParameter("verschluesselt", verschluesselt);
        }
        abfrage.executeUpdate();
    }

    @Override
    @Transactional
    public void loescheAltenAnmeldeCode(long id) {
        entityManager.createNativeQuery(NUR_LOESCHEN).setParameter("id", id).executeUpdate();
    }
}
