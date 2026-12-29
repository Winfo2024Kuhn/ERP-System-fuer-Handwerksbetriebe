package org.example.kalkulationsprogramm.repository;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.repository.VergangeneKettenSql.Abfrage;
import org.hibernate.dialect.PostgreSQLDialect;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import lombok.RequiredArgsConstructor;

/** Führt die Abfragen aus {@link VergangeneKettenSql} aus und liest die Zeilen in Records. */
@RequiredArgsConstructor
class VergangeneKettenRepositoryErweiterungImpl implements VergangeneKettenRepositoryErweiterung {

    private final EntityManager entityManager;

    @Override
    public Page<Kette> findeVergangeneKetten(Filter filter, Pageable seite) {
        if (filter.sichtbareTypen().isEmpty()) {
            return Page.empty(seite);
        }
        Query query = query(VergangeneKettenSql.seite(filter, schrittweite()));
        List<Object[]> zeilen = zeilen(query.setFirstResult((int) seite.getOffset()).setMaxResults(seite.getPageSize()));
        long gesamt = zeilen.isEmpty() ? 0 : zahl(zeilen.getFirst()[3]);
        if (zeilen.isEmpty() && seite.getOffset() > 0) {
            // Hinter der letzten Seite fehlt die Anzahl, die sonst jede Zeile mitbringt
            List<Object[]> erste = zeilen(query.setFirstResult(0).setMaxResults(1));
            gesamt = erste.isEmpty() ? 0 : zahl(erste.getFirst()[3]);
        }
        return new PageImpl<>(zeilen.stream()
                .map(z -> new Kette(zahl(z[0]), zahl(z[1]) == 1, zahl(z[2]) == 1)).toList(), seite, gesamt);
    }

    @Override
    public List<Mitglied> findeKettenMitglieder(Collection<Long> kettenIds, Set<LieferantDokumentTyp> sichtbareTypen) {
        if (kettenIds.isEmpty() || sichtbareTypen.isEmpty()) {
            return List.of();
        }
        return zeilen(query(VergangeneKettenSql.mitglieder(kettenIds, sichtbareTypen, schrittweite()))).stream()
                .map(z -> new Mitglied(zahl(z[0]), zahl(z[1]))).toList();
    }

    @Override
    public List<Verknuepfung> findeVerknuepfungenZwischen(Collection<Long> dokumentIds) {
        if (dokumentIds.isEmpty()) {
            return List.of();
        }
        Set<Long> ids = new HashSet<>(dokumentIds);
        return zeilen(entityManager.createNativeQuery(VergangeneKettenSql.VERKNUEPFUNGEN).setParameter("ids", ids))
                .stream().map(z -> new Verknuepfung(zahl(z[0]), zahl(z[1])))
                .filter(v -> ids.contains(v.verknuepftId())).toList();
    }

    /** 0 = die Datenbank beendet die Rekursion selbst; Begründung in {@link VergangeneKettenSql}. */
    private int schrittweite() {
        var dialekt = entityManager.getEntityManagerFactory().unwrap(SessionFactoryImplementor.class)
                .getJdbcServices().getDialect();
        return dialekt instanceof PostgreSQLDialect ? 0 : 1;
    }

    private Query query(Abfrage abfrage) {
        Query query = entityManager.createNativeQuery(abfrage.sql());
        abfrage.parameter().forEach(query::setParameter);
        return query;
    }

    @SuppressWarnings("unchecked")
    private static List<Object[]> zeilen(Query query) {
        return query.getResultList();
    }

    /** Die Treiber liefern je nach Datenbank Long, Integer oder BigDecimal. */
    private static long zahl(Object wert) {
        return ((Number) wert).longValue();
    }
}
