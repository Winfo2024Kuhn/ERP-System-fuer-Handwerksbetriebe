package org.example.kalkulationsprogramm.util;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Locale;

/** Euro-Beträge für Meldungen und Ausdrucke. */
public final class Geldtext {

    private Geldtext() {
    }

    /** „1.166,20 €“ mit einfachem Leerzeichen, damit sich der Text suchen und vergleichen lässt. */
    public static String euro(BigDecimal betrag) {
        return NumberFormat.getCurrencyInstance(Locale.GERMANY).format(betrag).replace('\u00A0', ' ');
    }
}
