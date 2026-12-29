package org.example.kalkulationsprogramm.service.dateistaende;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Dateien der Stände unter {@code ${file.upload-dir}/staende/<gespeicherter Dateiname>/<Platz>.<Endung>}. Höchstens
 * fünf der sechs Plätze sind belegt, der sechste nimmt den neuen Stand auf, bevor der älteste verschwindet. Wegen der
 * festen Plätze wächst auch die tägliche Sicherung nicht, die nie etwas löscht.
 */
@Component
class StaendeAblage {

    static final int PLAETZE = 6;
    private static final String ZWISCHENDATEI = "neu.tmp";

    private final Path basis;

    StaendeAblage(@Value("${file.upload-dir}") String uploadDir) {
        this.basis = Path.of(uploadDir, "staende").toAbsolutePath().normalize();
    }

    /** Ordner der Stände einer Datei, bei Bedarf angelegt. */
    Path ordner(String dateiname) throws IOException {
        return Files.createDirectories(PfadPruefung.in(basis, dateiname));
    }

    /** Hier entsteht ein neuer Stand, bevor er mit {@link #uebernimm} auf seinen Platz kommt. */
    Path zwischendatei(String dateiname) throws IOException {
        return ordner(dateiname).resolve(ZWISCHENDATEI);
    }

    Path platz(String dateiname, int platz) {
        return PfadPruefung.in(basis, dateiname).resolve(platz + "." + Dateiart.endung(dateiname));
    }

    /** Übernimmt die Zwischendatei auf einen laut Datenbank freien Platz; was dort noch liegt, ist Abfall. */
    void uebernimm(Path zwischendatei, String dateiname, int platz) throws IOException {
        Files.move(zwischendatei, platz(dateiname, platz), StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING);
    }

    /** Dateinamen, zu denen es einen Ordner gibt; was nicht nach einer Planungsdatei aussieht, bleibt außen vor. */
    List<String> dateinamen() throws IOException {
        if (!Files.isDirectory(basis, LinkOption.NOFOLLOW_LINKS)) {
            return List.of();
        }
        try (Stream<Path> ordner = Files.list(basis)) {
            return ordner.filter(o -> Files.isDirectory(o, LinkOption.NOFOLLOW_LINKS))
                    .map(o -> o.getFileName().toString()).filter(Dateiart::hatStaende).toList();
        }
    }

    /** Löscht alles außer den belegten Plätzen, ohne belegten Platz auch den Ordner. */
    void raeumeAuf(String dateiname, Set<Integer> belegt) throws IOException {
        Path ordner = PfadPruefung.in(basis, dateiname);
        for (int platz = 1; platz <= PLAETZE; platz++) {
            if (!belegt.contains(platz)) {
                Files.deleteIfExists(platz(dateiname, platz));
            }
        }
        Files.deleteIfExists(ordner.resolve(ZWISCHENDATEI));
        if (belegt.isEmpty()) {
            Files.deleteIfExists(ordner);
        }
    }
}
