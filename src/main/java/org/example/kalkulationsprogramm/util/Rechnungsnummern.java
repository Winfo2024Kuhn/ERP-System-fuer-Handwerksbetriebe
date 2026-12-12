package org.example.kalkulationsprogramm.util;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Rechnungsnummern mit und ohne Typ-Kürzel vergleichen (rein, ohne Spring). Seit dem 20.04.2026 tragen
 * Ausgangsdokumente ein Kürzel vor der Nummer („RE-2025/03/00012“), ältere Nummern und Nummern aus
 * hochgeladenen E-Rechnungen oft nicht („2025/03/00012“). Der Monatszähler ist für alle Typen gemeinsam,
 * dieselbe Nummer ohne Kürzel ist also dasselbe Dokument. Dieser Vergleich stimmt nur, solange
 * {@code AusgangsGeschaeftsDokumentService.generiereNummer} einen gemeinsamen Zähler für alle Typen
 * nutzt – bekäme jeder Typ einen eigenen Zähler, wären „RE-2025/03/00012“ und „AR-2025/03/00012“
 * verschiedene Dokumente. Wer prüft, ob eine Rechnung schon erfasst ist,
 * vergleicht über {@link #schreibweisen(String)} (Issue #503).
 */
public final class Rechnungsnummern {

    /**
     * Kürzel aller Typen mit Nummernkreis, aus {@link AusgangsGeschaeftsDokumentTyp#praefix()} – dieselbe
     * Quelle wie die Nummernvergabe, ein neuer Typ wird also automatisch erkannt.
     */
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
     * Alle Schreibweisen derselben Nummer, klein geschrieben: ohne Kürzel und mit jedem Kürzel. Für den
     * Vergleich mit {@code LOWER(dokumentid) IN (…)}; leere Liste bei leerer Nummer.
     */
    public static List<String> schreibweisen(String nummer) {
        String basis = ohneTypKuerzel(nummer).toLowerCase(Locale.ROOT);
        if (basis.isEmpty()) {
            return List.of();
        }
        Set<String> ergebnis = new LinkedHashSet<>();
        ergebnis.add(basis);
        for (String kuerzel : KUERZEL) {
            ergebnis.add(kuerzel.toLowerCase(Locale.ROOT) + "-" + basis);
        }
        return List.copyOf(ergebnis);
    }
}
