package org.example.kalkulationsprogramm.service.benachrichtigung;

import java.util.Comparator;

import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungEintragDto;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.Meldungsart;

/**
 * Reihenfolge der (schon eingeordneten) Einträge in der Glocke:
 * <ol>
 * <li>dringende Aufgaben, die älteste zuerst</li>
 * <li>übrige Aufgaben, die jüngste zuerst</li>
 * <li>Termine, der nächste zuerst</li>
 * <li>übrige Neuigkeiten, die jüngste zuerst</li>
 * </ol>
 * Einträge ohne Zeitpunkt stehen am Ende ihres Blocks. Termine tragen nur den Tag als Zeitpunkt; gleiche Tage behalten
 * beim Sortieren einer Liste die Reihenfolge der Quelle, und die ist nach Uhrzeit sortiert.
 */
final class MeldungsReihenfolge {

    static final String TERMIN = "TERMIN";

    static final Comparator<BenachrichtigungEintragDto> VERGLEICH = Comparator.comparingInt(MeldungsReihenfolge::block)
            .thenComparing(e -> ohneZeitpunkt(e.timestamp()))
            .thenComparing(MeldungsReihenfolge::nachZeitpunkt);

    private MeldungsReihenfolge() {
    }

    private static int block(BenachrichtigungEintragDto e) {
        if (e.art() == Meldungsart.ZU_TUN) {
            return e.dringend() ? 1 : 2;
        }
        return TERMIN.equals(e.type()) ? 3 : 4;
    }

    private static int nachZeitpunkt(BenachrichtigungEintragDto a, BenachrichtigungEintragDto b) {
        if (ohneZeitpunkt(a.timestamp())) {
            return 0;
        }
        boolean aufsteigend = block(a) % 2 == 1;
        return aufsteigend ? a.timestamp().compareTo(b.timestamp()) : b.timestamp().compareTo(a.timestamp());
    }

    private static boolean ohneZeitpunkt(String zeitpunkt) {
        return zeitpunkt == null || zeitpunkt.isBlank();
    }
}
