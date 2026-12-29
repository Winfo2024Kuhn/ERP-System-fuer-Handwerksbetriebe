package org.example.kalkulationsprogramm.service.dateistaende;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.DateiStaendeFehler;
import org.example.kalkulationsprogramm.repository.DateiStaendeRepository;
import org.example.kalkulationsprogramm.repository.DateiStaendeRepository.Eingeschaltet;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Bemerkt Änderungen im freigegebenen Ordner, die am Programm vorbei passieren, und sichert sie, sobald die Datei zehn
 * Minuten Ruhe hatte. Gemessen wird, wie lange Größe und Änderungszeit <b>hier</b> gleich geblieben sind: Die
 * Änderungszeit allein taugt nicht, weil PCs eine alte Zeit mitschicken können. Nach einem Neustart beginnt das Warten
 * von vorn.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class StaendePruefung {

    static final Duration RUHE = Duration.ofMinutes(10);
    private static final int SEITE = 200;

    private record Beobachtung(Dateizustand zustand, Instant seit) {
    }

    private final Planungsordner planungsordner;
    private final StaendeVerwaltung verwaltung;
    private final DateiStaendeRepository koepfe;
    private final Clock clock;

    /** Geänderte, noch nicht gesicherte Dateien nach der ID ihres Kopfsatzes; nur der eine Zeitgeber greift zu. */
    private final Map<Long, Beobachtung> beobachtet = new HashMap<>();

    /** Dateien, die sich beim letzten Versuch nicht lesen ließen. Erst beim zweiten Mal in Folge ist es ein Fehler. */
    private final Set<Long> unlesbar = new HashSet<>();

    @Scheduled(fixedDelay = 120_000, initialDelay = 90_000)
    void pruefe() {
        Path ordner = planungsordner.pfad();
        Set<Long> gesehen = new HashSet<>();
        long nachId = 0;
        List<Eingeschaltet> seite;
        do {
            seite = koepfe.findEingeschalteteNach(nachId, Limit.of(SEITE));
            for (Eingeschaltet eintrag : seite) {
                gesehen.add(eintrag.id());
                nachId = eintrag.id();
                try {
                    pruefe(eintrag, Planungsordner.datei(ordner, eintrag.dateiname()));
                } catch (RuntimeException e) {
                    // Nur die Fehlerart: Der Text kann den Dateinamen enthalten.
                    log.warn("Datei-Stände {} nicht geprüft: {}", eintrag.id(), e.getClass().getSimpleName());
                }
            }
        } while (seite.size() == SEITE);
        beobachtet.keySet().retainAll(gesehen);
        unlesbar.retainAll(gesehen);
    }

    private void pruefe(Eingeschaltet eintrag, Path datei) {
        Optional<Dateizustand> gelesen;
        try {
            gelesen = Dateizustand.lies(datei);
        } catch (IOException e) {
            meldeUnlesbar(eintrag, datei);
            return;
        }
        if (gelesen.isEmpty() || gelesen.get().istGleich(eintrag.geprueftGroesse(), eintrag.geprueftGeaendertAm())) {
            beobachtet.remove(eintrag.id());
            unlesbar.remove(eintrag.id());
            if (gelesen.isPresent() && eintrag.letzterFehler() != null) {
                verwaltung.merkeFehler(eintrag.dateiname(), null); // Die alte Datei liegt wieder da
            }
            return;
        }
        Dateizustand zustand = gelesen.get();
        Beobachtung bisher = beobachtet.get(eintrag.id());
        if (bisher == null || !bisher.zustand().equals(zustand)) {
            beobachtet.put(eintrag.id(), new Beobachtung(zustand, clock.instant()));
        } else if (Duration.between(bisher.seit(), clock.instant()).compareTo(RUHE) >= 0) {
            // Klappt es nicht, beginnt das Warten neu; das hält auch die Warnungen im Protokoll selten.
            beobachtet.remove(eintrag.id());
            if (verwaltung.sichereAenderung(eintrag.dateiname()) == StandSicherung.Ergebnis.NICHT_LESBAR) {
                meldeUnlesbar(eintrag, datei);
            } else {
                unlesbar.remove(eintrag.id());
            }
        }
    }

    /** Eine kurz gesperrte oder gerade geöffnete Datei ist kein Fehler, von dem der Nutzer wissen muss. */
    private void meldeUnlesbar(Eingeschaltet eintrag, Path datei) {
        if (Planungsordner.geoeffnetIn(datei).isPresent()) {
            unlesbar.remove(eintrag.id());
        } else if (!unlesbar.add(eintrag.id()) && eintrag.letzterFehler() != DateiStaendeFehler.NICHT_LESBAR) {
            verwaltung.merkeFehler(eintrag.dateiname(), DateiStaendeFehler.NICHT_LESBAR);
        }
    }
}
