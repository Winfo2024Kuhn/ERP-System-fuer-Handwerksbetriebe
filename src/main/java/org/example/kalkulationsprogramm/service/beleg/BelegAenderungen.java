package org.example.kalkulationsprogramm.service.beleg;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Sammelt beim Ändern eines Belegs die Zeilen „Feld: alt → neu“ für den Beleg-Verlauf. Beträge zählen bei gleichem
 * Wert als unverändert (12,0 = 12,00). Ein Update ohne echte Änderung ergibt keinen Eintrag.
 */
final class BelegAenderungen {

    private static final int MAX_WERT_LAENGE = 60;

    private final List<String> zeilen = new ArrayList<>();

    /** Hängt „Feld: alt → neu“ an, wenn sich wirklich etwas geändert hat. */
    void merke(String feld, Object alt, Object neu) {
        boolean gleich = (alt instanceof BigDecimal a && neu instanceof BigDecimal n)
                ? a.compareTo(n) == 0
                : Objects.equals(alt, neu);
        if (gleich) return;
        zeilen.add(feld + ": " + darstellen(alt) + " → " + darstellen(neu));
    }

    /** Freier Text, z. B. „Kostenstellen-Aufteilung neu gesetzt“. */
    void vermerke(String text) {
        zeilen.add(text);
    }

    boolean leer() {
        return zeilen.isEmpty();
    }

    /** Alle Zeilen mit „; “ verbunden – so steht es im Verlauf. */
    String text() {
        return String.join("; ", zeilen);
    }

    private static String darstellen(Object o) {
        if (o == null) return "leer";
        String s = o.toString();
        return s.length() > MAX_WERT_LAENGE ? s.substring(0, MAX_WERT_LAENGE) + "…" : s;
    }
}
