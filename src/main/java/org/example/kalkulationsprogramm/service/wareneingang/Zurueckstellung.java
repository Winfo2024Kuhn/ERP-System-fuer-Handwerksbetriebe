package org.example.kalkulationsprogramm.service.wareneingang;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.example.kalkulationsprogramm.domain.PositionsArt;
import org.example.kalkulationsprogramm.domain.WareneingangMangel;
import org.example.kalkulationsprogramm.dto.GespeichertePosition;
import org.example.kalkulationsprogramm.dto.offeneposten.ZurueckgestelltDto;
import org.example.kalkulationsprogramm.dto.offeneposten.ZurueckgestelltDto.Grund;

/**
 * Ist alles da, was eine Rechnung berechnet? Regeln: docs/WARENEINGANG_BUERO.md. Reine Rechnung ohne Datenbank; die
 * Ware ordnet {@link ArtikelZuordnung} zu, wie beim Vergleich am Handy. Im Zweifel gibt es keinen Hinweis.
 */
final class Zurueckstellung {

    private Zurueckstellung() {
    }

    /**
     * @param rechnung       Positionen der Rechnung
     * @param direkt         {@code false} = die Lieferungen gehören nur über die Bestellung zur Rechnung
     * @param lieferungen    die zur Rechnung gehören; ihre Reklamationen halten sie auf
     * @param weitere        alle übrigen, auf die diese oder eine ältere Rechnung zugreift
     * @param ware           Nummern der Lieferungen, deren Ware für diese Rechnung zählt
     * @param aeltere        ältere Rechnungen, die vorher zugreifen, älteste zuerst
     * @param bestellung     Positionen der geltenden Auftragsbestätigung; {@code null}, wenn keine eindeutig ist
     * @param gutgeschrieben zu dieser Rechnung gibt es eine Gutschrift: Fehlende Ware kann damit erledigt sein
     */
    record Vorgang(List<GespeichertePosition> rechnung, boolean direkt, List<Lieferung> lieferungen,
                   List<Lieferung> weitere, List<String> ware, List<Aeltere> aeltere,
                   List<GespeichertePosition> bestellung, boolean gutgeschrieben) {

        /** Derselbe Vorgang, als wäre die Reklamation dieser Lieferung schon geschlossen. */
        Vorgang ohneReklamation(Long lieferungId) {
            return new Vorgang(rechnung, direkt, geschlossen(lieferungen, lieferungId),
                    geschlossen(weitere, lieferungId), ware, aeltere, bestellung, gutgeschrieben);
        }

        private static List<Lieferung> geschlossen(List<Lieferung> alle, Long lieferungId) {
            return alle.stream().map(l -> l.id().equals(lieferungId) ? l.geklaert() : l).toList();
        }
    }

    /** @param ware Nummern der Lieferungen in der Reihenfolge, in der sie zugreift */
    record Aeltere(List<GespeichertePosition> rechnung, List<String> ware) {
    }

    /** @param zeilen mit der angekommenen Menge, ohne Kontrolle mit der laut Lieferschein */
    record Lieferung(Long id, String nummer, boolean kontrolliert, boolean reklamationOffen, List<Zeile> zeilen) {

        Lieferung geklaert() {
            return new Lieferung(id, nummer, kontrolliert, false,
                    zeilen.stream().map(z -> new Zeile(z.ware(), z.mangel(), false)).toList());
        }
    }

    /** @param mangelOffen die offene Reklamation meldet ihn; ein geklärter hält nichts mehr auf */
    record Zeile(GespeichertePosition ware, WareneingangMangel mangel, boolean mangelOffen) {
    }

    static Optional<ZurueckgestelltDto> pruefe(Vorgang vorgang) {
        Set<String> eigene = jeNummer(vorgang.lieferungen()).keySet();
        Map<String, Lieferung> alle = jeNummer(Stream.concat(vorgang.lieferungen().stream(),
                vorgang.weitere().stream()).toList());
        if (Stream.concat(eigene.stream(), vorgang.ware().stream()).map(alle::get)
                .noneMatch(Lieferung::kontrolliert)) {
            return Optional.empty();
        }
        List<Bestellposition> berechnet = Bestellposition.aus(nurWare(vorgang.rechnung()));
        ArtikelZuordnung zuordnung = new ArtikelZuordnung(berechnet);
        // Die Rechnung hängt vielleicht am Mail-Exemplar, die Reklamation am Papier.
        return eigene.stream().map(alle::get).filter(Lieferung::reklamationOffen)
                .filter(l -> vorgang.direkt() || betrifft(zuordnung, l)).min(Comparator.comparing(Lieferung::id))
                .map(Zurueckstellung::reklamation)
                .or(() -> vorgang.gutgeschrieben() ? Optional.empty()
                        : wareFehlt(berechnet, zuordnung, new Warenverteilung(zuordnung, alle), vorgang, eigene));
    }

