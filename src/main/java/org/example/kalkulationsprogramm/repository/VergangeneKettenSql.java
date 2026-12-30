package org.example.kalkulationsprogramm.repository;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.repository.VergangeneKettenRepositoryErweiterung.Filter;
import org.example.kalkulationsprogramm.repository.VergangeneKettenRepositoryErweiterung.Suchwort;

/**
 * SQL für den Reiter „Vergangene“ der Bestellübersicht (PostgreSQL und H2). Alle Werte gehen als benannte Parameter
 * hinein, in den Text kommen nur feste Bausteine und laufende Nummern.
 *
 * <p><b>Kette:</b> alle Dokumente, die über Verknüpfungen zusammenhängen. {@code welle} läuft von jedem Dokument los,
 * das keinen Nachbarn mit kleinerer ID hat, und nur zu größeren IDs als der eigenen; die kleinste ID, die ein Dokument
 * erreicht, ist die {@code wurzel} seiner Kette. So startet eine gewöhnliche Kette nur ein- oder zweimal statt einmal
 * je Dokument. Dokumente ohne Verknüpfung sind ihre eigene Wurzel und laufen nicht durch die Rekursion.</p>
 *
 * <p><b>Ende der Rekursion:</b> Verknüpfungen laufen in beide Richtungen, jede Kette ist also ein Kreis. PostgreSQL
 * verwirft mit {@code UNION} jede schon gefundene Zeile und hört auf, wenn nichts Neues kommt. H2 vergleicht nur
 * innerhalb eines Schritts und liefe endlos; dort zählt {@value #SCHRITTWEITE} = 1 die Schritte
 * bis zur Grenze 40. Auf PostgreSQL ist {@value #SCHRITTWEITE} = 0 und die Grenze ohne Wirkung.</p>
 *
 * <p><b>Abfrageplan:</b> Den Lieferanten bestimmt {@code FIRST_VALUE} schon beim Gruppieren. Ein Join danach wäre
 * falsch geschätzt: PostgreSQL erwartet nach dem {@code HAVING} eine einzige Zeile und liefe je Kette die ganze
 * Tabelle durch (gemessen mit 16 000 Dokumenten: 4 Sekunden statt 0,1; geprüft
 * in {@code DatenbankKompatibilitaetVergangeneKettenTest}).</p>
 *
 * <p><b>Einordnung:</b> die Regel für „vergangen“ steht auch in {@code KettenBereich} (Java); beide zusammen ändern.
 * {@code VergangeneKettenTestfaelle} vergleicht sie.</p>
 */
final class VergangeneKettenSql {

    static final String SCHRITTWEITE = "schrittweite";

    record Abfrage(String sql, Map<String, Object> parameter) {
    }

    private static final String KANTEN = """
            WITH RECURSIVE kante(von, nach) AS (
              SELECT v.dokument_id, v.verknuepft_id FROM lieferant_dokument_verknuepfung v
              WHERE v.dokument_id <> v.verknuepft_id
              UNION
              SELECT v.verknuepft_id, v.dokument_id FROM lieferant_dokument_verknuepfung v
              WHERE v.dokument_id <> v.verknuepft_id
            ),
            """;

    /** Jedes Dokument mit der Wurzel seiner Kette, auch nicht sichtbare. */
    private static final String GLIEDER = KANTEN + """
            welle(wurzel, id, schritt) AS (
              SELECT DISTINCT k.von, k.von, 0 FROM kante k
              WHERE NOT EXISTS (SELECT 1 FROM kante x WHERE x.von = k.von AND x.nach < x.von)
              UNION
              SELECT DISTINCT w.wurzel, k.nach, w.schritt + CAST(:schrittweite AS INTEGER)
              FROM welle w JOIN kante k ON k.von = w.id
              WHERE k.nach > w.wurzel AND w.schritt < 40
            ),
            glied(wurzel, id) AS (
              SELECT MIN(w.wurzel), w.id FROM welle w GROUP BY w.id
              UNION ALL
              SELECT d.id, d.id FROM lieferant_dokument d
              WHERE NOT EXISTS (SELECT 1 FROM kante k WHERE k.von = d.id)
            )
            """;

