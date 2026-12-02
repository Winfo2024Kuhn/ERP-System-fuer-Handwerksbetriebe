package org.example.kalkulationsprogramm.service.zeitbericht;

import org.example.kalkulationsprogramm.service.zeitbericht.MitarbeiterBerichtDaten.Summen;
import org.example.kalkulationsprogramm.service.zeitbericht.MitarbeiterBerichtDaten.Tag;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.IsoFields;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * Teilt die Tage eines Berichts in Wochen (Montag bis Sonntag) und Kalendermonate. Angebrochene Abschnitte
 * am Rand des Zeitraums enthalten nur die Tage im Zeitraum; jede Summe entsteht aus denselben Tageszeilen,
 * deshalb ergeben alle Abschnitte zusammen exakt die Summen des Berichts.
 */
public final class BerichtAbschnitte {

    private BerichtAbschnitte() {
    }

    /** Summen eines Teilzeitraums mit seinen tatsächlichen Grenzen (erster und letzter Tag im Bericht). */
    public record Abschnitt(LocalDate von, LocalDate bis, Summen summen) {
    }

    public static List<Abschnitt> wochen(List<Tag> tage) {
        return gruppiere(tage, t -> List.of(t.datum().get(IsoFields.WEEK_BASED_YEAR),
                t.datum().get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)));
    }

    public static List<Abschnitt> monate(List<Tag> tage) {
        return gruppiere(tage, t -> YearMonth.from(t.datum()));
    }

    /** Die Tage liegen lückenlos und aufsteigend vor; ein neuer Schlüssel beginnt einen neuen Abschnitt. */
    private static List<Abschnitt> gruppiere(List<Tag> tage, Function<Tag, Object> schluessel) {
        List<Abschnitt> abschnitte = new ArrayList<>();
        List<Tag> aktuell = new ArrayList<>();
        Object letzter = null;
        for (Tag tag : tage) {
            Object neu = schluessel.apply(tag);
            if (!aktuell.isEmpty() && !Objects.equals(neu, letzter)) {
                abschnitte.add(abschnitt(aktuell));
                aktuell = new ArrayList<>();
            }
            aktuell.add(tag);
            letzter = neu;
        }
        if (!aktuell.isEmpty()) {
            abschnitte.add(abschnitt(aktuell));
        }
        return abschnitte;
    }

    private static Abschnitt abschnitt(List<Tag> tage) {
        return new Abschnitt(tage.get(0).datum(), tage.get(tage.size() - 1).datum(), Summen.aus(tage));
    }
}
