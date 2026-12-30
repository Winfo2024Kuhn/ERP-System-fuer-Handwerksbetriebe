package org.example.kalkulationsprogramm.domain;

/** Was beim Vergleich von Bestellung und Lieferschein auffällt. {@code null} = alles stimmt. */
public enum WareneingangHinweis {
    /** Bestellt, noch nicht geliefert und nicht auf diesem Lieferschein. */
    FEHLT_AUF_LIEFERSCHEIN,
    /** Mit den anderen Lieferscheinen zusammen mehr als bestellt. */
    MEHR_ALS_BESTELLT,
    NICHT_BESTELLT,
    /** Bestellt und geliefert in verschiedenen Einheiten; die Mengen werden nicht verrechnet. */
    EINHEIT_PRUEFEN,
    /** Menge oder Zuordnung nicht sicher erkannt. */
    UNSICHER,
    /** Teilmenge geliefert, der Rest kommt noch. Kein Fehler. */
    NOCH_OFFEN;

    /** Darauf soll der Mitarbeiter zuerst schauen. */
    public boolean istAbweichung() {
        return this != NOCH_OFFEN;
    }
}
