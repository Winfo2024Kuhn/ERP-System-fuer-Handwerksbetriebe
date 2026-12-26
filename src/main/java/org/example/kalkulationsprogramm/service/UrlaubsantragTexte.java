package org.example.kalkulationsprogramm.service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

import org.example.kalkulationsprogramm.domain.Urlaubsantrag;

/** Sätze zu einem Urlaubsantrag, wie der Mitarbeiter sie liest: am Handy, am PC und im Push. */
public final class UrlaubsantragTexte {

    private static final DateTimeFormatter TAG = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private UrlaubsantragTexte() {
    }

    /** „Dein Urlaub“, „Deine Krankmeldung“ … – Subjekt für Meldungen an den Mitarbeiter. */
    public static String antragMitArtikel(Urlaubsantrag.Typ typ) {
        return switch (typ == null ? Urlaubsantrag.Typ.URLAUB : typ) {
            case URLAUB -> "Dein Urlaub";
            case KRANKHEIT -> "Deine Krankmeldung";
            case FORTBILDUNG -> "Deine Fortbildung";
            case ZEITAUSGLEICH -> "Dein Zeitausgleich";
            default -> "Dein Antrag";
        };
    }

    /** „Urlaub“, „eine Fortbildung“ … – Objekt, z. B. „Max Mustermann möchte … zurückziehen“. */
    public static String was(Urlaubsantrag.Typ typ) {
        return switch (typ == null ? Urlaubsantrag.Typ.URLAUB : typ) {
            case URLAUB -> "Urlaub";
            case KRANKHEIT -> "eine Krankmeldung";
            case FORTBILDUNG -> "eine Fortbildung";
            case ZEITAUSGLEICH -> "Zeitausgleich";
            default -> "einen Antrag";
        };
    }

    /** Was der Mitarbeiter getan hat, nach seinem Namen: „beantragt Urlaub“, „hat sich krankgemeldet“ … */
    public static String beantragt(Urlaubsantrag.Typ typ) {
        return typ == Urlaubsantrag.Typ.KRANKHEIT ? "hat sich krankgemeldet" : "beantragt " + was(typ);
    }

    /** Warum ein neuer Antrag nicht geht: An diesen Tagen gibt es schon {@code vorhanden}. */
    static String schonBeantragt(Urlaubsantrag vorhanden) {
        String was = switch (vorhanden.getTyp()) {
            case URLAUB -> "hast du schon Urlaub beantragt";
            case KRANKHEIT -> "hast du dich schon krankgemeldet";
            case FORTBILDUNG -> "hast du schon eine Fortbildung beantragt";
            case ZEITAUSGLEICH -> "hast du schon Zeitausgleich beantragt";
            default -> "hast du schon etwas beantragt";
        };
        return "In diesem Zeitraum " + was + " (" + zeitraum(vorhanden) + ").";
    }

    /** „03.08.2026 bis 14.08.2026“ */
    public static String zeitraum(Urlaubsantrag antrag) {
        return tag(antrag.getVonDatum()) + " bis " + tag(antrag.getBisDatum());
    }

    static String tag(LocalDate tag) {
        return TAG.format(tag);
    }
}
