package org.example.kalkulationsprogramm.service.dateistaende;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.DateiStaende;

/** Größe und Änderungszeit einer Datei. Die Zeit ist auf Mikrosekunden gekürzt, genauer speichert die Datenbank nicht. */
record Dateizustand(long groesse, Instant geaendertAm) {

    /** Leer, wenn dort keine normale Datei liegt; symbolischen Links wird nicht gefolgt. */
    static Optional<Dateizustand> lies(Path datei) throws IOException {
        try {
            BasicFileAttributes attribute = Files.readAttributes(datei, BasicFileAttributes.class,
                    LinkOption.NOFOLLOW_LINKS);
            return attribute.isRegularFile()
                    ? Optional.of(new Dateizustand(attribute.size(),
                            attribute.lastModifiedTime().toInstant().truncatedTo(ChronoUnit.MICROS)))
                    : Optional.empty();
        } catch (NoSuchFileException e) {
            return Optional.empty();
        }
    }

    /** Entsprach der Inhalt bei genau diesem Zustand schon dem neuesten Stand? */
    boolean istGeprueft(DateiStaende kopf) {
        return istGleich(kopf.getGeprueftGroesse(), kopf.getGeprueftGeaendertAm());
    }

    boolean istGleich(Long andereGroesse, Instant andereZeit) {
        return andereGroesse != null && andereGroesse == groesse && geaendertAm.equals(andereZeit);
    }

    /** Dieser Zustand steckt jetzt im neuesten Stand; ein früherer Fehler ist damit erledigt. */
    void merkeIn(DateiStaende kopf) {
        kopf.setLetzterFehler(null);
        kopf.setGeprueftGroesse(groesse);
        kopf.setGeprueftGeaendertAm(geaendertAm);
    }
}
