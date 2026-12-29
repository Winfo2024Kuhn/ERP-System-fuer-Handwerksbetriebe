package org.example.kalkulationsprogramm.service.dateistaende;

import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Optional;

import org.example.kalkulationsprogramm.service.SystemSettingsService;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/** Der freigegebene Datei-Ordner, in dem Excel-, HiCAD- und Tenado-Dateien bearbeitet werden. */
@Component
@RequiredArgsConstructor
class Planungsordner {

    private final SystemSettingsService einstellungen;

    /** Bei jedem Aufruf aus den Einstellungen; wer viele Dateien prüft, fragt einmal und nutzt {@link #datei}. */
    Path pfad() {
        return Path.of(einstellungen.getDateiOrdnerPfad()).toAbsolutePath().normalize();
    }

    Path datei(String dateiname) {
        return datei(pfad(), dateiname);
    }

    static Path datei(Path ordner, String dateiname) {
        return PfadPruefung.in(ordner, dateiname);
    }

    /**
     * Programm, in dem eine Excel-Datei gerade geöffnet ist: Excel legt daneben {@code ~$<Dateiname>} ab, LibreOffice
     * {@code .~lock.<Dateiname>#}. HiCAD und Tenado hinterlassen nichts.
     */
    static Optional<String> geoeffnetIn(Path datei) {
        String name = datei.getFileName().toString();
        if (!Dateiart.istExcel(name)) {
            return Optional.empty();
        }
        if (liegtDaneben(datei, "~$" + name)) {
            return Optional.of("Excel");
        }
        return liegtDaneben(datei, ".~lock." + name + "#") ? Optional.of("LibreOffice") : Optional.empty();
    }

    private static boolean liegtDaneben(Path datei, String name) {
        return Files.exists(datei.resolveSibling(name), LinkOption.NOFOLLOW_LINKS);
    }

    /** Zwischendatei beim Wiederherstellen; der feste Name lässt nach einem Absturz höchstens eine Datei übrig. */
    static Path zwischendatei(Path datei) {
        return datei.resolveSibling("." + datei.getFileName() + ".erp-tmp");
    }
}
