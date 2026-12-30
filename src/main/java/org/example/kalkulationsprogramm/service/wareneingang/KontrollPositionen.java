package org.example.kalkulationsprogramm.service.wareneingang;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.example.kalkulationsprogramm.domain.WareneingangHinweis;
import org.example.kalkulationsprogramm.domain.WareneingangMangel;
import org.example.kalkulationsprogramm.domain.WareneingangPosition;
import org.example.kalkulationsprogramm.dto.WareneingangDto.Eingabe;
import org.example.kalkulationsprogramm.dto.WareneingangDto.Position;
import org.example.kalkulationsprogramm.dto.WareneingangDto.PositionEingabe;
import org.example.kalkulationsprogramm.service.wareneingang.WareneingangKonflikt.Code;

/**
 * Verbindet die Positionen aus dem Vergleich mit den Angaben des Mitarbeiters. Was er nicht nennt, passt: angekommen
 * wie auf dem Lieferschein, und was dort fehlt, gilt als nicht geliefert.
 */
final class KontrollPositionen {

    private static final String NEU_GELESEN = "Der Lieferschein wurde inzwischen neu gelesen. Bitte noch einmal prüfen.";

    private static final int MAX_POSITIONEN = 300;
    static final int MAX_TEXT = 500;
    private static final int MAX_EINHEIT = 20;
    private static final BigDecimal MAX_MENGE = new BigDecimal("1000000");
    /** Mit Exponenten wie 1e-999999999 würde schon das Runden den Speicher füllen. */
    private static final int MAX_STELLEN = 30;

    private KontrollPositionen() {
    }

    /** Alles, was sich ohne die Lieferung prüfen lässt; sonst 400. */
    static void pruefe(Eingabe eingabe) {
        if (eingabe == null || eingabe.vorgangId() == null || leer(eingabe.stand()) || eingabe.positionen() == null
                || eingabe.positionen().stream().anyMatch(Objects::isNull)) {
            throw WareneingangZugriff.ungueltig("Die Angaben sind unvollständig. Bitte öffne die Lieferung neu.");
        }
        if (eingabe.positionen().size() > MAX_POSITIONEN) {
            throw WareneingangZugriff.ungueltig("Mehr als " + MAX_POSITIONEN + " Positionen gehen nicht auf einmal.");
        }
        eingabe.positionen().forEach(KontrollPositionen::pruefe);
    }

    /**
     * Was der Mitarbeiter nicht gesehen hat, darf auch nicht als „passt“ gespeichert werden; sonst 409.
     *
     * @param stand Prüfwert der Positionen, die das Handy gezeigt hat
     */
    static void pruefeStand(String stand, List<Position> aktuell) {
        if (!PositionenStand.von(aktuell).equals(stand)) {
            throw neuGelesen();
        }
    }

    private static WareneingangKonflikt neuGelesen() {
        return new WareneingangKonflikt(Code.NEU_GELESEN, NEU_GELESEN);
    }

    private static void pruefe(PositionEingabe p) {
        pruefeMenge(p.lautLieferschein());
        pruefeMenge(p.angekommen());
        pruefeMangel(p.mangel(), p.angekommen());
        if (leer(p.schluessel()) && leer(p.bezeichnung())) {
            throw WareneingangZugriff.ungueltig("Bitte gib an, was angekommen ist.");
        }
        pruefeLaenge(p.bezeichnung(), MAX_TEXT, "Die Bezeichnung");
        pruefeLaenge(p.bemerkung(), MAX_TEXT, "Die Bemerkung");
        pruefeLaenge(p.einheit(), MAX_EINHEIT, "Die Einheit");
    }

    static void pruefeMangel(WareneingangMangel mangel, BigDecimal angekommen) {
        if (mangel == WareneingangMangel.MENGE_FALSCH && angekommen == null) {
            throw WareneingangZugriff.ungueltig("Bitte gib an, wie viel angekommen ist.");
        }
    }

