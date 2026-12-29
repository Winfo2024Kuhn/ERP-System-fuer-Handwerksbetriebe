package org.example.kalkulationsprogramm.service.scan;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.dto.ScanDto;
import org.example.kalkulationsprogramm.repository.LieferantName;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.springframework.stereotype.Component;

/** Vom gelesenen Namen zum Lieferanten: genau so benannt → automatisch, nur ähnlich → Vorschlag zum Antippen. */
@Component
@RequiredArgsConstructor
public class LieferantVorschlaege {

    static final int HOECHSTENS = 3;

    private final LieferantenRepository lieferanten;

    private record Treffer(int punkte, LieferantName lieferant) {
    }

    /** Der aktive Lieferant, der genau so heißt wie gelesen (Groß-/Kleinschreibung egal). */
    public static Optional<Lieferanten> eindeutig(String gelesen, LieferantenRepository lieferanten) {
        if (gelesen == null || gelesen.isBlank()) {
            return Optional.empty();
        }
        return lieferanten.findByLieferantennameIgnoreCase(gelesen.trim())
                .filter(l -> !Boolean.FALSE.equals(l.getIstAktiv()));
    }

    /** Einmal je Antwort laden, auch für eine ganze Liste. */
    List<LieferantName> aktive() {
        return lieferanten.findNamenAktiver();
    }

    /** Bester zuerst, höchstens drei. */
    static List<ScanDto.Lieferant> zu(String gelesen, List<LieferantName> aktive) {
        return aktive.stream()
                .map(l -> new Treffer(Math.max(LieferantNamensvergleich.punkte(gelesen, l.name()),
                        LieferantNamensvergleich.punkte(gelesen, l.alias())), l))
                .filter(t -> t.punkte() > 0)
                .sorted(Comparator.comparingInt(Treffer::punkte).reversed()
                        .thenComparing(t -> t.lieferant().name(), Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
                        .thenComparing(t -> t.lieferant().id()))
                .limit(HOECHSTENS)
                .map(t -> new ScanDto.Lieferant(t.lieferant().id(), t.lieferant().name()))
                .toList();
    }
}
