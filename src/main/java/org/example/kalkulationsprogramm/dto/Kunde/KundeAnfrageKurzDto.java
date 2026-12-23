package org.example.kalkulationsprogramm.dto.Kunde;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
public class KundeAnfrageKurzDto {
    private Long id;
    private String bauvorhaben;
    /** Nummer des Angebots zur Anfrage. */
    private String anfragesnummer;
    /** Eigene Nummer der Anfrage, {@code null} ohne eigenes Nummernmuster. */
    private String anfragenummer;
    private LocalDate anlegedatum;
    private BigDecimal betrag;
}