    /** Die sichtbaren Dokumente; {@code erledigt} = zugeordnet oder fürs Lager. */
    private static final String BELEGE = """
              FROM (SELECT g.wurzel, d.id, d.typ,
                FIRST_VALUE(d.lieferant_id) OVER (PARTITION BY g.wurzel ORDER BY d.id) AS lieferant_id,
                COALESCE(gd.dokument_datum, CAST(d.upload_datum AS DATE)) AS datum,
                CASE WHEN d.typ = 'RECHNUNG' THEN 1 ELSE 0 END AS rechnung,
                CASE WHEN d.typ IN ('RECHNUNG', 'GUTSCHRIFT') THEN 1 ELSE 0 END AS zuordenbar,
                CASE WHEN d.typ IN ('AUFTRAGSBESTAETIGUNG', 'LIEFERSCHEIN') THEN 1 ELSE 0 END AS bestellung,
                CASE WHEN d.ausgeblendet THEN 1 ELSE 0 END AS abgelegt,
                CASE WHEN COALESCE(gd.bezahlt, FALSE) THEN 1 ELSE 0 END AS bezahlt,
                CASE WHEN COALESCE(gd.lagerbestellung, FALSE) OR EXISTS (
                  SELECT 1 FROM lieferant_dokument_projekt_anteil pa WHERE pa.dokument_id = d.id)
                  THEN 1 ELSE 0 END AS erledigt
            """;

    /** Für die Suche: „1.234,50“ mit Punkt, „1234,50“ ohne (das Zahlenformat hängt nicht an der Ländereinstellung). */
    private static final String SUCHSPALTEN = """
                , LOWER(gd.dokument_nummer) AS nummer,
                LOWER(CASE WHEN d.attachment_id IS NULL THEN d.original_dateiname ELSE a.original_filename END) AS datei,
                TRANSLATE(TO_CHAR(gd.betrag_brutto, 'FM999,999,999,990.00'), ',.', '.,') AS betrag
            """;

    private static final String BELEGE_AUS = """
              FROM glied g JOIN lieferant_dokument d ON d.id = g.id
              LEFT JOIN lieferant_geschaeftsdokument gd ON gd.id = d.id
            """;

    private static final String ANHAENGE = """
              LEFT JOIN email_attachment a ON a.id = d.attachment_id
            """;

    /**
     * Vergangen = keine offene Rechnung oder Gutschrift, und dazu: Es gibt eine Rechnung, oder alles ist abgelegt, oder
     * es gibt eine Gutschrift und weder Auftragsbestätigung noch Lieferschein, zu denen eine Rechnung fehlen könnte.
     */
    private static final String VERGANGEN = """
              WHERE d.typ IN (:typen)) b GROUP BY b.wurzel
              HAVING MAX(CASE WHEN b.zuordenbar = 1 AND b.abgelegt = 0 AND b.erledigt = 0 THEN 1 ELSE 0 END) = 0
                AND (MAX(b.rechnung) = 1 OR MIN(b.abgelegt) = 1
                  OR (MAX(b.zuordenbar) = 1 AND MAX(b.bestellung) = 0))) k
            """;

    private static final String MITGLIEDER = KANTEN + """
            welle(start, id, schritt) AS (
              SELECT d.id, d.id, 0 FROM lieferant_dokument d WHERE d.id IN (:ketten)
              UNION
              SELECT DISTINCT w.start, k.nach, w.schritt + CAST(:schrittweite AS INTEGER)
              FROM welle w JOIN kante k ON k.von = w.id
              WHERE w.schritt < 40
            )
            SELECT DISTINCT w.start, w.id FROM welle w JOIN lieferant_dokument d ON d.id = w.id
            WHERE d.typ IN (:typen)
            """;

    static final String VERKNUEPFUNGEN = """
            SELECT v.dokument_id, v.verknuepft_id FROM lieferant_dokument_verknuepfung v
            WHERE v.dokument_id IN (:ids) ORDER BY v.dokument_id, v.verknuepft_id
            """;

    private VergangeneKettenSql() {
    }

