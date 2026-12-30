package org.example.kalkulationsprogramm.repository;

/**
 * Bedingung für native Abfragen mit {@code lieferant_dokument d}: Der Beleg {@code d} (Angebot,
 * Auftragsbestätigung) ist nicht durch eine neuere Fassung ersetzt. Dieselbe Regel wie
 * {@code service/fassung/Fassungen}; {@code UeberholteBelegeTestfaelle} prüft beide mit denselben Fällen:
 * <ul>
 *   <li>Jemand hat bestätigt, dass ein verbundener Beleg gleicher Art ihn ersetzt, oder</li>
 *   <li>ein verbundener Beleg gleicher Art und Nummer hat das spätere Datum, bei gleichem Datum die höhere ID. Fehlt
 *       einem von ihnen das Datum, entscheidet für alle die ID. Fassungen, die laut Bestätigung schon durch eine mit
 *       derselben Nummer ersetzt sind, zählen dabei nicht mit.</li>
 * </ul>
 *
 * <p><b>Grenze:</b> Java kennt die ganze Kette, die Abfrage sucht nur bei direkt verbundenen Belegen und über einen
 * dazwischen (z. B. den gemeinsamen Lieferschein). Hängen zwei Fassungen nur über zwei oder mehr andere Belege
 * zusammen, zählt die alte hier noch mit. Das gibt es praktisch nur, wenn jemand die mittlere Fassung löscht: Beim
 * Auslesen und nach jeder Bearbeitung verknüpft der Abgleich benachbarte Fassungen direkt. Die ganze Kette müsste
 * jede Abfrage rekursiv für jeden einzelnen Beleg ablaufen.
 */
final class UeberholteBelege {

    /** Nummer in Kleinbuchstaben ohne Leerraum (dieselben Zeichen wie {@code \s} in Java); dazwischen steht der Alias. */
    private static final String NR = "LOWER(REPLACE(TRANSLATE(";
    private static final String NR_ENDE = ".dokument_nummer, '\t\n\u000B\f\r', '     '), ' ', ''))";

    private static final String VON_A = "FROM lieferant_dokument_verknuepfung a ";
    private static final String VON_A_UND_B = VON_A + "JOIN lieferant_dokument_verknuepfung b ";

    /**
     * IDs der Belege, die direkt oder über einen anderen Beleg an {@code d} hängen, egal in welcher Richtung: Nach einer
     * Korrektur am Datum kann auch der alte Beleg auf den neuen zeigen. Jede Richtung einzeln, weil PostgreSQL die
     * Treffer sonst um ein Vielfaches überschätzt und je Beleg die ganze Tabelle liest.
     */
    private static final String VERBUNDEN = "(SELECT a.verknuepft_id " + VON_A + "WHERE a.dokument_id = d.id "
            + "UNION SELECT a.dokument_id " + VON_A + "WHERE a.verknuepft_id = d.id "
            + "UNION SELECT b.verknuepft_id " + VON_A_UND_B + "ON b.dokument_id = a.verknuepft_id WHERE a.dokument_id = d.id "
            + "UNION SELECT b.dokument_id " + VON_A_UND_B + "ON b.verknuepft_id = a.verknuepft_id WHERE a.dokument_id = d.id "
            + "UNION SELECT b.verknuepft_id " + VON_A_UND_B + "ON b.dokument_id = a.dokument_id WHERE a.verknuepft_id = d.id "
            + "UNION SELECT b.dokument_id " + VON_A_UND_B + "ON b.verknuepft_id = a.dokument_id WHERE a.verknuepft_id = d.id) ";

    private static final String BESTAETIGT_ERSETZT = "EXISTS (SELECT 1 FROM lieferant_dokument_ersetzung e "
            + "JOIN lieferant_dokument n ON n.id = e.neu_dokument_id WHERE e.alt_dokument_id = d.id "
            + "AND e.entscheidung = 'NEUE_VERSION' AND n.typ = d.typ AND n.id IN " + VERBUNDEN + ") ";

    /** {@code nd}, {@code dd}: Geschäftsdaten des anderen Belegs und von {@code d}. */
    private static final String NEUERE_MIT_GLEICHER_NUMMER = "COALESCE((SELECT CASE "
            + "WHEN COUNT(CASE WHEN nd.dokument_datum IS NOT NULL AND dd.dokument_datum IS NOT NULL THEN 1 END) < COUNT(*) "
            + "THEN MAX(CASE WHEN n.id > dd.id THEN 1 ELSE 0 END) "
            + "ELSE MAX(CASE WHEN nd.dokument_datum > dd.dokument_datum "
            + "OR (nd.dokument_datum = dd.dokument_datum AND n.id > dd.id) THEN 1 ELSE 0 END) END "
            + "FROM lieferant_dokument n JOIN lieferant_geschaeftsdokument nd ON nd.id = n.id "
            + "JOIN lieferant_geschaeftsdokument dd ON dd.id = d.id "
            + "WHERE n.id <> d.id AND n.typ = d.typ AND " + NR + "dd" + NR_ENDE + " <> '' "
            + "AND " + NR + "nd" + NR_ENDE + " = " + NR + "dd" + NR_ENDE + " AND n.id IN " + VERBUNDEN
            + "AND NOT EXISTS (SELECT 1 FROM lieferant_dokument_ersetzung e "
            + "JOIN lieferant_dokument n2 ON n2.id = e.neu_dokument_id "
            + "JOIN lieferant_geschaeftsdokument nd2 ON nd2.id = n2.id "
            + "WHERE e.alt_dokument_id = n.id AND e.entscheidung = 'NEUE_VERSION' AND n2.typ = n.typ "
            + "AND " + NR + "nd2" + NR_ENDE + " = " + NR + "nd" + NR_ENDE + ")), 0) = 1";

    static final String GILT_NOCH_SQL = "(d.typ NOT IN ('ANGEBOT', 'AUFTRAGSBESTAETIGUNG') OR NOT ("
            + BESTAETIGT_ERSETZT + "OR " + NEUERE_MIT_GLEICHER_NUMMER + ")) ";

    private UeberholteBelege() {
    }
}
