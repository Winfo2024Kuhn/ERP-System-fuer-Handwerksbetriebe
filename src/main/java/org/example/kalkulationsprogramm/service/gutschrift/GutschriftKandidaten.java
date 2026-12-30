package org.example.kalkulationsprogramm.service.gutschrift;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;

/**
 * Zu welchen Rechnungen eine Gutschrift nach Datum und Betrag überhaupt gehören kann. Gilt nur für den Vorschlag; von
 * selbst verknüpft der Abgleich weiterhin nur bei gleicher Nummer oder gleichem Betrag.
 */
final class GutschriftKandidaten {

    /** Manche Lieferanten schreiben die Gutschrift schon, bevor die Rechnung kommt. */
    static final int TAGE_VOR_RECHNUNG = 14;
    static final int TAGE_NACH_RECHNUNG = 365;
    /** Ohne weiteren Hinweis zählt nur eine Rechnung, die so kurz davor kam. */
    static final int TAGE_ZEITNAH = 45;

    private GutschriftKandidaten() {
    }

    /** Alle Rechnungen, an denen die Gutschrift schon hängt, auch nicht sichtbare. */
    static List<LieferantDokument> verbundene(LieferantDokument gutschrift) {
        return verbundene(gutschrift, LieferantDokumentTyp.RECHNUNG).toList();
    }

    private static Stream<LieferantDokument> verbundene(LieferantDokument dokument, LieferantDokumentTyp typ) {
        return Stream.of(dokument.getVerknuepfteDokumente(), dokument.getVerknuepftVon())
                .flatMap(Collection::stream).filter(d -> d.getTyp() == typ).distinct();
    }

    static boolean moeglich(LieferantDokument gutschrift, LieferantDokument rechnung) {
        LieferantGeschaeftsdokument g = gutschrift.getGeschaeftsdaten();
        LieferantGeschaeftsdokument r = rechnung.getGeschaeftsdaten();
        return r != null && imZeitraum(g.getDokumentDatum(), r.getDokumentDatum(), TAGE_NACH_RECHNUNG)
                && passtInDenRest(gutschrift, rechnung);
    }

    static boolean zeitnah(LieferantDokument gutschrift, LieferantDokument rechnung) {
        LocalDate g = gutschrift.getGeschaeftsdaten().getDokumentDatum();
        LocalDate r = rechnung.getGeschaeftsdaten().getDokumentDatum();
        return g != null && r != null && imZeitraum(g, r, TAGE_ZEITNAH);
    }

    private static boolean imZeitraum(LocalDate gutschrift, LocalDate rechnung, int tage) {
        return gutschrift == null || rechnung == null || !rechnung.isAfter(gutschrift.plusDays(TAGE_VOR_RECHNUNG))
                && !rechnung.isBefore(gutschrift.minusDays(tage));
    }

    /**
     * Ist die Gutschrift zusammen mit allen, die schon an der Rechnung hängen, höchstens so hoch wie die Rechnung?
     * Vergleicht brutto, sonst netto; fehlt beides auf einer Seite, spricht nichts dagegen. Andere Gutschriften ohne
     * Betrag zählen nicht mit.
     */
    static boolean passtInDenRest(LieferantDokument gutschrift, LieferantDokument rechnung) {
        return passt(gutschrift, rechnung, LieferantGeschaeftsdokument::getBetragBrutto)
                .or(() -> passt(gutschrift, rechnung, LieferantGeschaeftsdokument::getBetragNetto)).orElse(true);
    }

    private static Optional<Boolean> passt(LieferantDokument gutschrift, LieferantDokument rechnung,
            Function<LieferantGeschaeftsdokument, BigDecimal> betrag) {
        BigDecimal eigener = betrag.apply(gutschrift.getGeschaeftsdaten());
        BigDecimal ganze = betrag.apply(rechnung.getGeschaeftsdaten());
        if (eigener == null || ganze == null) {
            return Optional.empty();
        }
        BigDecimal summe = verbundene(rechnung, LieferantDokumentTyp.GUTSCHRIFT)
                .filter(g -> !g.getId().equals(gutschrift.getId())).map(LieferantDokument::getGeschaeftsdaten)
                .filter(Objects::nonNull).map(betrag).filter(Objects::nonNull).map(BigDecimal::abs)
                .reduce(eigener.abs(), BigDecimal::add);
        return Optional.of(summe.compareTo(ganze) <= 0);
    }
}
