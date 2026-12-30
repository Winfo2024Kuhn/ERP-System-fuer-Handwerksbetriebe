package org.example.kalkulationsprogramm.util;

import java.text.Collator;
import java.util.Locale;

/** Deutsche Reihenfolge für Namen: „Öz“ steht bei O, Groß- und Kleinschreibung zählt nicht. */
public final class NamensReihenfolge {

    private NamensReihenfolge() {
    }

    public static int vergleiche(String a, String b) {
        Collator deutsch = Collator.getInstance(Locale.GERMANY);
        return deutsch.compare(a == null ? "" : a, b == null ? "" : b);
    }
}
