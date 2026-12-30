package org.example.kalkulationsprogramm.service.wareneingang;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Welche Lieferscheine die KI gerade im Hintergrund nachliest. Nur im Speicher: Nach einem Neustart liest niemand
 * mehr, dann soll das Handy auch nicht warten. Ein hängender Aufruf zählt höchstens {@link #HOECHSTENS} lang.
 */
@Component
@RequiredArgsConstructor
public class LaufendesNachlesen {

    static final Duration HOECHSTENS = Duration.ofMinutes(10);

    private final Clock uhr;
    private final Map<Long, Instant> begonnen = new ConcurrentHashMap<>();

    void beginne(Long dokumentId) {
        begonnen.values().removeIf(this::abgelaufen);
        begonnen.put(dokumentId, uhr.instant());
    }

    void beende(Long dokumentId) {
        begonnen.remove(dokumentId);
    }

    boolean laeuft(Long dokumentId) {
        Instant beginn = begonnen.get(dokumentId);
        return beginn != null && !abgelaufen(beginn);
    }

    private boolean abgelaufen(Instant beginn) {
        return !uhr.instant().isBefore(beginn.plus(HOECHSTENS));
    }
}
