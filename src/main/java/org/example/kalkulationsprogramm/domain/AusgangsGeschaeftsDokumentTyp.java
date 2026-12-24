package org.example.kalkulationsprogramm.domain;

/**
 * Typen für ausgehende Geschäftsdokumente.
 *
 * <p>Die Mahn-Typen ({@link #ZAHLUNGSERINNERUNG}, {@link #ERSTE_MAHNUNG},
 * {@link #ZWEITE_MAHNUNG}) sind <strong>virtuell</strong>: Mahnungen werden
 * weiterhin als {@code ProjektGeschaeftsdokument} persistiert. Die Werte
 * existieren nur, damit die Mahn-Hierarchie (Rechnung → Zahlungserinnerung →
 * 1. Mahnung → 2. Mahnung) im Ausgangs-Dokumente-Tab des Projekt-Editors
 * sichtbar gemacht werden kann.</p>
 */
public enum AusgangsGeschaeftsDokumentTyp {
    ANGEBOT,
    /**
     * Nachtragsangebot: ein zusätzliches Basisdokument (eigener Wurzel-Vorgang)
     * neben dem ursprünglichen {@link #ANGEBOT}. Verhält sich wie ein Angebot —
     * eigener Nummernkreis (Präfix "NA"), eigene Folgedokumente (AB, Rechnungen)
     * und digitale Freigabe. Setzt voraus, dass für Projekt/Anfrage bereits ein
     * Angebot existiert (siehe {@code AusgangsGeschaeftsDokumentService.erstellen}).
     */
    NACHTRAGSANGEBOT,
    AUFTRAGSBESTAETIGUNG,
    RECHNUNG,
    TEILRECHNUNG,
    ABSCHLAGSRECHNUNG,
    SCHLUSSRECHNUNG,
    GUTSCHRIFT,
    STORNO,
    ZAHLUNGSERINNERUNG,
    ERSTE_MAHNUNG,
    ZWEITE_MAHNUNG;

    /** Mahn-Typen sind virtuell und bekommen keine Nummer aus dem Nummernkreis. */
    public boolean hatNummernkreis() {
        return this != ZAHLUNGSERINNERUNG && this != ERSTE_MAHNUNG && this != ZWEITE_MAHNUNG;
    }

    /**
     * Gibt es diese Dokumentart als E-Rechnung (ZUGFeRD)? Nur Rechnungen, Gutschrift und Storno: Die Buchhaltung
     * des Kunden liest den Datensatz als Rechnung (380) oder Gutschrift (381), ein Angebot darf dort nie landen.
     */
    public boolean erlaubtERechnung() {
        return switch (this) {
            case RECHNUNG, TEILRECHNUNG, ABSCHLAGSRECHNUNG, SCHLUSSRECHNUNG, GUTSCHRIFT, STORNO -> true;
            case ANGEBOT, NACHTRAGSANGEBOT, AUFTRAGSBESTAETIGUNG,
                    ZAHLUNGSERINNERUNG, ERSTE_MAHNUNG, ZWEITE_MAHNUNG -> false;
        };
    }

    /**
     * Ausgeliefertes Kürzel vor „JJJJ/MM/NNNNN“: AG = Angebot, NA = Nachtragsangebot, AB = Auftragsbestätigung,
     * RE = Rechnung, TR = Teilrechnung, AR = Abschlagsrechnung, SR = Schlussrechnung, GU = Gutschrift,
     * ST = Storno. Die einzige Stelle dafür: Die ausgelieferte Regel ({@code NummernRegelWerte}) und der
     * Vergleich alter Nummern ({@code util.Rechnungsnummern}) lesen hier. Welches Kürzel ein neues Dokument
     * wirklich bekommt, legt der Betrieb in den Einstellungen fest (Issue #519), nie diese Methode.
     *
     * @throws IllegalStateException für die virtuellen Mahn-Typen
     */
    public String praefix() {
        return switch (this) {
            case ANGEBOT -> "AG";
            case NACHTRAGSANGEBOT -> "NA";
            case AUFTRAGSBESTAETIGUNG -> "AB";
            case RECHNUNG -> "RE";
            case TEILRECHNUNG -> "TR";
            case ABSCHLAGSRECHNUNG -> "AR";
            case SCHLUSSRECHNUNG -> "SR";
            case GUTSCHRIFT -> "GU";
            case STORNO -> "ST";
            case ZAHLUNGSERINNERUNG, ERSTE_MAHNUNG, ZWEITE_MAHNUNG -> throw new IllegalStateException(
                    "Mahn-Typen werden nicht im AusgangsGeschaeftsDokument-Nummernkreis vergeben: " + this);
        };
    }
}
