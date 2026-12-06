package org.example.kalkulationsprogramm.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.example.kalkulationsprogramm.repository.KostenstellenBuchungSql.Abfrage;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import lombok.RequiredArgsConstructor;

/** Führt die Abfragen aus {@link KostenstellenBuchungSql} aus und liest die Zeilen in Records. */
@RequiredArgsConstructor
class KostenstellenBuchungRepositoryErweiterungImpl implements KostenstellenBuchungRepositoryErweiterung {

    private final EntityManager entityManager;

    @Override
    public List<Zeile> findeBuchungen(Sicht sicht, Filter filter, Sortierung sortierung, int offset, int limit) {
        Abfrage abfrage = KostenstellenBuchungSql.seite(sicht, filter, sortierung);
        if (abfrage == null) {
            return List.of();
        }
        return zeilen(query(abfrage).setFirstResult(offset).setMaxResults(limit)).stream()
                .map(KostenstellenBuchungRepositoryErweiterungImpl::zeile).toList();
    }

    @Override
    public Summe summiereBuchungen(Sicht sicht, Filter filter) {
        Abfrage abfrage = KostenstellenBuchungSql.summe(sicht, filter);
        if (abfrage == null) {
            return new Summe(0, BigDecimal.ZERO);
        }
        Object[] z = zeilen(query(abfrage)).get(0);
        return new Summe(zahl(z[0]), betrag(z[1]));
    }

    @Override
    public List<MonatsSumme> monatsSummen(Sicht sicht, long kostenstelleId, int jahr) {
        Abfrage abfrage = KostenstellenBuchungSql.monatsSummen(sicht, kostenstelleId, jahr);
        if (abfrage == null) {
            return List.of();
        }
        return zeilen(query(abfrage)).stream()
                .map(z -> new MonatsSumme((int) zahl(z[0]), betrag(z[1]), betrag(z[2]))).toList();
    }

    @Override
    public List<LieferantSumme> groessteLieferanten(Sicht sicht, Filter filter, int anzahl) {
        if (filter.jahr() == null) {
            throw new IllegalArgumentException("Die größten Lieferanten gibt es nur für ein Jahr.");
        }
        Abfrage abfrage = KostenstellenBuchungSql.groessteLieferanten(sicht, filter);
        if (abfrage == null) {
            return List.of();
        }
        return zeilen(query(abfrage).setMaxResults(anzahl)).stream()
                .map(z -> new LieferantSumme(zahlOderNull(z[0]), (String) z[1], betrag(z[2]), zahl(z[3]))).toList();
    }

    @Override
    public long zaehleBuchungenOhneDatum(Sicht sicht, long kostenstelleId) {
        Abfrage abfrage = KostenstellenBuchungSql.ohneDatum(sicht, kostenstelleId);
        return abfrage == null ? 0 : zahl(query(abfrage).getSingleResult());
    }

    @Override
    public List<JahresSumme> jahresSummenJeKostenstelle(Sicht sicht, int jahr, Integer monat) {
        Abfrage abfrage = KostenstellenBuchungSql.jahresSummenJeKostenstelle(sicht, jahr, monat);
        if (abfrage == null) {
            return List.of();
        }
        return zeilen(query(abfrage)).stream()
                .map(z -> new JahresSumme(zahl(z[0]), betrag(z[1]), betrag(z[2]), zahl(z[3]))).toList();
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

    private static Zeile zeile(Object[] z) {
        Long start = zahlOderNull(z[11]);
        Long prozent = zahlOderNull(z[9]);
        return new Zeile((String) z[0], zahl(z[1]), datum(z[2]), zahlOderNull(z[3]), (String) z[4], (String) z[5],
                (String) z[6], betrag(z[7]), betrag(z[8]), prozent == null ? null : prozent.intValue(),
                (int) zahl(z[10]), start == null ? null : start.intValue(), (String) z[12], zahlOderNull(z[13]),
                zahlOderNull(z[14]), (String) z[15], (String) z[16], zahl(z[17]) == 1);
    }

    // Die Treiber liefern je nach Datenbank Long, Integer oder BigDecimal bzw. Date oder LocalDate.

    private static long zahl(Object wert) {
        return ((Number) wert).longValue();
    }

    private static Long zahlOderNull(Object wert) {
        return wert == null ? null : ((Number) wert).longValue();
    }

    private static BigDecimal betrag(Object wert) {
        return wert instanceof BigDecimal b ? b : new BigDecimal(wert.toString());
    }

    private static LocalDate datum(Object wert) {
        if (wert == null) {
            return null;
        }
        return wert instanceof java.sql.Date d ? d.toLocalDate() : (LocalDate) wert;
    }
}
