package org.example.kalkulationsprogramm.service.dateistaende;

import java.util.Locale;
import java.util.Set;

/** Welche Dateiarten frühere Stände haben können: alles, was unter demselben Namen weiterbearbeitet wird. */
public final class Dateiart {

    private static final Set<String> EXCEL = Set.of("xls", "xlsx", "xlsm");
    private static final Set<String> ZEICHNUNG = Set.of("sza", "tcd");

    private Dateiart() {
    }

    public static boolean hatStaende(String dateiname) {
        return istExcel(dateiname) || ZEICHNUNG.contains(endung(dateiname));
    }

    static boolean istExcel(String dateiname) {
        return EXCEL.contains(endung(dateiname));
    }

    /** Endung ohne Punkt, klein geschrieben; ohne Endung leer. */
    static String endung(String dateiname) {
        int punkt = dateiname == null ? -1 : dateiname.lastIndexOf('.');
        return punkt < 0 ? "" : dateiname.substring(punkt + 1).toLowerCase(Locale.ROOT);
    }
}
