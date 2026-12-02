package org.example.kalkulationsprogramm.service.zeitbericht;

import org.example.kalkulationsprogramm.domain.AbwesenheitsTyp;

/**
 * Feste Werte der Spalte „Abwesenheit“ im Mitarbeiter-Bericht. Ein Feiertag steht hier mit, weil seine
 * Gutschrift wie eine Abwesenheit ins Ist zählt.
 */
public enum Abwesenheitsart {
    FEIERTAG("Feiertag", null),
    URLAUB("Urlaub", AbwesenheitsTyp.URLAUB),
    KRANK("Krank", AbwesenheitsTyp.KRANKHEIT),
    FORTBILDUNG("Fortbildung", AbwesenheitsTyp.FORTBILDUNG),
    ZEITAUSGLEICH("Zeitausgleich", AbwesenheitsTyp.ZEITAUSGLEICH),
    /** Nur als Rückfall für Einträge ohne Typ (in der Datenbank eigentlich Pflicht). */
    ABWESEND("Abwesend", null);

    private final String bezeichnung;
    private final AbwesenheitsTyp typ;

    Abwesenheitsart(String bezeichnung, AbwesenheitsTyp typ) {
        this.bezeichnung = bezeichnung;
        this.typ = typ;
    }

    public String bezeichnung() {
        return bezeichnung;
    }

    /** Regel aus {@link AbwesenheitsTyp#zaehltInsIst()}; Feiertag schreibt immer gut. */
    public boolean zaehltInsIst() {
        return typ == null || typ.zaehltInsIst();
    }

    public static Abwesenheitsart aus(AbwesenheitsTyp typ) {
        if (typ == null) {
            return ABWESEND;
        }
        for (Abwesenheitsart art : values()) {
            if (art.typ == typ) {
                return art;
            }
        }
        return ABWESEND;
    }
}
