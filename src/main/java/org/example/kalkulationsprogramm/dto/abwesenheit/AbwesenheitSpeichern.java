package org.example.kalkulationsprogramm.dto.abwesenheit;

import java.time.LocalDate;

/** Eingabe zum Anlegen ({@code id} leer) oder Ändern einer persönlichen Abwesenheit. */
public record AbwesenheitSpeichern(Long id, LocalDate von, LocalDate bis, boolean aktiv, String betreff,
        String nachricht, boolean signaturAnhaengen) {
}
