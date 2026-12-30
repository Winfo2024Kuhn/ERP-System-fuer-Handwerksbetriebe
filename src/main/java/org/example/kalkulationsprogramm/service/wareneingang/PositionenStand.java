package org.example.kalkulationsprogramm.service.wareneingang;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import org.example.kalkulationsprogramm.dto.WareneingangDto.Position;
import org.example.kalkulationsprogramm.util.Pruefwert;

/**
 * Prüfwert über die gezeigten Positionen. Das Handy schickt ihn mit der Kontrolle zurück: Hat sich seitdem etwas
 * geändert, speichert niemand ungesehen „passt“. Was schon in anderen Lieferungen kam ({@code schonGeliefert} und der
 * Hinweis daraus), zählt nicht mit: Es ändert nichts an dieser Lieferung.
 */
final class PositionenStand {

    private PositionenStand() {
    }

    /** Auch ohne Positionen ein fester Wert. */
    static String von(List<Position> positionen) {
        StringBuilder text = new StringBuilder();
        positionen.stream().sorted(Comparator.comparing(Position::schluessel)).forEach(p -> {
            haengeAn(text, p.schluessel());
            haengeAn(text, p.bezeichnung());
            haengeAn(text, p.artikelnummer());
            haengeAn(text, p.werkstoff());
            haengeAn(text, p.abmessung());
            haengeAn(text, p.charge());
            haengeAn(text, p.einheit());
            haengeAn(text, zahl(p.bestellt()));
            haengeAn(text, p.bestelltEinheit());
            haengeAn(text, zahl(p.lautLieferschein()));
        });
        return Pruefwert.von(text.toString());
    }

    /** Mit Länge davor, damit „Rohr“ + „12“ nicht dasselbe ergibt wie „Rohr1“ + „2“. */
    private static void haengeAn(StringBuilder ziel, String wert) {
        if (wert == null) {
            ziel.append('-');
        } else {
            ziel.append(wert.length()).append(':').append(wert);
        }
    }

    private static String zahl(BigDecimal menge) {
        return menge == null ? null : menge.stripTrailingZeros().toPlainString();
    }
}
