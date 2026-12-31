package org.example.kalkulationsprogramm.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.LieferantDokumentPosition;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;

/**
 * Eine Gutschrift mindert Kosten und ist deshalb negativ gespeichert, ältere manchmal positiv. Beim Aufteilen sieht und
 * schreibt der Nutzer trotzdem nie ein Minus: Hier werden alle Beträge so gedreht, dass die Gutschrift insgesamt
 * positiv ist. Bei anderen Dokumenten bleibt alles, wie es ist.
 *
 * @param positionenDrehen die Zeilen sind in Summe negativ; eine Gegenbuchung darin wird dann negativ
 */
public record Betragsansicht(boolean gutschrift, boolean positionenDrehen) {

    public static Betragsansicht von(LieferantGeschaeftsdokument gd, List<LieferantDokumentPosition> positionen) {
        boolean gutschrift = gd.getDokument() != null && gd.getDokument().getTyp() == LieferantDokumentTyp.GUTSCHRIFT;
        return new Betragsansicht(gutschrift, gutschrift && positionen.stream()
                .map(LieferantDokumentPosition::getGesamtpreisNetto).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add).signum() < 0);
    }

    /** Betrag des ganzen Belegs. */
    public BigDecimal beleg(BigDecimal betrag) {
        return gutschrift && betrag != null ? betrag.abs() : betrag;
    }

    /** Summe einer Zeile. */
    public BigDecimal zeile(BigDecimal betrag) {
        return positionenDrehen && betrag != null ? betrag.negate() : betrag;
    }

    /** Menge und Einzelpreis: Das Vorzeichen steckt danach allein in der Summe der Zeile. */
    public BigDecimal ohneMinus(BigDecimal wert) {
        return positionenDrehen && wert != null ? wert.abs() : wert;
    }

    /** Eingegebener, positiver Anteil so, wie er gespeichert wird. */
    public BigDecimal gespeichert(BigDecimal anteil) {
        return gutschrift ? DokumentBetragsvorzeichen.alsMinderung(anteil) : anteil;
    }

    /**
     * Teilt den Beleg nach Positionen auf, alle Beträge in dieser Ansicht.
     *
     * @param ziele   Ziele je Warenposition, bei mehreren mit Menge
     * @param bezuege neuer Bezug je Nebenkostenzeile; fehlt eine Zeile, gilt der gespeicherte
     */
    public static PositionsAufteilung.Ergebnis teileAuf(LieferantGeschaeftsdokument gd,
            List<LieferantDokumentPosition> positionen, Map<Long, List<PositionsAufteilung.Teil>> ziele,
            Map<Long, Set<Long>> bezuege) {
        Betragsansicht ansicht = von(gd, positionen);
        List<PositionsAufteilung.Eingabe> eingabe = positionen.stream()
                .map(p -> new PositionsAufteilung.Eingabe(p.getId(), p.getPositionsArt(),
                        ansicht.zeile(p.getGesamtpreisNetto()), ziele.get(p.getId()),
                        p.istWare() ? Set.of() : bezuege.getOrDefault(p.getId(), p.getBezugPositionIds())))
                .toList();
        return PositionsAufteilung.berechne(eingabe, ansicht.beleg(gd.getBetragNetto()),
                ansicht.beleg(gd.getBetragBrutto()));
    }
}
