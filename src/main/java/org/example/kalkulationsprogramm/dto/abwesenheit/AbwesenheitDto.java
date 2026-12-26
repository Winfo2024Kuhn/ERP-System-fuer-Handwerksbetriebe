package org.example.kalkulationsprogramm.dto.abwesenheit;

import java.time.LocalDate;

/** Eine Abwesenheit für die Anzeige; {@code nachricht} ist bereinigtes HTML oder alter reiner Text. */
public record AbwesenheitDto(Long id, LocalDate von, LocalDate bis, boolean aktiv, AbwesenheitStatus status,
        String betreff, String nachricht, boolean signaturAnhaengen) {
}
