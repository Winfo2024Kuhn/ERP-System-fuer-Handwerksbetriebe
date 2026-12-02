package org.example.kalkulationsprogramm.service.zeitbericht;

import java.time.LocalDate;
import java.util.List;

/**
 * Ergebnis eines Mitarbeiter-Berichts für mehrere Mitarbeiter.
 *
 * @param von   gewählter Beginn
 * @param bis   effektives Ende: das gewählte Ende, höchstens aber gestern
 * @param daten ein Bericht je Mitarbeiter in der Reihenfolge der Auswahl
 */
public record MitarbeiterBerichte(LocalDate von, LocalDate bis, List<MitarbeiterBerichtDaten> daten) {

    public MitarbeiterBerichte {
        daten = List.copyOf(daten);
    }

    /** Dateiname mit dem effektiven Ende, z. B. {@code Zeitbericht_2026-01-01_bis_2026-11-30.pdf}. */
    public String dateiname() {
        return "Zeitbericht_%s_bis_%s.pdf".formatted(von, bis);
    }
}
