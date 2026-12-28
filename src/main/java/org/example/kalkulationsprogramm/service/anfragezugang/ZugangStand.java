package org.example.kalkulationsprogramm.service.anfragezugang;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Welche Adresse bis wann frei ist. Schlüssel sind kleingeschriebene Adressen; was fehlt, ist nicht frei. */
record ZugangStand(Map<String, LocalDate> freiBis) {

    static String schluessel(String email) {
        return email.toLowerCase(Locale.ROOT);
    }

    /** Letzter Tag der Freigabe, {@code null}, wenn die Adresse nicht frei ist. */
    LocalDate gueltigBis(String email) {
        return freiBis.get(schluessel(email));
    }

    /** Derselbe Stand mit neuem Datum für eine Adresse ({@code null} = nicht mehr frei). */
    ZugangStand mit(String email, LocalDate gueltigBis) {
        Map<String, LocalDate> neu = new HashMap<>(freiBis);
        neu.put(schluessel(email), gueltigBis);
        return new ZugangStand(neu);
    }
}