    static void pruefeMenge(BigDecimal menge) {
        if (menge == null) {
            return;
        }
        if (menge.signum() < 0) {
            throw WareneingangZugriff.ungueltig("Eine Menge darf nicht negativ sein.");
        }
        if (Math.abs((long) menge.scale()) > MAX_STELLEN || menge.precision() > MAX_STELLEN
                || menge.compareTo(MAX_MENGE) > 0) {
            throw WareneingangZugriff.ungueltig("Die Menge ist zu groß oder zu genau.");
        }
    }

    static void pruefeLaenge(String text, int max, String was) {
        if (text != null && text.length() > max) {
            throw WareneingangZugriff.ungueltig(was + " ist zu lang (höchstens " + max + " Zeichen).");
        }
    }

    /** Eine Zeile je Position des Vergleichs, dahinter die ergänzten. */
    static List<WareneingangPosition> aus(List<Position> verglichen, List<PositionEingabe> eingaben) {
        Map<String, Integer> stellen = new HashMap<>();
        for (int i = 0; i < eingaben.size(); i++) {
            String schluessel = eingaben.get(i).schluessel();
            if (!leer(schluessel) && stellen.put(schluessel, i) != null) {
                throw WareneingangZugriff.ungueltig("Eine Position kommt doppelt vor. Bitte öffne die Lieferung neu.");
            }
        }
        List<WareneingangPosition> ergebnis = new ArrayList<>();
        for (Position position : verglichen) {
            Integer stelle = stellen.remove(position.schluessel());
            WareneingangPosition kopie = kopie(position);
            if (stelle != null) {
                uebernimm(eingaben.get(stelle), stelle, kopie);
            }
            ergebnis.add(mitAngekommen(kopie));
        }
        if (!stellen.isEmpty()) {
            throw neuGelesen();
        }
        for (int i = 0; i < eingaben.size(); i++) {
            if (leer(eingaben.get(i).schluessel())) {
                WareneingangPosition neu = new WareneingangPosition();
                uebernimm(eingaben.get(i), i, neu);
                ergebnis.add(mitAngekommen(neu));
            }
        }
        return ergebnis;
    }

    private static WareneingangPosition kopie(Position p) {
        WareneingangPosition k = new WareneingangPosition();
        k.setBezeichnung(p.bezeichnung());
        k.setArtikelnummer(p.artikelnummer());
        k.setWerkstoff(p.werkstoff());
        k.setAbmessung(p.abmessung());
        k.setCharge(p.charge());
        k.setEinheit(p.einheit());
        k.setBestellt(p.bestellt());
        k.setBestelltEinheit(p.bestelltEinheit());
        k.setLautLieferschein(p.lautLieferschein());
        k.setSchonGeliefert(p.schonGeliefert());
        k.setHinweis(p.hinweis());
        return k;
    }

    private static void uebernimm(PositionEingabe eingabe, int stelle, WareneingangPosition ziel) {
        ziel.setEingabeIndex(stelle);
        if (!leer(eingabe.bezeichnung())) {
            ziel.setBezeichnung(eingabe.bezeichnung().strip());
        }
        if (!leer(eingabe.einheit())) {
            ziel.setEinheit(eingabe.einheit().strip());
        }
        if (eingabe.lautLieferschein() != null) {
            ziel.setLautLieferschein(gerundet(eingabe.lautLieferschein()));
        }
        ziel.setAngekommen(gerundet(eingabe.angekommen()));
        ziel.setMangel(eingabe.mangel());
        ziel.setBemerkung(leer(eingabe.bemerkung()) ? null : eingabe.bemerkung().strip());
    }

    private static WareneingangPosition mitAngekommen(WareneingangPosition p) {
        if (p.getAngekommen() == null) {
            boolean nichtGeliefert = p.getHinweis() == WareneingangHinweis.FEHLT_AUF_LIEFERSCHEIN
                    && p.getLautLieferschein() == null;
            p.setAngekommen(nichtGeliefert ? BigDecimal.ZERO : p.getLautLieferschein());
        }
        return p;
    }

    static BigDecimal gerundet(BigDecimal menge) {
        return menge == null ? null : menge.setScale(3, RoundingMode.HALF_UP);
    }

    static boolean leer(String text) {
        return text == null || text.isBlank();
    }
}
