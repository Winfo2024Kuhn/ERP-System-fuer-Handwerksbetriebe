package org.example.kalkulationsprogramm.service.nachkalkulation;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

import org.example.kalkulationsprogramm.domain.ArtikelInProjekt;
import org.example.kalkulationsprogramm.domain.Materialkosten;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.Zeitbuchung;
import org.example.kalkulationsprogramm.repository.LieferantenanteilZeile;

/**
 * Die eine Rechnung für das Ergebnis eines Projekts (rein, ohne Spring): Projektseite, Erfolgsanalyse und
 * Kundenakte zeigen dieselbe Zahl. Kalkulatorisch, kein abgeflossenes Geld. Gerundet wird erst am Ende.
 */
public final class ProjektErgebnisRechnung {

    private ProjektErgebnisRechnung() {
    }

    /**
     * Netto − Stunden × Stundensatz − Material − Kundenabzüge. Bei Artikeln zählt nur Ware aus dem eigenen Lager:
     * Bestellte Ware kommt über die Lieferantenrechnung ins Projekt und würde sonst doppelt zählen.
     *
     * @param projekt mit Zeitbuchungen und Handeinträgen
     * @param netto   Auftragspreis netto, {@code null} zählt als 0
     * @param artikel Artikel des Projekts
     * @param anteile Lieferantendokumente des Projekts, nach ID sortiert
     * @param kundenabzuege Skonto und Nachlässe netto, {@code null} zählt als 0
     */
    public static ProjektErgebnis berechne(Projekt projekt, BigDecimal netto, Collection<ArtikelInProjekt> artikel,
            Collection<LieferantenanteilZeile> anteile, BigDecimal kundenabzuege) {
        BigDecimal preis = netto == null ? BigDecimal.ZERO : netto;
        BigDecimal arbeit = arbeitskosten(projekt.getZeitbuchungen());
        BigDecimal material = handeintraege(projekt.getMaterialkosten())
                .add(lagerware(artikel))
                .add(Lieferantenanteile.summe(anteile));
        BigDecimal abzuege = kundenabzuege == null ? BigDecimal.ZERO : kundenabzuege;
        return new ProjektErgebnis(cent(preis), cent(arbeit), cent(material), cent(abzuege),
                cent(preis.subtract(arbeit).subtract(material).subtract(abzuege)));
    }

    private static BigDecimal arbeitskosten(List<Zeitbuchung> zeiten) {
        return oderLeer(zeiten).stream()
                .filter(z -> z.getAnzahlInStunden() != null && z.getArbeitsgangStundensatz() != null
                        && z.getArbeitsgangStundensatz().getSatz() != null)
                .map(z -> z.getAnzahlInStunden().multiply(z.getArbeitsgangStundensatz().getSatz()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal handeintraege(List<Materialkosten> eintraege) {
        return oderLeer(eintraege).stream().map(Materialkosten::getBetrag).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal lagerware(Collection<ArtikelInProjekt> artikel) {
        return oderLeer(artikel).stream().filter(ArtikelInProjekt::isAusLager).map(ArtikelGesamtpreis::fuer)
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static <T> Collection<T> oderLeer(Collection<T> werte) {
        return werte == null ? List.of() : werte;
    }

    private static BigDecimal cent(BigDecimal betrag) {
        return betrag.setScale(2, RoundingMode.HALF_UP);
    }
}
