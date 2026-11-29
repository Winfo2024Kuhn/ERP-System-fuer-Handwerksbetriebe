package org.example.kalkulationsprogramm.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * Freie Zusatzkosten eines Jahres im Stundensatz-Rechner (z. B. eine privat bezahlte
 * Versicherung). Werden immer zu den laufenden Kosten addiert.
 */
@Getter
@Setter
@Entity
@Table(name = "stundensatz_zusatzkosten")
public class StundensatzZusatzkosten {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Integer jahr;

    @Column(length = 120, nullable = false)
    private String bezeichnung;

    @Column(name = "betrag_jahr", precision = 14, scale = 2, nullable = false)
    private BigDecimal betragJahr;
}
