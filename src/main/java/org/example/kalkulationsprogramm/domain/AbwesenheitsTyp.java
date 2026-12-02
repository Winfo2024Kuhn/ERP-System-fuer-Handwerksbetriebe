package org.example.kalkulationsprogramm.domain;

import java.util.Arrays;
import java.util.List;

/**
 * Enum für Abwesenheitstypen.
 * Ersetzt die bisherige Verwendung von Urlaubsantrag.Typ für Zeitbuchungen.
 */
public enum AbwesenheitsTyp {
    URLAUB,
    KRANKHEIT,
    FORTBILDUNG,
    ZEITAUSGLEICH;

    /**
     * Ob die gebuchten Stunden dieses Typs ins Ist gutgeschrieben werden. Zeitausgleich nicht: Er baut Überstunden
     * ab, der Tag geht mit dem Soll als Minus ins Stundenkonto. Einzige Stelle dieser Regel – Stundenkonto
     * ({@code MonatsSaldoService}), Kalender, Handy-App und Mitarbeiter-Bericht fragen hier.
     */
    public boolean zaehltInsIst() {
        return this != ZEITAUSGLEICH;
    }

    /** Alle Typen, die ins Ist zählen – für Abfragen ({@code AbwesenheitRepository.sumIstGutschriftStunden}). */
    public static List<AbwesenheitsTyp> mitIstGutschrift() {
        return Arrays.stream(values()).filter(AbwesenheitsTyp::zaehltInsIst).toList();
    }
}
