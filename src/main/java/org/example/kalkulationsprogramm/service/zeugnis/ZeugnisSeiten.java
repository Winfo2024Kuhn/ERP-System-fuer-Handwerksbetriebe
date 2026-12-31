package org.example.kalkulationsprogramm.service.zeugnis;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import org.example.kalkulationsprogramm.domain.ZeugnisTeil;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.service.pdf.PdfSeitenAuswahl;

/** Rechnet mit den Seiten der Teile eines Zeugnisses. Rein. */
final class ZeugnisSeiten {

    /** Mehr Seiten teilt niemand auf, weder die KI noch jemand von Hand. */
    static final int HOECHSTENS = 60;

    private ZeugnisSeiten() {
    }

    static List<Integer> alle(int gesamt) {
        return IntStream.rangeClosed(1, gesamt).boxed().toList();
    }

    /** Die Seiten eines gespeicherten Teils, soweit es sie in der Datei gibt (sie kann inzwischen getauscht sein). */
    static List<Integer> von(ZeugnisTeil teil, int gesamt) {
        return von(teil.getSeiten(), gesamt);
    }

    /** @param seiten wie gespeichert; {@code null} = alle */
    static List<Integer> von(String seiten, int gesamt) {
        if (seiten == null) {
            return alle(gesamt);
        }
        try {
            return PdfSeitenAuswahl.lies(seiten, Math.max(gesamt, HOECHSTENS), ZeugnisTeil.MAX_SEITENTEXT)
                    .stream().filter(s -> s <= gesamt).toList();
        } catch (UngueltigeEingabeException e) {
            return List.of();
        }
    }

    static List<Integer> offene(List<List<Integer>> teile, int gesamt) {
        Set<Integer> belegt = new HashSet<>();
        teile.forEach(belegt::addAll);
        return alle(gesamt).stream().filter(s -> !belegt.contains(s)).toList();
    }

    static boolean mehrfachBelegt(List<List<Integer>> teile) {
        Set<Integer> gesehen = new HashSet<>();
        return teile.stream().flatMap(List::stream).anyMatch(s -> !gesehen.add(s));
    }
}
