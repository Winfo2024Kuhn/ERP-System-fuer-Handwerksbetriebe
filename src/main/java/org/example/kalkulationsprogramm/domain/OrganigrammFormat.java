package org.example.kalkulationsprogramm.domain;

/** Blattgrößen des Organigramms, Maße in Millimetern im Querformat. */
public enum OrganigrammFormat {
    A4(297, 210),
    A3(420, 297),
    A2(594, 420),
    A1(841, 594);

    private final int langeSeite;
    private final int kurzeSeite;

    OrganigrammFormat(int langeSeite, int kurzeSeite) {
        this.langeSeite = langeSeite;
        this.kurzeSeite = kurzeSeite;
    }

    public int breite(OrganigrammAusrichtung ausrichtung) {
        return ausrichtung == OrganigrammAusrichtung.QUER ? langeSeite : kurzeSeite;
    }

    public int hoehe(OrganigrammAusrichtung ausrichtung) {
        return ausrichtung == OrganigrammAusrichtung.QUER ? kurzeSeite : langeSeite;
    }

    /** Wie viel größer als A4 Kopf, Fußzeile und Linien gezeichnet werden. */
    public double faktor() {
        return kurzeSeite / (double) A4.kurzeSeite;
    }
}
