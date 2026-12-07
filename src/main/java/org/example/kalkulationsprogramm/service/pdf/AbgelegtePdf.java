package org.example.kalkulationsprogramm.service.pdf;

import java.nio.file.Path;

/**
 * Eine abgelegte PDF zum Ausliefern.
 *
 * @param pfad        geprüfter Pfad im Ablage-Ordner
 * @param anzeigeName Dateiname für {@code Content-Disposition}
 */
public record AbgelegtePdf(Path pfad, String anzeigeName) {
}