    /** Spalten: Ketten-ID, bezahlt, zugeordnet (0/1), Anzahl aller Treffer. */
    static Abfrage seite(Filter filter, int schrittweite) {
        List<Suchwort> woerter = filter.woerter();
        Map<String, Object> parameter = new HashMap<>();
        parameter.put(SCHRITTWEITE, schrittweite);
        parameter.put("typen", namen(filter.sichtbareTypen()));
        StringBuilder sql = new StringBuilder(GLIEDER)
                .append("SELECT k.id, k.bezahlt, k.zugeordnet, COUNT(*) OVER () FROM (")
                .append(ketten(woerter, parameter)).append(BELEGE);
        if (!woerter.isEmpty()) {
            sql.append(SUCHSPALTEN);
        }
        sql.append(BELEGE_AUS);
        if (!woerter.isEmpty()) {
            sql.append(ANHAENGE);
        }
        sql.append(VERGANGEN).append("WHERE ").append(String.join(" AND ", bedingungen(filter, parameter)))
                .append(" ORDER BY k.datum DESC NULLS LAST, k.id DESC");
        return new Abfrage(sql.toString(), parameter);
    }

    static Abfrage mitglieder(Object kettenIds, Set<LieferantDokumentTyp> typen, int schrittweite) {
        return new Abfrage(MITGLIEDER,
                Map.of("ketten", kettenIds, "typen", namen(typen), SCHRITTWEITE, schrittweite));
    }

    /** Je Kette eine Zeile; {@code wortN} = 1, wenn ein Beleg das Suchwort N enthält. */
    private static String ketten(List<Suchwort> woerter, Map<String, Object> parameter) {
        StringBuilder sql = new StringBuilder("""
                SELECT MIN(b.id) AS id, MAX(b.lieferant_id) AS lieferant_id, MAX(b.datum) AS datum,
                  MAX(b.rechnung) * MIN(CASE WHEN b.rechnung = 1 THEN b.bezahlt ELSE 1 END) AS bezahlt,
                  MAX(b.zuordenbar) * MIN(CASE WHEN b.zuordenbar = 1 THEN b.erledigt ELSE 1 END) AS zugeordnet
                """);
        for (int i = 0; i < woerter.size(); i++) {
            Suchwort wort = woerter.get(i);
            parameter.put("wort" + i, wort.muster());
            sql.append(", MAX(CASE WHEN ");
            for (String spalte : List.of("b.nummer", "b.datei", "b.betrag", "REPLACE(b.betrag, '.', '')",
                    "TO_CHAR(b.datum, 'DD.MM.YYYY')")) {
                sql.append(spalte).append(" LIKE :wort").append(i).append(" ESCAPE '\\' OR ");
            }
            // Leere Artenliste: „IN ()“ gibt es nicht
            if (wort.typen().isEmpty()) {
                sql.append("1 = 0");
            } else {
                parameter.put("wortTypen" + i, namen(wort.typen()));
                sql.append("b.typ IN (:wortTypen").append(i).append(")");
            }
            sql.append(" THEN 1 ELSE 0 END) AS wort").append(i).append('\n');
        }
        return sql.toString();
    }

    private static List<String> bedingungen(Filter filter, Map<String, Object> parameter) {
        List<String> bedingungen = new ArrayList<>(List.of("1 = 1"));
        if (filter.von() != null) {
            bedingungen.add("k.datum >= :von");
            parameter.put("von", filter.von());
        }
        if (filter.bis() != null) {
            bedingungen.add("k.datum <= :bis");
            parameter.put("bis", filter.bis());
        }
        if (filter.lieferantId() != null) {
            bedingungen.add("k.lieferant_id = :lieferantId");
            parameter.put("lieferantId", filter.lieferantId());
        }
        if (filter.abschluss() != null) {
            bedingungen.add(switch (filter.abschluss()) {
                case BEZAHLT -> "k.bezahlt = 1";
                case ZUGEORDNET -> "k.zugeordnet = 1";
                case ABGELEGT -> "k.bezahlt = 0 AND k.zugeordnet = 0";
            });
        }
        for (int i = 0; i < filter.woerter().size(); i++) {
            bedingungen.add("(k.wort" + i + " = 1 OR k.lieferant_id IN (SELECT l.id FROM lieferanten l"
                    + " WHERE LOWER(l.lieferantenname) LIKE :wort" + i + " ESCAPE '\\'))");
        }
        return bedingungen;
    }

    private static List<String> namen(Set<LieferantDokumentTyp> typen) {
        return typen.stream().map(Enum::name).toList();
    }
}
