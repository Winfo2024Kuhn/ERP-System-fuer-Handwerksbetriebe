package org.example.kalkulationsprogramm.util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Löscht Dateien zu Datensätzen erst, wenn der Datensatz wirklich weg ist oder nie entstanden ist. */
public final class DateiLoeschung {

    private static final Logger log = LoggerFactory.getLogger(DateiLoeschung.class);

    private DateiLoeschung() {
    }

    /**
     * Löscht nach dem Commit die erste vorhandene der Dateien; bei einem Rollback bleiben alle liegen. Scheitert es,
     * ist der Datensatz trotzdem weg: Dann steht nur eine Warnung im Protokoll.
     *
     * @param wozu    Datensatz mit ID für das Protokoll, nie ein Dateiname (Kundennamen)
     * @param dateien mögliche Ablageorte in der Reihenfolge der Suche
     */
    public static void ersteNachCommit(String wozu, List<Path> dateien) {
        NachCommit.ausfuehren(() -> loescheErste(wozu, dateien));
    }

    /** Eine gerade geschriebene Datei wieder löschen, falls die laufende Transaktion zurückgerollt wird. */
    public static void beiRollback(String wozu, Path datei) {
        NachCommit.beiRollback(() -> loescheErste(wozu, List.of(datei)));
    }

    private static void loescheErste(String wozu, List<Path> dateien) {
        try {
            for (Path datei : dateien) {
                if (Files.deleteIfExists(datei)) {
                    return;
                }
            }
        } catch (IOException | RuntimeException e) {
            // Nur die Fehlerart: Der Text der Ausnahme enthält den Dateinamen.
            log.warn("Datei zu {} nicht gelöscht: {}", wozu, e.getClass().getSimpleName());
        }
    }
}
