package org.example.kalkulationsprogramm.util;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import org.example.kalkulationsprogramm.service.mail.VersandAnhang;

/**
 * Vergibt eindeutige Eintragsnamen für ein ZIP-Archiv (z. B. „Alle Anhänge herunterladen“).
 *
 * <p>Handy-Mails schicken mehrere Fotos oft unter demselben Namen ({@code image.jpg}); ein ZIP
 * verträgt keine doppelten Einträge. Der erste Name bleibt, weitere bekommen „ (2)“, „ (3)“ … vor
 * der Endung. Pfadanteile werden über {@link VersandAnhang#sichererName} abgeschnitten (Zip-Slip).
 * Eine Instanz gilt für genau ein Archiv.
 */
public final class ZipEintragNamen {

    private static final String RUECKFALL = "anhang";

    private final Set<String> vergeben = new HashSet<>();

    /** Liefert einen sicheren Namen, der in diesem Archiv noch nicht vorkommt (Groß/Klein egal). */
    public String eindeutig(String rohName) {
        String name = VersandAnhang.sichererName(rohName, RUECKFALL);
        if (vergeben.add(name.toLowerCase(Locale.ROOT))) {
            return name;
        }
        int punkt = name.lastIndexOf('.');
        String stamm = punkt > 0 ? name.substring(0, punkt) : name;
        String endung = punkt > 0 ? name.substring(punkt) : "";
        for (int nr = 2; ; nr++) {
            String kandidat = stamm + " (" + nr + ")" + endung;
            if (vergeben.add(kandidat.toLowerCase(Locale.ROOT))) {
                return kandidat;
            }
        }
    }
}
