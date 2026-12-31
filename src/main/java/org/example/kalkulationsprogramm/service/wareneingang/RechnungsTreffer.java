package org.example.kalkulationsprogramm.service.wareneingang;

import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.dto.GespeichertePosition;

/**
 * Sucht zu Positionen eines Lieferscheins die Position auf der Rechnung, mit denselben Regeln wie der Wareneingang
 * ({@link ArtikelZuordnung}). Anders als dort werden gleiche Zeilen nicht zusammengefasst: Sie können zu verschiedenen
 * Projekten gehören, dann ist der Treffer unsicher.
 */
public final class RechnungsTreffer {

    private RechnungsTreffer() {
    }

    /** Je Position des Lieferscheins die Rechnungsposition, leer, wenn keine sicher passt. */
    public static List<Optional<GespeichertePosition>> sichere(List<GespeichertePosition> lieferschein,
                                                              List<GespeichertePosition> rechnung) {
        return new ArtikelZuordnung(rechnung.stream().map(Bestellposition::einzeln).toList()).ordneZu(lieferschein)
                .stream().map(t -> t.sicher() && t.artikel() != null ? Optional.of(t.artikel().zeile())
                        : Optional.<GespeichertePosition>empty()).toList();
    }
}
