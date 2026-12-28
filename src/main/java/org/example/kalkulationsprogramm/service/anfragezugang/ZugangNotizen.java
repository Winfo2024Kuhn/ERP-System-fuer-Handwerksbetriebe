package org.example.kalkulationsprogramm.service.anfragezugang;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.AnfrageNotiz;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.repository.AnfrageNotizRepository;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Schreibt ins Tagebuch der Anfrage, was mit dem Zugang passiert ist. */
@Slf4j
@Component
@RequiredArgsConstructor
class ZugangNotizen {

    private final AnfrageNotizRepository notizRepository;

    /** Wirft nie: Geschaltet ist schon, eine Notiz, die sich nicht speichern lässt, macht daraus keinen Fehler. */
    void notiere(Anfrage anfrage, Mitarbeiter verfasser, String text) {
        AnfrageNotiz notiz = new AnfrageNotiz();
        notiz.setAnfrage(anfrage);
        notiz.setMitarbeiter(verfasser);
        notiz.setNotiz(text);
        // Die Handy-App bekommt auch sonst keine E-Mail-Adressen der Anfrage.
        notiz.setMobileSichtbar(false);
        try {
            notizRepository.save(notiz);
        } catch (RuntimeException e) {
            log.error("Anfrage {}: Notiz zur Freigabe nicht gespeichert ({})", anfrage.getId(),
                    e.getClass().getSimpleName());
        }
    }
}