    /** Derselbe Lieferschein kommt per Mail und auf Papier. Es zählt der, an dem jemand etwas festgestellt hat. */
    private static Map<String, Lieferung> jeNummer(List<Lieferung> alle) {
        Map<String, Lieferung> jeNummer = new LinkedHashMap<>();
        alle.stream().sorted(Comparator.comparing((Lieferung l) -> !l.reklamationOffen())
                        .thenComparing(l -> !l.kontrolliert()).thenComparing(Lieferung::id))
                .forEach(l -> jeNummer.putIfAbsent(Belegnetz.nummernSchluessel(l.nummer(), l.id()), l));
        return jeNummer;
    }

    /** Auch ein unsicherer Treffer: Bei einem gemeldeten Mangel schaut besser jemand nach. */
    private static boolean betrifft(ArtikelZuordnung zuordnung, Lieferung lieferung) {
        return zuordnung.ordneZu(beanstandet(lieferung).stream().map(Zeile::ware).toList()).stream()
                .anyMatch(t -> t.artikel() != null);
    }

    private static List<Zeile> beanstandet(Lieferung lieferung) {
        return lieferung.zeilen().stream().filter(Zeile::mangelOffen).toList();
    }

    private static ZurueckgestelltDto reklamation(Lieferung lieferung) {
        List<Zeile> maengel = beanstandet(lieferung);
        String was = "";
        if (!maengel.isEmpty()) {
            Zeile erste = maengel.getFirst();
            int weitere = maengel.size() - 1;
            was = ": " + MengenText.gekuerzt(erste.ware().bezeichnung()) + ", " + erste.mangel().text()
                    + (weitere == 0 ? "" : " und " + weitere + (weitere == 1 ? " weitere Position"
                    : " weitere Positionen"));
        }
        return new ZurueckgestelltDto(Grund.REKLAMATION_OFFEN,
                "Reklamation offen" + was + " (" + lieferschein(lieferung) + ").", lieferung.id());
    }

    private static Optional<ZurueckgestelltDto> wareFehlt(List<Bestellposition> berechnet, ArtikelZuordnung zuordnung,
            Warenverteilung verteilung, Vorgang vorgang, Set<String> eigene) {
        // Vorher nachsehen, wo es die Ware gibt: Danach ist sie womöglich schon verteilt.
        Map<Bestellposition, Lieferung> fundorte = new LinkedHashMap<>();
        berechnet.forEach(b -> verteilung.fundort(b, vorgang.ware(), eigene).ifPresent(l -> fundorte.put(b, l)));
        vorgang.aeltere().forEach(a -> verteilung.bediene(nurWare(a.rechnung()), a.ware()));
        fundorte.keySet().removeIf(b -> mehrfachBerechnet(b, zuordnung, vorgang));
        for (Map.Entry<Bestellposition, Lieferung> e : fundorte.entrySet()) {
            BigDecimal menge = verteilung.fehlt(e.getKey(), vorgang.ware());
            if (menge.signum() > 0) {
                return Optional.of(fehlt(e.getKey(), menge, e.getValue()));
            }
        }
        return Optional.empty();
    }

    /**
     * Anzahlung oder Korrekturrechnung: Ältere Rechnungen und diese berechnen zusammen mehr, als bestellt ist. Dann
     * steht dieselbe Ware auf zwei Rechnungen, und das Programm weiß nicht, welcher sie gehört.
     */
    private static boolean mehrfachBerechnet(Bestellposition artikel, ArtikelZuordnung zuordnung, Vorgang vorgang) {
        BigDecimal vorher = vorgang.aeltere().stream()
                .map(a -> new Artikelmengen(zuordnung, nurWare(a.rechnung())).sicher(artikel).orElse(BigDecimal.ZERO))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (vorher.signum() == 0 || vorgang.bestellung() == null || artikel.bestellt() == null) {
            return false;
        }
        return new Artikelmengen(zuordnung, nurWare(vorgang.bestellung())).sicher(artikel)
                .map(bestellt -> vorher.add(artikel.bestellt()).compareTo(bestellt) > 0).orElse(true);
    }

    private static ZurueckgestelltDto fehlt(Bestellposition position, BigDecimal menge, Lieferung lieferung) {
        return new ZurueckgestelltDto(Grund.WARE_FEHLT,
                MengenText.menge(menge, position.zeile().mengeneinheit()) + " "
                        + MengenText.gekuerzt(position.zeile().bezeichnung())
                        + (menge.compareTo(BigDecimal.ONE) == 0 ? " fehlt (" : " fehlen (")
                        + lieferschein(lieferung) + ").", lieferung.id());
    }

    private static String lieferschein(Lieferung lieferung) {
        return lieferung.nummer() == null || lieferung.nummer().isBlank() ? "Lieferschein ohne Nummer"
                : "Lieferschein " + MengenText.einzeilig(lieferung.nummer());
    }

    private static List<GespeichertePosition> nurWare(List<GespeichertePosition> zeilen) {
        return zeilen.stream().filter(z -> z.positionsArt() == PositionsArt.WARE).toList();
    }
}
