package org.example.kalkulationsprogramm.service.wareneingang;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.service.dokumentanalyse.PositionenNachlese;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * Liest die Positionen eines Lieferscheins im Hintergrund nach. Eigene Bean, weil {@code @Async} nur über den Proxy
 * wirkt. Scheitert es, zeigt das Handy den Lieferschein ohne Positionen. Der Aufrufer meldet den Beginn bei
 * {@link LaufendesNachlesen}, das Ende meldet diese Klasse.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LieferscheinNachlesen {

    private final PositionenNachlese nachlese;
    private final LaufendesNachlesen laufend;

    @Async
    public void lies(Long dokumentId) {
        try {
            nachlese.positionenNachlesen(dokumentId);
        } catch (RuntimeException e) {
            // Nur ID und Fehlerart: Meldungen können Inhalte des Papiers enthalten.
            log.warn("Positionen von Lieferschein {} nicht gelesen: {}", dokumentId, e.getClass().getSimpleName());
        } finally {
            laufend.beende(dokumentId);
        }
    }
}
