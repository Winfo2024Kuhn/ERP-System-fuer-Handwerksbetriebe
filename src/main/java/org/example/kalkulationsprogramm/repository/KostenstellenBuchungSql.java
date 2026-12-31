package org.example.kalkulationsprogramm.repository;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung.Filter;
import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung.Quelle;
import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung.Sicht;
import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung.Sortierung;
import org.example.kalkulationsprogramm.util.LikeMuster;

/**
 * Baut das native SQL für die Buchungen einer Kostenstelle (PostgreSQL-Form, läuft auch auf H2).
 * Zusammengesetzt wird nur aus festen Textbausteinen; alle Werte sind Named-Params.
 *
 * <p>Die drei Quellen stehen als {@code UNION ALL} in der CTE {@code buchung}, mit denselben
 * Ausschlüssen wie überall im Programm: verworfene Belege zählen nicht, und ein Beleg, der schon
 * als Lieferanten-Dokument geführt wird (außer als Lieferschein), zählt dort und nicht noch einmal
 * hier. Dasselbe gilt für einen ungeprüften Bon, dessen Rechnung per E-Mail kam und schon zugeordnet ist
 * ({@code BelegRepository.ZAEHLT_SCHON_AM_DOPPEL}). Ungeprüfte Rechnungen zählen noch nicht
 * ({@code BelegRepository.UNGEPRUEFTE_RECHNUNG}), Bareinnahmen sind keine Kosten. Ein Beleg mit Aufteilung zählt nur
 * über seine Anteile.</p>
 */
final class KostenstellenBuchungSql {

    /** Feste Spaltenfolge aller drei Quellen. */
    private static final String DOKUMENT_ANTEILE = """
            SELECT 'LIEFERANT_DOKUMENT' AS quelle, a.id AS id, a.kostenstelle_id AS kostenstelle_id,
                   g.dokument_datum AS datum, l.id AS lieferant_id, l.lieferantenname AS lieferant_name,
                   COALESCE(NULLIF(g.dokument_nummer, ''), g.bestellnummer) AS nummer,
                   a.beschreibung AS beschreibung, CASE WHEN d.typ = 'GUTSCHRIFT' THEN -ABS(a.berechneter_betrag)
                        ELSE a.berechneter_betrag END AS betrag, a.prozent AS prozent,
                   a.streckung_jahre AS streckung_jahre, a.streckung_start_jahr AS streckung_start_jahr,
                   d.typ AS dokument_typ, d.id AS dokument_id, CAST(NULL AS BIGINT) AS beleg_id,
                   CASE WHEN d.attachment_id IS NOT NULL THEN att.original_filename ELSE d.original_dateiname END
                       AS datei_name,
                   att.mime_type AS mime_type,
                   COALESCE(att.stored_filename, d.gespeicherter_dateiname) AS gespeichert
            FROM lieferant_dokument_projekt_anteil a
            JOIN lieferant_dokument d ON d.id = a.dokument_id
            LEFT JOIN lieferanten l ON l.id = d.lieferant_id
            LEFT JOIN lieferant_geschaeftsdokument g ON g.id = d.id
            LEFT JOIN email_attachment att ON att.id = d.attachment_id
            WHERE d.typ IN (:typen) AND a.kostenstelle_id\s""";

    /** Betrag, der auf die Firma gebucht wird – wie {@code Beleg.getBuchungsbetragNetto()}. */
    private static final String BELEG_NETTO = """
            CASE WHEN b.aufteilungs_modus = 'TEILWEISE'
                      AND (b.betrag_firma_netto IS NOT NULL OR b.betrag_firma_brutto IS NOT NULL)
                 THEN COALESCE(b.betrag_firma_netto, b.betrag_firma_brutto)
                 ELSE COALESCE(b.betrag_netto, b.betrag_brutto) END""";

