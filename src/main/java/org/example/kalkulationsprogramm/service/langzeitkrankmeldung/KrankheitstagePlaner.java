package org.example.kalkulationsprogramm.service.langzeitkrankmeldung;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Stündlicher Lauf für {@link KrankheitstageEintragen}: je Meldung eine eigene Transaktion, ein Fehler hält die anderen
 * nicht auf. War der Server aus, holt der nächste Lauf die Tage nach. Im Log steht nur die Nummer der Meldung.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class KrankheitstagePlaner {

    private final KrankheitstageEintragen eintragen;

    @Scheduled(initialDelayString = "PT3M", fixedDelayString = "PT1H")
    public void eintragen() {
        for (Long meldungId : eintragen.offeneMeldungen()) {
            try {
                eintragen.fortschreiben(meldungId);
            } catch (RuntimeException e) {
                log.warn("Krankheitstage zu Langzeitkrankmeldung {} nicht eingetragen ({}), nächster Versuch in einer Stunde",
                        meldungId, e.getClass().getSimpleName());
            }
        }
    }
}
