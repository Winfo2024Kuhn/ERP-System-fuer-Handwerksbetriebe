package org.example.kalkulationsprogramm.domain;

/** Was der Mitarbeiter an einer angekommenen Position beanstandet. */
public enum WareneingangMangel {
    MENGE_FALSCH("falsche Menge"),
    FALSCHE_WARE("falsche Ware"),
    BESCHAEDIGT("beschädigt");

    private final String text;

    WareneingangMangel(String text) {
        this.text = text;
    }

    /** Für die Beschreibung der Reklamation. */
    public String text() {
        return text;
    }
}
