package org.example.kalkulationsprogramm.service.fassung;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.example.kalkulationsprogramm.domain.AusgelesenePosition;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.service.PositionsVergleich;

/**
 * Gleiche Nummer, aber geänderter Inhalt: Ist es noch dasselbe Papier oder eine neue Fassung? Nur Angebote und
 * Auftragsbestätigungen haben Fassungen. Bei Rechnungen und Gutschriften bleibt die Nummer allein entscheidend, damit
 * nichts doppelt bezahlt wird.
 *
 * <p>Ein Wert, der auf einer Seite fehlt, ist kein Unterschied. Bei den Artikeln ist der Vergleich vorsichtig, denn
 * dieselbe Kopie wird beim zweiten Mal oft etwas anders ausgelesen: Stimmen die Beträge überein, zählt nur ein klar
 * getauschter Artikel. Eine andere Menge oder ein zusätzlicher Artikel hätte den Betrag geändert.
 */
public final class FassungsVergleich {

    /** Darunter haben zwei Bezeichnungen nichts miteinander zu tun. Dazwischen kann es ein Lesefehler sein. */
    private static final double KLAR_VERSCHIEDEN = 0.3;

    private FassungsVergleich() {
    }

    /** @param positionen {@code null} oder leer = keine Angaben zu Artikeln */
    public record Stand(LieferantDokumentTyp typ, LocalDate datum, BigDecimal netto, BigDecimal brutto,
            LocalDate liefertermin, List<AusgelesenePosition> positionen) {

        public static Stand von(LieferantDokument d, List<AusgelesenePosition> positionen) {
            return von(d.getTyp(), d.getGeschaeftsdaten(), positionen);
        }

        public static Stand von(LieferantDokumentTyp typ, LieferantGeschaeftsdokument daten,
                List<AusgelesenePosition> positionen) {
            return daten == null ? new Stand(typ, null, null, null, null, positionen)
                    : new Stand(typ, daten.getDokumentDatum(), daten.getBetragNetto(), daten.getBetragBrutto(),
                            daten.getLiefertermin(), positionen);
        }
    }

    /** Beide mit gleicher Nummer: Unterscheiden sie sich in Datum, Betrag, Liefertermin oder Artikeln? */
    public static boolean istAndereFassung(Stand a, Stand b) {
        if (!Fassungen.moeglich(a.typ()) || a.typ() != b.typ()) {
            return false;
        }
        return verschieden(a.datum(), b.datum()) || verschiedenerBetrag(a.netto(), b.netto())
                || verschiedenerBetrag(a.brutto(), b.brutto()) || verschieden(a.liefertermin(), b.liefertermin())
                || andereArtikel(a, b);
    }

    private static boolean verschieden(Object a, Object b) {
        return a != null && b != null && !a.equals(b);
    }

    private static boolean verschiedenerBetrag(BigDecimal a, BigDecimal b) {
        return a != null && b != null && a.compareTo(b) != 0;
    }

    private static boolean andereArtikel(Stand a, Stand b) {
        List<PositionsVergleich.Merkmal> links = PositionsVergleich.merkmale(a.positionen());
        List<PositionsVergleich.Merkmal> rechts = PositionsVergleich.merkmale(b.positionen());
        if (links.isEmpty() || rechts.isEmpty()) {
            return false;
        }
        List<PositionsVergleich.Paar> paare = PositionsVergleich.paare(links, rechts);
        List<PositionsVergleich.Merkmal> nurLinks = ohnePartner(links, paare.stream()
                .map(PositionsVergleich.Paar::a).collect(Collectors.toSet()));
        List<PositionsVergleich.Merkmal> nurRechts = ohnePartner(rechts, paare.stream()
                .map(PositionsVergleich.Paar::b).collect(Collectors.toSet()));
        boolean betragBekannt = a.netto() != null && b.netto() != null || a.brutto() != null && b.brutto() != null;
        if (betragBekannt) {
            return klarVerschieden(nurLinks, nurRechts) && !nurLinks.isEmpty() && !nurRechts.isEmpty();
        }
        return klarVerschieden(nurLinks, nurRechts) && !(nurLinks.isEmpty() && nurRechts.isEmpty())
                || paare.stream().anyMatch(p -> andereMenge(links.get(p.a()), rechts.get(p.b())));
    }

    private static List<PositionsVergleich.Merkmal> ohnePartner(List<PositionsVergleich.Merkmal> alle,
            Set<Integer> mitPartner) {
        return IntStream.range(0, alle.size()).filter(i -> !mitPartner.contains(i)).mapToObj(alle::get).toList();
    }

    /** Keiner der übrigen Artikel ähnelt einem der anderen Seite. Trifft auch zu, wenn eine Seite leer ist. */
    private static boolean klarVerschieden(List<PositionsVergleich.Merkmal> links,
            List<PositionsVergleich.Merkmal> rechts) {
        return links.stream().allMatch(l -> rechts.stream()
                .allMatch(r -> PositionsVergleich.aehnlichkeit(l.woerter(), r.woerter()) < KLAR_VERSCHIEDEN));
    }

    private static boolean andereMenge(PositionsVergleich.Merkmal a, PositionsVergleich.Merkmal b) {
        return a.menge() != null && b.menge() != null && a.menge().abs().compareTo(b.menge().abs()) != 0;
    }
}
