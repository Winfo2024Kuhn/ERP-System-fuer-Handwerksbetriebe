package org.example.kalkulationsprogramm.domain;

/**
 * Feste Kostengruppen, in die der Stundensatz-Rechner die laufenden Kosten aus der BWA
 * zusammenfasst. Welches Konto in welche Gruppe gehört, entscheidet
 * {@code service.bwa.KontenrahmenZuordnung} (SKR03/SKR04, feste Kontenbereiche).
 * Lohn, Material, Fremdleistungen, Erlöse, Privat- und Steuerkonten haben bewusst keine
 * Gruppe – sie werden aus der BWA nie gespeichert.
 */
public enum BwaKostengruppe {
    RAUM("Miete, Strom & Werkstatt"),
    VERSICHERUNG_BEITRAG("Versicherungen & Beiträge"),
    FAHRZEUG("Fahrzeuge"),
    WERBUNG("Werbung"),
    REISE("Reisekosten"),
    INSTANDHALTUNG_WERKZEUG("Reparaturen & Werkzeug"),
    BUERO_TELEFON("Büro, Telefon & Software"),
    BERATUNG("Steuerberater & Buchhaltung"),
    ABSCHREIBUNG("Abschreibungen (große Anschaffungen)"),
    ZINSEN_BANK("Zinsen & Bankgebühren"),
    SONSTIGES("Sonstige Kosten");

    private final String anzeigename;

    BwaKostengruppe(String anzeigename) {
        this.anzeigename = anzeigename;
    }

    public String anzeigename() {
        return anzeigename;
    }

    /** Liest einen Namen wie {@code FAHRZEUG}; {@code null} bei leerem oder unbekanntem Wert. */
    public static BwaKostengruppe lies(String name) {
        if (name == null) {
            return null;
        }
        for (BwaKostengruppe gruppe : values()) {
            if (gruppe.name().equals(name.strip())) {
                return gruppe;
            }
        }
        return null;
    }
}
