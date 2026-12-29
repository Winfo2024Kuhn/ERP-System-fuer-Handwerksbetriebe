package org.example.kalkulationsprogramm.service.dateistaende;

import java.nio.file.Path;

/** Setzt einen Dateinamen in einen Ordner ein und lässt nichts zu, was aus dem Ordner herausführt. */
final class PfadPruefung {

    private PfadPruefung() {
    }

    static Path in(Path ordner, String name) {
        Path ziel = ordner.resolve(name).normalize();
        if (!ziel.startsWith(ordner) || !ordner.equals(ziel.getParent())) {
            throw new IllegalArgumentException("Ungültiger Dateiname");
        }
        return ziel;
    }
}
