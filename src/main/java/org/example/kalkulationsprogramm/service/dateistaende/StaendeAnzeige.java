package org.example.kalkulationsprogramm.service.dateistaende;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.DateiStaende;
import org.example.kalkulationsprogramm.domain.DateiStand;
import org.example.kalkulationsprogramm.dto.dateistaende.DateiStaendeDto;
import org.example.kalkulationsprogramm.dto.dateistaende.DateiStandDto;
import org.example.kalkulationsprogramm.repository.DateiStaendeRepository;
import org.example.kalkulationsprogramm.repository.DateiStandRepository;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

/** Baut die Antwort zu einer Datei. Liest von der Datei nur Größe und Änderungszeit, nie den Inhalt. */
@Service
@RequiredArgsConstructor
public class StaendeAnzeige {

    private final Planungsdokumente planungsdokumente;
    private final Planungsordner planungsordner;
    private final DateiStaendeRepository koepfe;
    private final DateiStandRepository staende;
    private final Clock clock;

    public DateiStaendeDto zeige(String dateiname) {
        String name = planungsdokumente.finde(dateiname).dateiname();
        Optional<Dateizustand> datei = lies(name);
        Optional<DateiStaende> kopf = koepfe.findByDateiname(name).filter(DateiStaende::isAktiv);
        boolean unveraendert = kopf.isPresent() && datei.isPresent() && datei.get().istGeprueft(kopf.get());

        List<DateiStandDto> eintraege = new ArrayList<>();
        for (DateiStand stand : kopf.map(k -> staende.findByDateiStaendeIdOrderByIdDesc(k.getId()))
                .orElse(List.of())) {
            boolean aktuell = unveraendert && eintraege.isEmpty();
            eintraege.add(new DateiStandDto(stand.getId(), ortszeit(stand.getGeaendertAm(), clock),
                    stand.getDateigroesse(), aktuell, stand.getAnlass()));
        }
        Long groesse = datei.map(Dateizustand::groesse).orElse(null);
        return new DateiStaendeDto(kopf.isPresent(), StandSicherung.MAX_STAENDE, groesse,
                groesse == null ? null : groesse * StandSicherung.MAX_STAENDE,
                eintraege.stream().mapToLong(DateiStandDto::dateigroesse).sum(), eintraege,
                kopf.map(DateiStaende::getLetzterFehler).orElse(null));
    }

    private Optional<Dateizustand> lies(String name) {
        try {
            return Dateizustand.lies(planungsordner.datei(name));
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    /** Die Uhr des Programms läuft in deutscher Zeit, der Container meist in UTC. */
    static LocalDateTime ortszeit(Instant zeit, Clock clock) {
        return LocalDateTime.ofInstant(zeit, clock.getZone()).truncatedTo(ChronoUnit.SECONDS);
    }
}