    private static final String BELEG_ZAEHLT = """
            b.status <> 'VERWORFEN' AND b.beleg_kategorie <> 'KASSE_EINNAHME'
              AND NOT (b.status = 'NEU' AND (COALESCE(b.dokument_typ, 'SONSTIG') IN ('RECHNUNG', 'GUTSCHRIFT')
                  OR COALESCE(b.dokument_typ, 'SONSTIG') = 'SONSTIG' AND b.lieferant_id IS NOT NULL))
              AND NOT EXISTS (SELECT 1 FROM lieferant_dokument bd
                              WHERE bd.beleg_id = b.id AND bd.typ <> 'LIEFERSCHEIN')
              AND NOT (b.status = 'NEU' AND EXISTS (
                  SELECT 1 FROM lieferant_dokument zd JOIN lieferant_geschaeftsdokument zg ON zg.id = zd.id
                  WHERE zd.lieferant_id = b.lieferant_id AND TRIM(b.beleg_nummer) <> ''
                    AND LOWER(zg.dokument_nummer) = LOWER(SUBSTRING(TRIM(b.beleg_nummer), 1, 50))
                    AND zd.typ <> 'LIEFERSCHEIN'
                    AND (zd.typ = b.dokument_typ OR zd.typ IN ('RECHNUNG', 'SONSTIG', 'BELEG')
                         AND (b.dokument_typ IS NULL OR b.dokument_typ IN ('RECHNUNG', 'SONSTIG', 'BELEG')))
                    AND (ABS(zg.betrag_brutto) = ABS(b.betrag_brutto)
                         OR b.aufteilungs_modus = 'TEILWEISE' AND ABS(zg.betrag_brutto) = ABS(b.betrag_firma_brutto)
                         OR (zg.betrag_brutto IS NULL OR COALESCE(CASE WHEN b.aufteilungs_modus = 'TEILWEISE'
                                 THEN b.betrag_firma_brutto END, b.betrag_brutto) IS NULL)
                            AND zg.dokument_datum = b.beleg_datum)
                    AND EXISTS (SELECT 1 FROM lieferant_dokument_projekt_anteil za WHERE za.dokument_id = zd.id)))""";

    private static final String BELEG_ANTEILE = """
            SELECT 'BELEG_SPLIT' AS quelle, a.id AS id, a.kostenstelle_id AS kostenstelle_id,
                   b.beleg_datum AS datum, l.id AS lieferant_id, l.lieferantenname AS lieferant_name,
                   b.beleg_nummer AS nummer, a.beschreibung AS beschreibung, a.berechneter_betrag AS betrag,
                   a.prozent AS prozent, a.streckung_jahre AS streckung_jahre,
                   a.streckung_start_jahr AS streckung_start_jahr,
                   CAST(NULL AS VARCHAR(255)) AS dokument_typ, CAST(NULL AS BIGINT) AS dokument_id, b.id AS beleg_id,
                   b.original_dateiname AS datei_name, b.mime_type AS mime_type,
                   b.gespeicherter_dateiname AS gespeichert
            FROM beleg_kostenstellen_anteil a
            JOIN beleg b ON b.id = a.beleg_id
            LEFT JOIN lieferanten l ON l.id = b.lieferant_id
            WHERE\s""" + BELEG_ZAEHLT + " AND a.kostenstelle_id ";

    private static final String BELEGE_DIREKT = """
            SELECT 'BELEG_DIREKT' AS quelle, b.id AS id, b.kostenstelle_id AS kostenstelle_id,
                   b.beleg_datum AS datum, l.id AS lieferant_id, l.lieferantenname AS lieferant_name,
                   b.beleg_nummer AS nummer, b.beschreibung AS beschreibung,
                   %s AS betrag,
                   100 AS prozent, 1 AS streckung_jahre, CAST(NULL AS INTEGER) AS streckung_start_jahr,
                   CAST(NULL AS VARCHAR(255)) AS dokument_typ, CAST(NULL AS BIGINT) AS dokument_id, b.id AS beleg_id,
                   b.original_dateiname AS datei_name, b.mime_type AS mime_type,
                   b.gespeicherter_dateiname AS gespeichert
            FROM beleg b
            LEFT JOIN lieferanten l ON l.id = b.lieferant_id
            WHERE\s""".formatted(BELEG_NETTO) + BELEG_ZAEHLT + """
             AND NOT EXISTS (SELECT 1 FROM beleg_kostenstellen_anteil ba WHERE ba.beleg_id = b.id)
             AND b.kostenstelle_id\s""";

