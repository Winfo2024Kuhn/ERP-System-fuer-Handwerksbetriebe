package org.example.kalkulationsprogramm.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * Gespeicherte Stellschrauben des Stundensatz-Rechners für ein Jahr: Anteil interner Stunden,
 * Gewinn- und Wagnis-Aufschlag. Fehlt die Zeile, gelten die Standardwerte
 * ({@code StundensatzEinstellungenService}).
 */
@Getter
@Setter
@Entity
@Table(name = "stundensatz_kalkulation")
public class StundensatzKalkulation {

    @Id
    private Integer jahr;

    @Column(name = "interne_quote_prozent", nullable = false)
    private int interneQuoteProzent;

    @Column(name = "gewinn_prozent", precision = 5, scale = 2, nullable = false)
    private BigDecimal gewinnProzent;

    @Column(name = "wagnis_prozent", precision = 5, scale = 2, nullable = false)
    private BigDecimal wagnisProzent;

    @Version
    private long version;
}
