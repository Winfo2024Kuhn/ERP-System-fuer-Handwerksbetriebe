package org.example.kalkulationsprogramm.dto.meinurlaub;

import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.Urlaubsantrag;

/** Neuer eigener Antrag. Für wen er gilt, steht bewusst nicht drin: Das entscheidet die Anmeldung. */
public record MeinAntragSpeichern(Urlaubsantrag.Typ typ, LocalDate von, LocalDate bis, String bemerkung) {
}
