package org.example.kalkulationsprogramm.util;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Rechnungsnummern mit und ohne Typ-Kürzel vergleichen (rein, ohne Spring). Seit dem 20.04.2026 tragen
 * Ausgangsdokumente im ausgelieferten Format ein Kürzel vor der Nummer („RE-2025/03/00012“), ältere
 * Nummern und Nummern aus hochgeladenen E-Rechnungen oft nicht („2025/03/00012“). In diesem Format
 * zählen alle Typen gemeinsam, die Nummer ohne Kürzel ist also dasselbe Dokument (Issue #503).
 *
 * <p>Seit Issue #519 legt jeder Betrieb Muster und Kürzel selbst fest. „RE-2026-7“ und „TR-2026-7“
 * können dann zwei echte Rechnungen sein. Nummern in einem anderen Format gelten darum nur dann als
 * gleich, wenn sie wirklich gleich lauten (Groß-/Kleinschreibung egal).</p>
 */
public final class Rechnungsnummern {

    /** „JJJJ/MM/NNNNN“, das Format vor Issue #519 (ohne Kürzel). */
    private static final Pattern AUSGELIEFERTES_FORMAT = Pattern.compile("\\d{4}/\\d{2}/\\d{5}");

    /** Ausgelieferte Kürzel aller Typen mit Nummernkreis, aus {@link AusgangsGeschaeftsDokumentTyp#praefix()}. */
    private static final List<String> KUERZEL = Arrays.stream(AusgangsGeschaeftsDokumentTyp.values())
            .filter(AusgangsGeschaeftsDokumentTyp::hatNummernkreis)
            .map(AusgangsGeschaeftsDokumentTyp::praefix)
            .toList();

    private Rechnungsnummern() {
    }

    /** Nummer ohne führendes Typ-Kürzel („RE-“, „SR-“ …), getrimmt; leer bei {@code null}. */
    public static String ohneTypKuerzel(String nummer) {
        if (nummer == null) {
            return "";
        }
        String bereinigt = nummer.strip();
        if (bereinigt.length() > 3 && bereinigt.charAt(2) == '-'
                && KUERZEL.contains(bereinigt.substring(0, 2).toUpperCase(Locale.ROOT))) {
            return bereinigt.substring(3);
        }
        return bereinigt;
    }

    /**
     * Nummern, die im ausgelieferten Format dieselbe Zahl tragen, mit jedem ausgelieferten Kürzel und ohne
     * („RE-2025/03/00012“ → „2025/03/00012“, „re-2025/03/00012“, „tr-…“), klein geschrieben. In jedem
     * anderen Format nur die Nummer ohne Kürzel.
     */
    public static List<String> mitGleicherZahl(String nummer) {
        return schreibweisen(ohneTypKuerzel(nummer));
    }

    /**
     * Schreibweisen, unter denen dieselbe Rechnung schon erfasst sein kann, klein geschrieben, für den
     * Vergleich mit {@code LOWER(dokumentid) IN (…)}; leere Liste bei leerer Nummer.
     * <ul>
     *   <li>ausgeliefertes Format mit Kürzel („RE-2025/03/00012“): sie selbst und ohne Kürzel. Ein
     *       anderes Kürzel ist ein anderes Dokument.</li>
     *   <li>ausgeliefertes Format ohne Kürzel („2025/03/00012“): sie selbst und mit jedem Kürzel, denn
     *       das Kürzel wurde weggelassen.</li>
     *   <li>jedes andere Format: nur sie selbst.</li>
     * </ul>
     */
    public static List<String> schreibweisen(String nummer) {
        if (nummer == null || nummer.isBlank()) {
            return List.of();
        }
        String selbst = nummer.strip().toLowerCase(Locale.ROOT);
        String basis = ohneTypKuerzel(nummer).toLowerCase(Locale.ROOT);
        Set<String> ergebnis = new LinkedHashSet<>();
        ergebnis.add(selbst);
        if (AUSGELIEFERTES_FORMAT.matcher(basis).matches()) {
            ergebnis.add(basis);
            if (basis.equals(selbst)) {
                KUERZEL.forEach(kuerzel -> ergebnis.add(kuerzel.toLowerCase(Locale.ROOT) + "-" + basis));
            }
        }
        return List.copyOf(ergebnis);
    }
}