    /** Streckung normalisiert: {@code sj} mindestens 1, {@code start_jahr} sonst Jahr des Datums. */
    private static final String CTE_KOPF = """
            WITH buchung AS (
              SELECT q.*,
                     GREATEST(COALESCE(q.streckung_jahre, 1), 1) AS sj,
                     COALESCE(q.streckung_start_jahr, CAST(EXTRACT(YEAR FROM q.datum) AS INTEGER)) AS start_jahr,
                     CASE WHEN COALESCE(q.streckung_jahre, 1) <= 1 THEN q.betrag
                          ELSE ROUND(q.betrag / q.streckung_jahre, 2) END AS jahresanteil
              FROM (
            """;

    private static final String MIT_DATUM_UND_BETRAG = "b.datum IS NOT NULL AND b.betrag IS NOT NULL";
    private static final String MONAT = "CAST(EXTRACT(MONTH FROM b.datum) AS INTEGER)";

    private KostenstellenBuchungSql() {
    }

    /** SQL-Text mit seinen Parametern. {@code null} als Abfrage heißt: Der Aufrufer sieht keine Quelle. */
    record Abfrage(String sql, Map<String, Object> parameter) {
    }

    static Abfrage seite(Sicht sicht, Filter filter, Sortierung sortierung) {
        return abfrage(sicht, filter.kostenstelleId(), filter.quelle(), """
                SELECT b.quelle, b.id, b.datum, b.lieferant_id, b.lieferant_name, b.nummer, b.beschreibung,
                       COALESCE(b.betrag, 0), %s, b.prozent, b.sj, b.start_jahr, b.dokument_typ, b.dokument_id,
                       b.beleg_id, b.datei_name, b.mime_type, CASE WHEN b.gespeichert IS NULL THEN 0 ELSE 1 END
                FROM buchung b""".formatted(betragImZeitraum(filter)), filter,
                " ORDER BY " + reihenfolge(sortierung, betragImZeitraum(filter)));
    }

    static Abfrage summe(Sicht sicht, Filter filter) {
        return abfrage(sicht, filter.kostenstelleId(), filter.quelle(),
                "SELECT COUNT(*), COALESCE(SUM(" + betragImZeitraum(filter) + "), 0) FROM buchung b", filter, "");
    }

    static Abfrage monatsSummen(Sicht sicht, long kostenstelleId, int jahr) {
        Abfrage abfrage = abfrage(sicht, kostenstelleId, null, "SELECT " + MONAT + ", "
                + summeWenn(imFenster(":jahr")) + ", " + summeWenn(imFenster(":vorjahr")) + " FROM buchung b WHERE "
                + MIT_DATUM_UND_BETRAG + " AND (" + imFenster(":jahr") + " OR " + imFenster(":vorjahr") + ")"
                + " GROUP BY " + MONAT + " ORDER BY " + MONAT, null, "");
        return mitJahren(abfrage, jahr);
    }

    static Abfrage groessteLieferanten(Sicht sicht, Filter filter) {
        return abfrage(sicht, filter.kostenstelleId(), filter.quelle(),
                "SELECT b.lieferant_id, b.lieferant_name, SUM(b.jahresanteil), COUNT(*) FROM buchung b", filter,
                " GROUP BY b.lieferant_id, b.lieferant_name"
                        + " ORDER BY SUM(b.jahresanteil) DESC, b.lieferant_name ASC NULLS LAST, b.lieferant_id ASC");
    }

    static Abfrage ohneDatum(Sicht sicht, long kostenstelleId) {
        return abfrage(sicht, kostenstelleId, null, "SELECT COUNT(*) FROM buchung b WHERE b.datum IS NULL", null, "");
    }

    static Abfrage jahresSummenJeKostenstelle(Sicht sicht, int jahr, Integer monat) {
        StringBuilder sql = new StringBuilder("SELECT b.kostenstelle_id, ").append(summeWenn(imFenster(":jahr")))
                .append(", ").append(summeWenn(imFenster(":vorjahr")))
                .append(", COUNT(CASE WHEN ").append(imFenster(":jahr")).append(" THEN 1 END) FROM buchung b WHERE ")
                .append(MIT_DATUM_UND_BETRAG);
        if (monat != null) {
            sql.append(" AND ").append(MONAT).append(" = :monat");
        }
        sql.append(" GROUP BY b.kostenstelle_id");
        Abfrage abfrage = abfrage(sicht, null, null, sql.toString(), null, "");
        if (abfrage != null && monat != null) {
            abfrage.parameter().put("monat", monat);
        }
        return mitJahren(abfrage, jahr);
    }

