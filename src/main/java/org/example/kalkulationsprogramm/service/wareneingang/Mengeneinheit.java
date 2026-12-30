package org.example.kalkulationsprogramm.service.wareneingang;

import java.util.Locale;
import org.example.kalkulationsprogramm.util.EinheitenCode;

/** Vergleicht Einheiten, wie sie auf Belegen stehen („Stk“, „St.“, „lfm“). Rechnet nie um. */
final class Mengeneinheit {

    private Mengeneinheit() {
    }

    /** Fehlt die Einheit nur auf einer Seite, sind sie nicht gleich: Niemand weiß, was gemeint war. */
    static boolean gleich(String a, String b) {
        return schluessel(a).equals(schluessel(b));
    }

    private static String schluessel(String einheit) {
        if (einheit == null || einheit.isBlank()) {
            return "";
        }
        String text = einheit.toLowerCase(Locale.ROOT).replace(".", "").replace(" ", "");
        if (text.equalsIgnoreCase(EinheitenCode.EINHEIT)) {
            return EinheitenCode.unEceCode("Stk"); // E-Rechnungen schreiben für Stück oft den Code „Einheit“
        }
        String code = EinheitenCode.unEceCode(einheit);
        return code.equals(EinheitenCode.EINHEIT) ? text : code;
    }
}
