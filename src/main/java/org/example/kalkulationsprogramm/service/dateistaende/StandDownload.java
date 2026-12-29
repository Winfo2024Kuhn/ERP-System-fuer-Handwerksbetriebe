package org.example.kalkulationsprogramm.service.dateistaende;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.time.Clock;
import java.time.format.DateTimeFormatter;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.DateiStand;
import org.example.kalkulationsprogramm.repository.DateiStandRepository;
import org.example.kalkulationsprogramm.service.dateistaende.Planungsdokumente.Planungsdokument;
import org.example.kalkulationsprogramm.service.mail.VersandAnhang;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

/** Öffnet einen früheren Stand zum Herunterladen; einen beschädigten liefert es nicht aus. */
@Service
@RequiredArgsConstructor
public class StandDownload {

    private static final DateTimeFormatter ZEIT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH-mm");

    /** Geöffneter Stand; der Aufrufer schließt den Datenstrom. */
    public record Datei(String name, long groesse, InputStream inhalt) implements Closeable {
        @Override
        public void close() throws IOException {
            inhalt.close();
        }
    }

    private final Planungsdokumente planungsdokumente;
    private final StandDatei standDatei;
    private final DateiStandRepository staende;
    private final Clock clock;

    public Datei oeffne(String dateiname, Long standId) {
        Planungsdokument dokument = planungsdokumente.finde(dateiname);
        DateiStand stand = staende.findStand(standId, dokument.dateiname()).orElseThrow(StaendeFehler::standUnbekannt);
        Optional<InputStream> inhalt = standDatei.oeffneHeile(dokument.dateiname(), stand);
        // Erst öffnen, dann nachsehen: Wurde der Stand gerade verdrängt, könnte auf seinem Platz ein anderer liegen.
        if (staende.zaehle(standId) == 0) {
            inhalt.ifPresent(StandDatei::schliesse);
            throw StaendeFehler.standUnbekannt();
        }
        return new Datei(name(dokument, stand), stand.getDateigroesse(),
                inhalt.orElseThrow(StaendeFehler::standBeschaedigt));
    }

    private String name(Planungsdokument dokument, DateiStand stand) {
        String original = VersandAnhang.sichererName(dokument.originalname(), "Datei");
        int punkt = original.lastIndexOf('.');
        return (punkt > 0 ? original.substring(0, punkt) : original)
                + " (Stand " + ZEIT.format(StaendeAnzeige.ortszeit(stand.getGeaendertAm(), clock)) + ")."
                + Dateiart.endung(dokument.dateiname());
    }
}
