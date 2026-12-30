package org.example.kalkulationsprogramm.service.wareneingang;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.example.kalkulationsprogramm.dto.GespeichertePosition;
import org.example.kalkulationsprogramm.service.wareneingang.ArtikelZuordnung.Treffer;

/**
 * Welche Positionen einer Lieferung gehören zu einem Projekt? Das weiß nur die Rechnung, wenn sie nach Positionen
 * aufgeteilt ist. Reine Rechnung ohne Datenbank; ist auch nur eine Zeile unsicher, gibt es keinen Ausschnitt.
 */
final class ProjektAusschnitt {

    private ProjektAusschnitt() {
    }

    /** @param geliefert {@code false} = bestellt, stand aber nicht auf diesem Lieferschein */
    record Position(GespeichertePosition ware, boolean geliefert) {
    }

    /**
     * @param lieferung   alle Positionen der Lieferung
     * @param berechnet   Warenzeilen aller Rechnungen dieser Lieferung
     * @param desProjekts die davon, die dem Projekt zugeordnet sind
     * @return Stellen in {@code lieferung}; leer = die ganze Lieferung zeigen
     */
    static Optional<List<Integer>> stellen(List<Position> lieferung, List<GespeichertePosition> berechnet,
                                           List<GespeichertePosition> desProjekts) {
        if (desProjekts.isEmpty() || lieferung.isEmpty()) {
            return Optional.empty();
        }
        ArtikelZuordnung zuordnung = new ArtikelZuordnung(Bestellposition.aus(berechnet));
        List<Treffer> gesucht = zuordnung.ordneZu(desProjekts);
        List<Treffer> treffer = zuordnung.ordneZu(lieferung.stream().map(Position::ware).toList());
        if (!gesucht.stream().allMatch(Treffer::sicher)) {
            return Optional.empty();
        }
        Set<Bestellposition> artikel = new HashSet<>();
        gesucht.forEach(t -> artikel.add(t.artikel()));
        List<Integer> stellen = new ArrayList<>();
        for (int i = 0; i < treffer.size(); i++) {
            Treffer t = treffer.get(i);
            // Gelieferte Ware, die auf keiner Rechnung steht, könnte auch zu diesem Projekt gehören.
            if (!t.sicher() || t.artikel() == null && lieferung.get(i).geliefert()) {
                return Optional.empty();
            }
            if (artikel.contains(t.artikel())) {
                stellen.add(i);
            }
        }
        return stellen.isEmpty() || stellen.size() == lieferung.size() ? Optional.empty() : Optional.of(stellen);
    }
}
