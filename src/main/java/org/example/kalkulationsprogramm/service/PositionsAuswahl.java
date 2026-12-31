package org.example.kalkulationsprogramm.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.LieferantDokumentPosition;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentPositionenDto.PositionsZiel;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentPositionenDto.Teilmenge;
import org.example.kalkulationsprogramm.service.PositionsAufteilung.Teil;
import org.example.kalkulationsprogramm.service.PositionsAufteilung.Ziel;

/**
 * Was der Nutzer im Dialog „Nach Positionen aufteilen“ gewählt hat, geprüft gegen die Positionen des Belegs.
 *
 * @param ziele   Ziele je Warenposition, bei mehreren mit ihrer Menge
 * @param bezuege neuer Bezug je Nebenkosten-/Rabattzeile; fehlt eine Zeile, gilt der gespeicherte
 */
record PositionsAuswahl(Map<Long, List<Teil>> ziele, Map<Long, Set<Long>> bezuege) {

    /** Wie viele Nachkommastellen die Datenbank bei Mengen hat. */
    private static final int NACHKOMMASTELLEN = 3;

    /** @throws IllegalArgumentException bei fremden Positionen, Doppelzielen, falschen Bezügen oder Teilmengen */
    static PositionsAuswahl aus(List<LieferantDokumentPosition> positionen, List<PositionsZiel> zuordnung) {
        PositionsAuswahl auswahl = new PositionsAuswahl(new HashMap<>(), new HashMap<>());
        if (zuordnung == null) {
            return auswahl;
        }
        Map<Long, LieferantDokumentPosition> nachId = new HashMap<>();
        positionen.forEach(p -> nachId.put(p.getId(), p));
        for (PositionsZiel z : zuordnung) {
            LieferantDokumentPosition position = z == null ? null : nachId.get(z.positionId());
            if (position == null) {
                throw new IllegalArgumentException("Position gehört nicht zu diesem Dokument");
            }
            if (z.bezugPositionIds() != null) {
                auswahl.bezuege.put(position.getId(), pruefeBezug(position, z.bezugPositionIds(), nachId));
            }
            List<Teil> teile = teile(position, z);
            if (!teile.isEmpty()) {
                auswahl.ziele.put(position.getId(), teile);
            }
        }
        return auswahl;
    }

    private static List<Teil> teile(LieferantDokumentPosition position, PositionsZiel z) {
        boolean einZiel = z.projektId() != null || z.kostenstelleId() != null;
        if (z.istGeteilt()) {
            pruefe(!einZiel, "Eine Position hat entweder ein Ziel oder Teilmengen.");
            return teilmengen(position, z.aufteilung());
        }
        if (!einZiel) {
            return List.of();
        }
        Ziel ziel = new Ziel(z.projektId(), z.kostenstelleId());
        pruefe(ziel.gueltig(), "Eine Position gehört entweder zu einem Projekt oder zu einer Kostenstelle");
        return List.of(new Teil(ziel, position.getMenge()));
    }

    private static List<Teil> teilmengen(LieferantDokumentPosition position, List<Teilmenge> aufteilung) {
        pruefe(position.istWare(), "Nur Warenpositionen lassen sich nach Menge teilen.");
        // Eine Gutschrift nennt ihre Mengen oft mit Minus, der Dialog zeigt sie ohne.
        BigDecimal menge = position.getMenge() == null ? BigDecimal.ZERO : position.getMenge().abs();
        pruefe(menge.signum() > 0, "Diese Position hat keine Menge und lässt sich nicht teilen.");
        List<Teil> teile = new ArrayList<>();
        Set<Ziel> gesehen = new HashSet<>();
        BigDecimal summe = BigDecimal.ZERO;
        for (Teilmenge t : aufteilung) {
            Ziel ziel = new Ziel(t.projektId(), t.kostenstelleId());
            pruefe(ziel.gueltig(), "Eine Teilmenge gehört entweder zu einem Projekt oder zu einer Kostenstelle.");
            pruefe(gesehen.add(ziel),
                    "Jedes Projekt und jede Kostenstelle darf bei einer Position nur einmal vorkommen.");
            pruefe(t.menge() != null && t.menge().signum() > 0, "Jede Teilmenge muss größer als 0 sein.");
            pruefe(t.menge().stripTrailingZeros().scale() <= NACHKOMMASTELLEN,
                    "Eine Teilmenge darf höchstens drei Nachkommastellen haben.");
            teile.add(new Teil(ziel, t.menge()));
            summe = summe.add(t.menge());
        }
        pruefe(summe.compareTo(menge) == 0,
                "Die Teilmengen müssen zusammen " + mengenText(menge, position.getMengeneinheit()) + " ergeben.");
        return teile;
    }

    private static String mengenText(BigDecimal menge, String einheit) {
        String zahl = menge.stripTrailingZeros().toPlainString().replace('.', ',');
        return einheit == null || einheit.isBlank() ? zahl : zahl + " " + einheit.strip();
    }

    private static Set<Long> pruefeBezug(LieferantDokumentPosition position, List<Long> bezug,
            Map<Long, LieferantDokumentPosition> nachId) {
        if (bezug.isEmpty()) {
            return Set.of();
        }
        pruefe(!position.istWare(), "Nur Nebenkosten und Rabatte können zu einzelnen Positionen gehören.");
        pruefe(bezug.stream().allMatch(id -> nachId.containsKey(id) && nachId.get(id).istWare()),
                "Ein Zuschlag kann nur zu Warenpositionen dieses Belegs gehören.");
        return new LinkedHashSet<>(bezug);
    }

    private static void pruefe(boolean gilt, String meldung) {
        if (!gilt) {
            throw new IllegalArgumentException(meldung);
        }
    }
}
