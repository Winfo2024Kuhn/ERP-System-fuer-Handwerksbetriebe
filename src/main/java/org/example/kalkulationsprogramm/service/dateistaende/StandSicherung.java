package org.example.kalkulationsprogramm.service.dateistaende;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.example.kalkulationsprogramm.domain.DateiStaende;
import org.example.kalkulationsprogramm.domain.DateiStaendeFehler;
import org.example.kalkulationsprogramm.domain.DateiStand;
import org.example.kalkulationsprogramm.domain.DateiStandAnlass;
import org.example.kalkulationsprogramm.repository.DateiStandRepository;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Hebt einen Stand auf. Läuft immer in der Transaktion des Aufrufers und unter dessen {@link StaendeSperre}. Die Datei
 * des verdrängten Standes bleibt hier liegen: Bei einem Rollback gilt sie wieder. Weg kommt sie nach dem Commit
 * ({@link StaendeVerwaltung#raeumeAuf}).
 */
@Slf4j
@Component
@RequiredArgsConstructor
class StandSicherung {

    static final int MAX_STAENDE = 5;

    /** Ausgang einer Sicherung; bei den Fehlern ist nichts gespeichert. */
    enum Ergebnis {
        GESICHERT(null),
        UNVERAENDERT(null),
        DATEI_FEHLT(StaendeFehler::dateiFehlt),
        GERADE_GEAENDERT(StaendeFehler::geradeGeaendert),
        KEIN_PLATZ(StaendeFehler::keinPlatz),
        NICHT_LESBAR(StaendeFehler::nichtLesbar);

        private final Supplier<ResponseStatusException> fehler;

        Ergebnis(Supplier<ResponseStatusException> fehler) {
            this.fehler = fehler;
        }

        /** Bricht mit der Meldung für den Nutzer ab, wenn der Inhalt jetzt in keinem Stand steckt. */
        void sonstFehler() {
            if (fehler != null) {
                throw fehler.get();
            }
        }
    }

    private final Planungsordner planungsordner;
    private final StaendeAblage ablage;
    private final PlattenPlatz plattenPlatz;
    private final DateiKopie dateiKopie;
    private final StandDatei standDatei;
    private final DateiStandRepository staende;

    /**
     * Sichert den aktuellen Inhalt der Datei, wenn er sich vom neuesten Stand unterscheidet. Ist der Inhalt gleich,
     * die Datei dieses Standes aber fehlt oder kaputt, wird sie ersetzt. Zu wenig Platz wird am Kopfsatz vermerkt;
     * damit der Vermerk bleibt, darf der Aufrufer dafür nicht zurückrollen.
     *
     * @param geschuetzterStand dieser Stand wird nicht verdrängt, auch wenn er der älteste ist; sonst {@code null}
     */
    Ergebnis sichere(DateiStaende kopf, DateiStandAnlass anlass, Long geschuetzterStand) {
        Path datei = planungsordner.datei(kopf.getDateiname());
        try {
            Optional<Dateizustand> vorher = Dateizustand.lies(datei);
            if (vorher.isEmpty()) {
                return Ergebnis.DATEI_FEHLT;
            }
            if (!plattenPlatz.reichtFuer(ablage.ordner(kopf.getDateiname()), vorher.get().groesse())) {
                log.warn("Kein neuer Stand zu Datei-Stände {}: zu wenig Platz auf der Platte", kopf.getId());
                kopf.setLetzterFehler(DateiStaendeFehler.KEIN_PLATZ);
                return Ergebnis.KEIN_PLATZ;
            }
            return kopiereUndLege(kopf, datei, vorher.get(), anlass, geschuetzterStand);
        } catch (NoSuchFileException e) {
            return Ergebnis.GERADE_GEAENDERT; // Excel ersetzt die Datei beim Speichern
        } catch (IOException e) {
            // Nur die Fehlerart: Der Text der Ausnahme enthält den Dateinamen.
            log.warn("Kein neuer Stand zu Datei-Stände {}: {}", kopf.getId(), e.getClass().getSimpleName());
            return Ergebnis.NICHT_LESBAR;
        }
    }

    private Ergebnis kopiereUndLege(DateiStaende kopf, Path datei, Dateizustand vorher, DateiStandAnlass anlass,
            Long geschuetzterStand) throws IOException {
        Path kopie = ablage.zwischendatei(kopf.getDateiname());
        try {
            String pruefsumme = dateiKopie.kopiere(datei, kopie);
            if (!Optional.of(vorher).equals(Dateizustand.lies(datei))) {
                return Ergebnis.GERADE_GEAENDERT;
            }
            List<DateiStand> vorhanden = staende.findByDateiStaendeIdOrderByIdDesc(kopf.getId());
            if (!vorhanden.isEmpty() && vorhanden.getFirst().getPruefsumme().equals(pruefsumme)) {
                if (!standDatei.istHeil(kopf.getDateiname(), vorhanden.getFirst())) {
                    ablage.uebernimm(kopie, kopf.getDateiname(), vorhanden.getFirst().getPlatz());
                }
                vorher.merkeIn(kopf);
                return Ergebnis.UNVERAENDERT;
            }
            lege(kopf, kopie, pruefsumme, vorher, anlass, geschuetzterStand);
            return Ergebnis.GESICHERT;
        } finally {
            Files.deleteIfExists(kopie);
        }
    }

    /** Bringt die fertige Kopie auf den freien Platz und trägt sie als neuesten Stand ein; der älteste fällt weg. */
    void lege(DateiStaende kopf, Path kopie, String pruefsumme, Dateizustand zustand, DateiStandAnlass anlass,
            Long geschuetzterStand) throws IOException {
        List<DateiStand> vorhanden = staende.findByDateiStaendeIdOrderByIdDesc(kopf.getId());
        int platz = freierPlatz(vorhanden);
        ablage.uebernimm(kopie, kopf.getDateiname(), platz);

        DateiStand neu = new DateiStand();
        neu.setDateiStaende(kopf);
        neu.setPlatz(platz);
        neu.setPruefsumme(pruefsumme);
        neu.setDateigroesse(zustand.groesse());
        neu.setGeaendertAm(zustand.geaendertAm());
        neu.setAnlass(anlass);
        staende.save(neu);
        if (vorhanden.size() >= MAX_STAENDE) {
            vorhanden.reversed().stream().filter(s -> !s.getId().equals(geschuetzterStand)).findFirst()
                    .ifPresent(staende::delete);
        }
        zustand.merkeIn(kopf);
        staende.flush();
    }

    private static int freierPlatz(List<DateiStand> vorhanden) {
        Set<Integer> belegt = vorhanden.stream().map(DateiStand::getPlatz).collect(Collectors.toSet());
        return IntStream.rangeClosed(1, StaendeAblage.PLAETZE).filter(p -> !belegt.contains(p)).findFirst()
                .orElseThrow(() -> new IllegalStateException("Kein freier Platz für einen neuen Stand"));
    }
}
