package org.example.kalkulationsprogramm.repository;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.service.preisuebernahme.PreisQuellen;

import org.hibernate.dialect.PostgreSQLDialect;
import org.hibernate.engine.spi.SessionFactoryImplementor;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import lombok.RequiredArgsConstructor;

/** Führt die Abfragen der „Neuen Artikelnummern“ als natives SQL mit Named-Params aus. */
@RequiredArgsConstructor
class OffeneArtikelnummernRepositoryErweiterungImpl implements OffeneArtikelnummernRepositoryErweiterung {

    private static final String SCHLUESSEL = "UPPER(TRIM(p.externe_artikelnummer))";

    /** Alle offenen Positionen, je Nummer nach Belegdatum gereiht (Rang 1 = neuester Beleg). */
    private static final String KANDIDATEN = "WITH kandidaten AS (SELECT " + SCHLUESSEL + " AS schluessel,"
            + " TRIM(p.externe_artikelnummer) AS nummer, p.bezeichnung, p.einzelpreis, p.preiseinheit,"
            + " p.mengeneinheit, p.abmessung, p.werkstoff, gd.dokument_nummer, gd.dokument_datum,"
            + " d.id AS dokument_id,"
            + " ROW_NUMBER() OVER (PARTITION BY " + SCHLUESSEL
            + " ORDER BY gd.dokument_datum DESC NULLS LAST, d.id DESC, p.position_nr DESC) AS rang"
            + " FROM lieferant_dokument_position p"
            + " JOIN lieferant_geschaeftsdokument gd ON gd.id = p.geschaeftsdokument_id"
            + " JOIN lieferant_dokument d ON d.id = gd.id"
            + " WHERE d.lieferant_id = :lieferantId AND d.typ IN (:typen) AND p.positions_art = 'WARE'"
            + " AND TRIM(p.externe_artikelnummer) <> '' AND p.einzelpreis > 0"
            + " AND " + UeberholteBelege.GILT_NOCH_SQL
            + " AND NOT EXISTS (SELECT 1 FROM lieferanten_artikel_preise lap WHERE lap.lieferant_id = :lieferantId"
            + " AND lap.aktuell = TRUE AND UPPER(TRIM(lap.externe_artikelnummer)) = " + SCHLUESSEL + ")"
            + " AND NOT EXISTS (SELECT 1 FROM lieferant_artikelnummer_ignoriert i"
            + " WHERE i.lieferant_id = :lieferantId AND i.externe_artikelnummer = " + SCHLUESSEL + ")";

    private static final String SEITE = KANDIDATEN + "),"
            + " belege AS (SELECT schluessel, COUNT(DISTINCT dokument_id) AS anzahl FROM kandidaten GROUP BY schluessel)"
            + " SELECT k.nummer, k.bezeichnung, k.einzelpreis, k.preiseinheit, k.mengeneinheit, k.abmessung,"
            + " k.werkstoff, k.dokument_nummer, k.dokument_datum, k.dokument_id, b.anzahl"
            + " FROM kandidaten k JOIN belege b ON b.schluessel = k.schluessel WHERE k.rang = 1"
            + " ORDER BY k.dokument_datum DESC NULLS LAST, k.schluessel ASC";

    private static final String ANZAHL = KANDIDATEN + ") SELECT COUNT(*) FROM kandidaten WHERE rang = 1";

    private static final String IST_OFFEN = KANDIDATEN + " AND " + SCHLUESSEL + " = :schluessel)"
            + " SELECT COUNT(*) FROM kandidaten";

    private static final String IGNORIEREN = "INSERT INTO lieferant_artikelnummer_ignoriert"
            + " (lieferant_id, externe_artikelnummer, ignoriert_am) SELECT :lieferantId, :schluessel, :jetzt"
            + " WHERE NOT EXISTS (SELECT 1 FROM lieferant_artikelnummer_ignoriert i"
            + " WHERE i.lieferant_id = :lieferantId AND i.externe_artikelnummer = :schluessel)";

    /** Fängt auf PostgreSQL zwei gleichzeitige Klicks ab; H2 (Tests) genügt das {@code NOT EXISTS}. */
    private static final String NUR_POSTGRESQL = " ON CONFLICT (lieferant_id, externe_artikelnummer) DO NOTHING";

    private final EntityManager entityManager;

    @Override
    public List<OffeneArtikelnummerZeile> offeneSeite(Long lieferantId, Set<LieferantDokumentTyp> typen, int ab,
            int anzahl) {
        List<String> namen = typNamen(typen);
        if (namen.isEmpty()) {
            return List.of();
        }
        List<?> zeilen = abfrage(SEITE, lieferantId, namen).setFirstResult(ab).setMaxResults(anzahl).getResultList();
        return zeilen.stream().map(z -> zeile((Object[]) z)).toList();
    }

    @Override
    public long anzahlOffene(Long lieferantId, Set<LieferantDokumentTyp> typen) {
        List<String> namen = typNamen(typen);
        return namen.isEmpty() ? 0 : ((Number) abfrage(ANZAHL, lieferantId, namen).getSingleResult()).longValue();
    }

    @Override
    public boolean istOffen(Long lieferantId, Set<LieferantDokumentTyp> typen, String schluessel) {
        List<String> namen = typNamen(typen);
        if (namen.isEmpty()) {
            return false;
        }
        Number anzahl = (Number) abfrage(IST_OFFEN, lieferantId, namen).setParameter("schluessel", schluessel)
                .getSingleResult();
        return anzahl.longValue() > 0;
    }

    @Override
    public void ignoriere(Long lieferantId, String schluessel, LocalDateTime jetzt) {
        String sql = istPostgreSql() ? IGNORIEREN + NUR_POSTGRESQL : IGNORIEREN;
        entityManager.createNativeQuery(sql)
                .setParameter("lieferantId", lieferantId)
                .setParameter("schluessel", schluessel)
                .setParameter("jetzt", jetzt)
                .executeUpdate();
    }

    private Query abfrage(String sql, Long lieferantId, List<String> typNamen) {
        return entityManager.createNativeQuery(sql)
                .setParameter("lieferantId", lieferantId)
                .setParameter("typen", typNamen);
    }

    /** Nur Preis-Belegarten ({@link PreisQuellen#PREIS_TYPEN}), als Spaltenwerte; leer = nichts abfragen. */
    private static List<String> typNamen(Set<LieferantDokumentTyp> typen) {
        return PreisQuellen.sichtbar(typen).stream().map(Enum::name).toList();
    }

    private static OffeneArtikelnummerZeile zeile(Object[] z) {
        return new OffeneArtikelnummerZeile((String) z[0], (String) z[1], betrag(z[2]), (String) z[3],
                (String) z[4], (String) z[5], (String) z[6], (String) z[7], datum(z[8]),
                ((Number) z[9]).longValue(), ((Number) z[10]).longValue());
    }

    private static BigDecimal betrag(Object wert) {
        if (wert == null || wert instanceof BigDecimal) {
            return (BigDecimal) wert;
        }
        return new BigDecimal(wert.toString());
    }

    private static LocalDate datum(Object wert) {
        if (wert instanceof Date sqlDatum) {
            return sqlDatum.toLocalDate();
        }
        return (LocalDate) wert;
    }

    private boolean istPostgreSql() {
        return entityManager.getEntityManagerFactory().unwrap(SessionFactoryImplementor.class)
                .getJdbcServices().getDialect() instanceof PostgreSQLDialect;
    }
}
