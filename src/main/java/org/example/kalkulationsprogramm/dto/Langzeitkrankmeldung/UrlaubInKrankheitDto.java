package org.example.kalkulationsprogramm.dto.Langzeitkrankmeldung;

import java.time.LocalDate;

/** Urlaubstage, die bis heute in einer laufenden langen Krankheit liegen und auf das Attest warten. */
public record UrlaubInKrankheitDto(int tage, LocalDate von, LocalDate bis) {
}
