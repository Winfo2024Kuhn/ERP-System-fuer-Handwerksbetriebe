package org.example.kalkulationsprogramm.service.nummern;

/** Positivliste der Zeichen, die in einer Nummer stehen dürfen (rein, ohne Spring). */
final class NummernZeichen {

    static final String ERLAUBT_TEXT = "Buchstaben, Ziffern und die Zeichen - / . _";

    private static final String UMLAUTE = "äöüÄÖÜß";

    private NummernZeichen() {
    }

    static boolean erlaubt(char zeichen) {
        return zeichen >= 'a' && zeichen <= 'z' || zeichen >= 'A' && zeichen <= 'Z' || zeichen >= '0' && zeichen <= '9'
                || UMLAUTE.indexOf(zeichen) >= 0 || istTrennzeichen(zeichen);
    }

    static boolean istTrennzeichen(char zeichen) {
        return zeichen == '-' || zeichen == '/' || zeichen == '.' || zeichen == '_';
    }

    static boolean alleErlaubt(String text) {
        return text.chars().allMatch(zeichen -> erlaubt((char) zeichen));
    }

    /**
     * Kundennummer für {KN}: Alles außerhalb der Positivliste wird zu „-“ („K 1042“ → „K-1042“), damit eine
     * von Hand vergebene Kundennummer keine Rechnung verhindert. Trennzeichen am Rand fallen weg. Leer,
     * wenn nichts Brauchbares übrig bleibt.
     */
    static String bereinigt(String kundennummer) {
        if (kundennummer == null) {
            return "";
        }
        StringBuilder sauber = new StringBuilder();
        for (char zeichen : kundennummer.strip().toCharArray()) {
            sauber.append(erlaubt(zeichen) ? zeichen : '-');
        }
        int von = 0;
        int bis = sauber.length();
        while (von < bis && istTrennzeichen(sauber.charAt(von))) {
            von++;
        }
        while (bis > von && istTrennzeichen(sauber.charAt(bis - 1))) {
            bis--;
        }
        return sauber.substring(von, bis);
    }
}
