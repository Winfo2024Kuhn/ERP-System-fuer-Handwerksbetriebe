package org.example.kalkulationsprogramm.service.dateistaende;

import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.file.LinkOption;
import java.nio.file.StandardOpenOption;
import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.DateiStand;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/** Liest einen Stand nur, wenn seine Datei noch Größe und Prüfsumme aus der Datenbank hat. */
@Component
@RequiredArgsConstructor
class StandDatei {

    private final StaendeAblage ablage;

    /**
     * Heiler Stand als Datenstrom ab dem Anfang, sonst leer. Geprüft und ausgeliefert wird dieselbe geöffnete Datei;
     * ein neuer Stand auf diesem Platz ändert daran nichts mehr. Der Aufrufer schließt den Datenstrom.
     */
    Optional<InputStream> oeffneHeile(String dateiname, DateiStand stand) {
        FileChannel datei = null;
        boolean heil = false;
        try {
            datei = FileChannel.open(ablage.platz(dateiname, stand.getPlatz()),
                    Set.of(StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS));
            heil = datei.size() == stand.getDateigroesse()
                    && DateiKopie.pruefsumme(Channels.newInputStream(datei)).equals(stand.getPruefsumme());
            return heil ? Optional.of(Channels.newInputStream(datei.position(0))) : Optional.empty();
        } catch (IOException e) {
            heil = false;
            return Optional.empty();
        } finally {
            if (!heil) {
                schliesse(datei);
            }
        }
    }

    boolean istHeil(String dateiname, DateiStand stand) {
        Optional<InputStream> inhalt = oeffneHeile(dateiname, stand);
        inhalt.ifPresent(StandDatei::schliesse);
        return inhalt.isPresent();
    }

    static void schliesse(AutoCloseable datei) {
        try {
            if (datei != null) {
                datei.close();
            }
        } catch (Exception ignoriert) {
            // Nur gelesen, es geht nichts verloren.
        }
    }
}
