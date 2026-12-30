package org.example.kalkulationsprogramm.service.fassung;

import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.function.BiPredicate;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.service.fassung.Fassungen.Beleg;

/**
 * Sucht zu einem Angebot oder einer Auftragsbestätigung die Fassung mit gleicher Nummer direkt davor bzw. danach. So
 * landet eine geänderte AB in derselben Bestellung wie die alte, auch wenn kein Angebot beide verbindet.
 */
public final class FassungsVerknuepfung {

    private FassungsVerknuepfung() {
    }

    /**
     * Die beiden Nachbarn einer Fassung.
     *
     * @param aeltere die Fassung davor, das Dokument soll auf sie verweisen
     * @param neuere  die Fassung danach, sie soll auf das Dokument verweisen
     */
    public record Nachbarn(Optional<LieferantDokument> aeltere, Optional<LieferantDokument> neuere) {
        private static final Nachbarn KEINE = new Nachbarn(Optional.empty(), Optional.empty());
    }

    /**
     * @param daten      Geschäftsdaten des Dokuments; bei der ersten Analyse hängen sie noch nicht daran
     * @param kandidaten Dokumente desselben Lieferanten
     * @param gesperrt   von Hand gelöste Paare, sie werden nicht wieder verknüpft
     */
    public static Nachbarn suche(LieferantDokument dokument, LieferantGeschaeftsdokument daten,
            Collection<LieferantDokument> kandidaten, BiPredicate<Long, Long> gesperrt) {
        if (dokument.getId() == null || !Fassungen.moeglich(dokument.getTyp())) {
            return Nachbarn.KEINE;
        }
        Beleg ich = new Beleg(dokument.getId(), dokument.getTyp(), daten.getDokumentNummer(), daten.getDokumentDatum());
        List<Beleg> fassungen = new ArrayList<>(List.of(ich));
        for (LieferantDokument k : kandidaten) {
            if (k == null || k.getId() == null || k.getId().equals(dokument.getId())) {
                continue;
            }
            Beleg beleg = Beleg.von(k);
            if (Fassungen.gleicheNummer(ich, beleg) && zeitlichNah(ich, beleg)) {
                fassungen.add(beleg);
            }
        }
        List<Beleg> sortiert = Fassungen.vonAltNachNeu(fassungen);
        int stelle = sortiert.indexOf(ich);
        return new Nachbarn(nachbar(sortiert, stelle - 1, ich, kandidaten, gesperrt),
                nachbar(sortiert, stelle + 1, ich, kandidaten, gesperrt));
    }

    private static Optional<LieferantDokument> nachbar(List<Beleg> sortiert, int stelle, Beleg ich,
            Collection<LieferantDokument> kandidaten, BiPredicate<Long, Long> gesperrt) {
        if (stelle < 0 || stelle >= sortiert.size() || gesperrt.test(ich.id(), sortiert.get(stelle).id())) {
            return Optional.empty();
        }
        return kandidaten.stream().filter(k -> k != null && sortiert.get(stelle).id().equals(k.getId())).findFirst();
    }

    private static boolean zeitlichNah(Beleg a, Beleg b) {
        return a.datum() == null || b.datum() == null
                || Math.abs(ChronoUnit.DAYS.between(a.datum(), b.datum())) <= Fassungen.TAGE_GLEICHE_NUMMER;
    }
}
