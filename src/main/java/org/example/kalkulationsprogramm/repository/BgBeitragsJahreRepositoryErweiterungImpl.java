package org.example.kalkulationsprogramm.repository;

import java.util.List;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import lombok.RequiredArgsConstructor;

/** Führt die Jahres-Abfragen der BG-Übersicht als natives SQL mit Named-Params aus. */
@RequiredArgsConstructor
class BgBeitragsJahreRepositoryErweiterungImpl implements BgBeitragsJahreRepositoryErweiterung {

    private static final String JAHRE = "WITH jahre AS ("
            + " SELECT l.jahr AS jahr FROM lohnabrechnung l WHERE l.bruttolohn > 0"
            + " UNION SELECT b.jahr FROM bg_beitragsbescheid b"
            + " UNION SELECT CAST(:vorjahr AS INTEGER)"
            + " UNION SELECT CAST(:laufendesJahr AS INTEGER))";

    private final EntityManager entityManager;

    @Override
    public List<Integer> jahreSeite(int vorjahr, int laufendesJahr, int anzahl, int ab) {
        List<?> zeilen = abfrage(JAHRE + " SELECT jahr FROM jahre ORDER BY jahr DESC", vorjahr, laufendesJahr)
                .setFirstResult(ab).setMaxResults(anzahl).getResultList();
        return zeilen.stream().map(z -> ((Number) z).intValue()).toList();
    }

    @Override
    public long anzahlJahre(int vorjahr, int laufendesJahr) {
        return ((Number) abfrage(JAHRE + " SELECT COUNT(*) FROM jahre", vorjahr, laufendesJahr)
                .getSingleResult()).longValue();
    }

    private Query abfrage(String sql, int vorjahr, int laufendesJahr) {
        return entityManager.createNativeQuery(sql)
                .setParameter("vorjahr", vorjahr)
                .setParameter("laufendesJahr", laufendesJahr);
    }
}
