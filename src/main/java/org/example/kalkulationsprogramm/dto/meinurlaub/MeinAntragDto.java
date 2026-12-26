package org.example.kalkulationsprogramm.dto.meinurlaub;

import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.Urlaubsantrag;

/**
 * Eigener Antrag in „Meine Anträge“, am PC und in der Handy-App.
 *
 * @param rueckzug               was beim Zurückziehen passiert; {@code null} = geht nicht
 * @param abwesenheitVorschlagen siehe {@link org.example.kalkulationsprogramm.service.abwesenheit.AbwesenheitVorschlag}
 */
public record MeinAntragDto(Long id, Urlaubsantrag.Typ typ, LocalDate von, LocalDate bis, Urlaubsantrag.Status status,
        String bemerkung, Rueckzug rueckzug, boolean abwesenheitVorschlagen) {

    public static MeinAntragDto von(Urlaubsantrag a, boolean abwesenheitVorschlagen) {
        return new MeinAntragDto(a.getId(), a.getTyp(), a.getVonDatum(), a.getBisDatum(), a.getStatus(), a.getBemerkung(),
                Rueckzug.fuer(a), abwesenheitVorschlagen);
    }
}
