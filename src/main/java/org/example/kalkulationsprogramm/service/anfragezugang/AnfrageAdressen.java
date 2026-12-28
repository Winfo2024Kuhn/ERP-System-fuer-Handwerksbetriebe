package org.example.kalkulationsprogramm.service.anfragezugang;

import java.util.ArrayList;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Anfrage;

/** E-Mail-Adressen einer Anfrage, so wie sie dort stehen. */
final class AnfrageAdressen {

    private AnfrageAdressen() {
    }

    /** In ihrer Reihenfolge, ohne leere und doppelte. */
    static List<String> von(Anfrage anfrage) {
        List<String> adressen = new ArrayList<>();
        if (anfrage.getKundenEmails() != null) {
            for (String roh : anfrage.getKundenEmails()) {
                String adresse = roh == null ? "" : roh.strip();
                if (!adresse.isEmpty() && adressen.stream().noneMatch(adresse::equalsIgnoreCase)) {
                    adressen.add(adresse);
                }
            }
        }
        return adressen;
    }

    static boolean enthaelt(Anfrage anfrage, String adresse) {
        return von(anfrage).stream().anyMatch(adresse::equalsIgnoreCase);
    }
}
