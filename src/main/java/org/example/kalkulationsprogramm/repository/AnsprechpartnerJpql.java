package org.example.kalkulationsprogramm.repository;

/**
 * JPQL-Baustein für Freitextsuchen über den Kunden {@code k}: Einer seiner Ansprechpartner passt. Gesucht wird
 * „enthält“ ohne Groß-/Kleinschreibung in Name, Telefon, Handy und E-Mail; als {@code EXISTS}, damit keine
 * doppelten Zeilen entstehen. Der Suchtext ist immer ein benannter Parameter.
 */
final class AnsprechpartnerJpql {

    private static final String ANFANG = " EXISTS (SELECT 1 FROM KundeAnsprechpartner ap WHERE ap.kunde = k AND ("
            + "LOWER(CONCAT(COALESCE(ap.vorname, ''), ' ', ap.nachname, ' ', COALESCE(ap.telefon, ''), ' ', "
            + "COALESCE(ap.mobiltelefon, ''), ' ', COALESCE(ap.email, ''))) LIKE LOWER(CONCAT('%', ";
    private static final String ENDE = ", '%')))) ";

    /** Mit dem Parameter {@code :query}. */
    static final String TRIFFT_QUERY = ANFANG + ":query" + ENDE;
    /** Mit dem Parameter {@code :kundenname}. */
    static final String TRIFFT_KUNDENNAME = ANFANG + ":kundenname" + ENDE;

    private AnsprechpartnerJpql() {
    }
}
