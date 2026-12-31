package org.example.kalkulationsprogramm.service.zeugnis;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.ZeugnisMerkmale;
import org.example.kalkulationsprogramm.domain.ZeugnisZeile;
import org.example.kalkulationsprogramm.service.zeugnis.MerkmalsVergleich.Grad;

/**
 * Welche der gespeicherten Zeilen ist welche der neu ausgelesenen? So behält eine Zeile beim erneuten Auslesen ihre
 * Entscheidung von Hand. Rein.
 *
 * @param treffer gespeicherte Zeile und ihre neuen Werte
 * @param neu     ausgelesene Zeilen, die es noch nicht gab
 */
record ZeilenAbgleich(Map<ZeugnisZeile, ZeugnisMerkmale> treffer, List<ZeugnisMerkmale> neu) {

    static ZeilenAbgleich von(List<ZeugnisZeile> gespeichert, List<ZeugnisMerkmale> gelesen) {
        List<ZeugnisZeile> alt = new ArrayList<>(gespeichert);
        List<ZeugnisMerkmale> neu = new ArrayList<>(gelesen);
        Map<ZeugnisZeile, ZeugnisMerkmale> treffer = new LinkedHashMap<>();
        for (ZeugnisZeile zeile : gespeichert) {
            ZeugnisMerkmale gesucht = zeile.getMerkmale().vereinheitlicht();
            neu.stream().filter(n -> n.vereinheitlicht().equals(gesucht)).findFirst()
                    .ifPresent(n -> verbinde(zeile, n, alt, neu, treffer));
        }
        nimmEindeutige(alt, neu, treffer);
        // Bleibt auf beiden Seiten genau eine, ist es dieselbe, solange nichts dagegen spricht.
        if (alt.size() == 1 && neu.size() == 1 && grad(alt.getFirst().getMerkmale(), neu.getFirst()) != Grad.WIDERSPRUCH) {
            verbinde(alt.getFirst(), neu.getFirst(), alt, neu, treffer);
        }
        return new ZeilenAbgleich(treffer, neu);
    }

    private static void nimmEindeutige(List<ZeugnisZeile> alt, List<ZeugnisMerkmale> neu,
            Map<ZeugnisZeile, ZeugnisMerkmale> treffer) {
        for (ZeugnisZeile zeile : List.copyOf(alt)) {
            List<ZeugnisMerkmale> passende = neu.stream().filter(n -> passt(zeile.getMerkmale(), n)).toList();
            if (passende.size() == 1
                    && alt.stream().filter(a -> passt(a.getMerkmale(), passende.getFirst())).count() == 1) {
                verbinde(zeile, passende.getFirst(), alt, neu, treffer);
            }
        }
    }

    private static void verbinde(ZeugnisZeile zeile, ZeugnisMerkmale werte, List<ZeugnisZeile> alt,
            List<ZeugnisMerkmale> neu, Map<ZeugnisZeile, ZeugnisMerkmale> treffer) {
        treffer.put(zeile, werte);
        alt.remove(zeile);
        neu.remove(werte);
    }

    private static boolean passt(ZeugnisMerkmale a, ZeugnisMerkmale b) {
        return grad(a, b).reichtFuerAutomatik();
    }

    static Grad grad(ZeugnisMerkmale a, ZeugnisMerkmale b) {
        return MerkmalsVergleich.vergleiche(a.alsPosition(null), b.alsPosition(null)).grad();
    }
}
