package org.example.kalkulationsprogramm.service.dateistaende;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.springframework.stereotype.Component;

/** Verhindert, dass aufgehobene Stände die Platte füllen und damit das ganze Programm anhalten. */
@Component
class PlattenPlatz {

    /** So viel bleibt für Datenbank, Uploads und Protokolle immer frei. */
    static final long RESERVE = 1024L * 1024 * 1024;

    boolean reichtFuer(Path ordner, long bytes) throws IOException {
        return Files.getFileStore(ordner).getUsableSpace() - bytes >= RESERVE;
    }
}