    private static Abfrage mitJahren(Abfrage abfrage, int jahr) {
        if (abfrage != null) {
            abfrage.parameter().put("jahr", jahr);
            abfrage.parameter().put("vorjahr", jahr - 1);
        }
        return abfrage;
    }

    private static String imFenster(String jahr) {
        return jahr + " >= b.start_jahr AND " + jahr + " < b.start_jahr + b.sj";
    }

    private static String summeWenn(String bedingung) {
        return "COALESCE(SUM(CASE WHEN " + bedingung + " THEN b.jahresanteil END), 0)";
    }

    private static String betragImZeitraum(Filter filter) {
        return filter.jahr() != null ? "b.jahresanteil" : "COALESCE(b.betrag, 0)";
    }

    /** Immer mit zweitem Schlüssel, damit Einträge zwischen den Seiten nicht springen. */
    private static String reihenfolge(Sortierung sortierung, String betrag) {
        return switch (sortierung) {
            case DATUM_AB -> "b.datum DESC NULLS LAST, b.quelle ASC, b.id DESC";
            case DATUM_AUF -> "b.datum ASC NULLS FIRST, b.quelle ASC, b.id ASC";
            case BETRAG_AB -> betrag + " DESC, b.datum DESC NULLS LAST, b.quelle ASC, b.id DESC";
            case BETRAG_AUF -> betrag + " ASC, b.datum DESC NULLS LAST, b.quelle ASC, b.id DESC";
        };
    }

    /**
     * @param kostenstelleId {@code null} = alle Kostenstellen
     * @param auswahl        fertiges {@code SELECT … FROM buchung b}, mit eigenem {@code WHERE} nur, wenn
     *                       {@code filter} {@code null} ist
     * @param filter         hängt die Filterbedingungen als {@code WHERE} an
     */
    private static Abfrage abfrage(Sicht sicht, Long kostenstelleId, Quelle quelle, String auswahl, Filter filter,
            String schluss) {
        Map<String, Object> parameter = new LinkedHashMap<>();
        String kostenstelle = kostenstelleId != null ? "= :kostenstelleId" : "IS NOT NULL";
        List<String> quellen = new ArrayList<>();
        if (quelle != Quelle.BELEG && !sicht.typen().isEmpty()) {
            quellen.add(DOKUMENT_ANTEILE + kostenstelle);
            parameter.put("typen", sicht.typen().stream().map(LieferantDokumentTyp::name).toList());
        }
        if (quelle != Quelle.LIEFERANTENRECHNUNG && sicht.mitBelegen()) {
            quellen.add(BELEG_ANTEILE + kostenstelle);
            quellen.add(BELEGE_DIREKT + kostenstelle);
        }
        if (quellen.isEmpty()) {
            return null;
        }
        if (kostenstelleId != null) {
            parameter.put("kostenstelleId", kostenstelleId);
        }
        StringBuilder sql = new StringBuilder(CTE_KOPF).append(String.join("\nUNION ALL\n", quellen))
                .append("\n) q)\n").append(auswahl);
        if (filter != null) {
            sql.append(bedingungen(filter, parameter));
        }
        return new Abfrage(sql.append(schluss).toString(), parameter);
    }

    private static String bedingungen(Filter filter, Map<String, Object> parameter) {
        List<String> teile = new ArrayList<>();
        if (filter.jahr() != null) {
            teile.add(MIT_DATUM_UND_BETRAG + " AND " + imFenster(":jahr"));
            parameter.put("jahr", filter.jahr());
            if (filter.monat() != null) {
                teile.add(MONAT + " = :monat");
                parameter.put("monat", filter.monat());
            }
        }
        if (filter.suche() != null) {
            teile.add("(LOWER(b.lieferant_name) LIKE :suche ESCAPE '\\' OR LOWER(b.nummer) LIKE :suche ESCAPE '\\'"
                    + " OR LOWER(b.beschreibung) LIKE :suche ESCAPE '\\')");
            parameter.put("suche", LikeMuster.enthaelt(filter.suche()));
        }
        if (filter.lieferantId() != null) {
            teile.add("b.lieferant_id = :lieferantId");
            parameter.put("lieferantId", filter.lieferantId());
        }
        return teile.isEmpty() ? "" : " WHERE " + String.join(" AND ", teile);
    }
}
