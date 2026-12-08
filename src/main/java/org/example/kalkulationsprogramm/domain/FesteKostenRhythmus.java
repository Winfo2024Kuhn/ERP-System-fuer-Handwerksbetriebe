package org.example.kalkulationsprogramm.domain;

/**
 * Wie oft feste Kosten anfallen. Die Erfolgsanalyse verteilt sie immer gleichmäßig auf die
 * Monate ({@link #monate()} Monate je Zahlung), unabhängig davon, wann die Bank abbucht.
 */
public enum FesteKostenRhythmus {
    MONATLICH(1),
    VIERTELJAEHRLICH(3),
    JAEHRLICH(12);

    private final int monate;

    FesteKostenRhythmus(int monate) {
        this.monate = monate;
    }

    /** Über so viele Monate verteilt sich ein Betrag. */
    public int monate() {
        return monate;
    }

    /** Liest einen Namen wie {@code JAEHRLICH}; {@code null} bei leerem oder unbekanntem Wert. */
    public static FesteKostenRhythmus lies(String name) {
        if (name == null) {
            return null;
        }
        for (FesteKostenRhythmus r : values()) {
            if (r.name().equals(name.strip())) {
                return r;
            }
        }
        return null;
    }
}
