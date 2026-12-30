package org.example.kalkulationsprogramm.service.wareneingang;

import java.math.BigDecimal;

/** Mengen und Bezeichnungen in Sätzen für Menschen: „2,5 m“, „8 Stk“. */
final class MengenText {

    private static final int MAX_BEZEICHNUNG = 80;

    private MengenText() {
    }

    static String menge(BigDecimal menge, String einheit) {
        String zahl = menge.stripTrailingZeros().toPlainString().replace('.', ',');
        return einheit == null || einheit.isBlank() ? zahl : zahl + " " + einzeilig(einheit);
    }

    static String einzeilig(String text) {
        return text.strip().replaceAll("\\s++", " ");
    }

    static String gekuerzt(String bezeichnung) {
        String text = einzeilig(bezeichnung);
        return text.length() > MAX_BEZEICHNUNG ? text.substring(0, MAX_BEZEICHNUNG).strip() + "…" : text;
    }
}
