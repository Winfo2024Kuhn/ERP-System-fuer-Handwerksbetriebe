package org.example.kalkulationsprogramm.service.wareneingang;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.example.kalkulationsprogramm.dto.GespeichertePosition;
import org.example.kalkulationsprogramm.service.PositionsVergleich;
import org.example.kalkulationsprogramm.service.PositionsVergleich.Merkmal;
import org.example.kalkulationsprogramm.service.PositionsVergleich.Paar;

/**
 * Sucht zu jeder Zeile eines Lieferscheins den bestellten Artikel. Die Paare kommen aus {@link PositionsVergleich}, wie
 * bei der Dokumentenkette. Dort genügt ein ungefähr gleicher Text; hier geht es um Mengen, deshalb gilt ein Paar nur als
 * sicher, wenn auch Maße, Werkstoff und Eindeutigkeit stimmen.
 */
final class ArtikelZuordnung {

    /** Ab diesem Anteil gemeinsamer Wörter ist es ohne Artikelnummer derselbe Artikel. */
    private static final double SICHER_AB = 0.8;
    /** Mehr Zeilen je Beleg vergleicht das Programm nicht, denn der Aufwand wächst im Quadrat. */
    static final int MAX_ZEILEN = 300;

    private final List<Bestellposition> bestellt;
    private final List<Merkmal> merkmale;
    private final boolean unvollstaendig;

    ArtikelZuordnung(List<Bestellposition> alle) {
        List<Bestellposition> vergleichbar = alle.stream().filter(b -> b.merkmal() != null).toList();
        this.unvollstaendig = vergleichbar.size() > MAX_ZEILEN || vergleichbar.size() < alle.size();
        this.bestellt = vergleichbar.stream().limit(MAX_ZEILEN).toList();
        this.merkmale = bestellt.stream().map(Bestellposition::merkmal).toList();
    }

    /**
     * @param artikel {@code null}, wenn nichts Passendes bestellt ist
     * @param sicher  {@code false}: Der Mitarbeiter muss selbst schauen, die Menge zählt nicht mit
     */
    record Treffer(Bestellposition artikel, boolean sicher) {
        static final Treffer UNBEKANNT = new Treffer(null, false);
        static final Treffer NICHT_BESTELLT = new Treffer(null, true);
    }

    /** Je Zeile ein Treffer, in derselben Reihenfolge. */
    List<Treffer> ordneZu(List<GespeichertePosition> zeilen) {
        List<Treffer> ergebnis = new ArrayList<>();
        List<Integer> stellen = new ArrayList<>();
        List<Merkmal> gesucht = new ArrayList<>();
        for (int i = 0; i < zeilen.size(); i++) {
            ergebnis.add(Treffer.UNBEKANNT);
            Merkmal merkmal = Bestellposition.merkmal(zeilen.get(i)).orElse(null);
            if (merkmal != null && gesucht.size() < MAX_ZEILEN) {
                stellen.add(i);
                gesucht.add(merkmal);
            }
        }
        Set<Integer> offen = new HashSet<>();
        for (int i = 0; i < gesucht.size(); i++) {
            offen.add(i);
        }
        for (Paar paar : PositionsVergleich.paare(gesucht, merkmale)) {
            offen.remove(paar.a());
            ergebnis.set(stellen.get(paar.a()), treffer(paar, zeilen.get(stellen.get(paar.a())), gesucht.get(paar.a())));
        }
        // Mehr Zeilen als bestellte Artikel: Derselbe Artikel steht mehrmals auf dem Lieferschein.
        for (int i : offen) {
            GespeichertePosition zeile = zeilen.get(stellen.get(i));
            List<Paar> paar = PositionsVergleich.paare(List.of(gesucht.get(i)), merkmale);
            Treffer treffer = paar.isEmpty() ? nichtGefunden() : treffer(paar.getFirst(), zeile, gesucht.get(i));
            ergebnis.set(stellen.get(i), treffer);
        }
        return ergebnis;
    }

    /** Konnte nicht mit allem Bestellten verglichen werden, wäre „nicht bestellt“ geraten. */
    private Treffer nichtGefunden() {
        return unvollstaendig ? Treffer.UNBEKANNT : Treffer.NICHT_BESTELLT;
    }

    private Treffer treffer(Paar paar, GespeichertePosition zeile, Merkmal merkmal) {
        Bestellposition artikel = bestellt.get(paar.b());
        return new Treffer(artikel, istEindeutig(paar, merkmal) && !widersprichtSich(artikel, zeile, merkmal, paar));
    }

    private boolean istEindeutig(Paar paar, Merkmal merkmal) {
        if (bestellt.get(paar.b()).gleicheWoerter(merkmal.woerter())) {
            return merkmale.stream().filter(m -> m.woerter().equals(merkmal.woerter())
                    && !widersprechendeNummern(m, merkmal)).count() == 1;
        }
        if (paar.gleicheNummer()) {
            return merkmale.stream().filter(m -> merkmal.artikelnummer().equals(m.artikelnummer())).count() == 1;
        }
        return paar.aehnlichkeit() >= SICHER_AB
                && merkmale.stream().filter(m -> !widersprechendeNummern(m, merkmal)
                        && PositionsVergleich.aehnlichkeit(m.woerter(), merkmal.woerter()) >= paar.aehnlichkeit())
                .count() == 1;
    }

    private static boolean widersprechendeNummern(Merkmal a, Merkmal b) {
        return a.artikelnummer() != null && b.artikelnummer() != null && !a.artikelnummer().equals(b.artikelnummer());
    }

    private static boolean widersprichtSich(Bestellposition artikel, GespeichertePosition zeile, Merkmal merkmal,
                                            Paar paar) {
        GespeichertePosition bestellt = artikel.zeile();
        return verschieden(bestellt.abmessung(), zeile.abmessung())
                || verschieden(bestellt.werkstoff(), zeile.werkstoff())
                || !paar.gleicheNummer() && andereMasse(artikel.merkmal().woerter(), merkmal.woerter());
    }

    /** „S235JR“ und „S235JR+AR“ widersprechen sich nicht, „50x5“ und „50x6“ schon. Fehlt eins, gibt es keinen Streit. */
    private static boolean verschieden(String a, String b) {
        if (a == null || b == null || a.isBlank() || b.isBlank()) {
            return false;
        }
        String x = vereinfacht(a);
        String y = vereinfacht(b);
        return !x.contains(y) && !y.contains(x);
    }

    private static String vereinfacht(String text) {
        return text.toLowerCase(Locale.ROOT).replace('×', 'x').replaceAll("[^\\p{L}\\p{N}]", "");
    }

    /** Auf beiden Seiten steht ein Wort mit Ziffer, das der anderen fehlt: 50x5 gegen 60x5. */
    private static boolean andereMasse(Set<String> a, Set<String> b) {
        return hatEigenesMass(a, b) && hatEigenesMass(b, a);
    }

    private static boolean hatEigenesMass(Set<String> woerter, Set<String> andere) {
        return woerter.stream().anyMatch(w -> w.chars().anyMatch(Character::isDigit) && !andere.contains(w));
    }
}
