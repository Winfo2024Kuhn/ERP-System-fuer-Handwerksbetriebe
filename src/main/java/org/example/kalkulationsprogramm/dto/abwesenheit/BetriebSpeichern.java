package org.example.kalkulationsprogramm.dto.abwesenheit;

import java.time.LocalDate;
import java.util.List;

/** Eingabe für eine Abwesenheit des Betriebs: alle Postfächer oder die gewählten. Der Titel bleibt intern. */
public record BetriebSpeichern(Long id, LocalDate von, LocalDate bis, boolean aktiv, String betreff, String nachricht,
        boolean signaturAnhaengen, String titel, boolean allePostfaecher, List<Long> postfachIds) {

    /** Der Teil, den auch persönliche Abwesenheiten haben. */
    public AbwesenheitSpeichern angaben() {
        return new AbwesenheitSpeichern(id, von, bis, aktiv, betreff, nachricht, signaturAnhaengen);
    }
}
