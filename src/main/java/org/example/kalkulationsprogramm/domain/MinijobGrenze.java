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
import java.time.LocalDate;

/**
 * Minijob-Grenze (Euro je Monat) ab einem Stichtag (V452). Gilt bis zum nächsten Eintrag.
 * Wer „Lohnart Minijob-Grenze“ hat, bekommt jeden Monat genau diesen Betrag.
 */
@Getter
@Setter
@Entity
@Table(name = "minijob_grenze")
public class MinijobGrenze {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "gueltig_ab", nullable = false, unique = true)
    private LocalDate gueltigAb;

    @Column(name = "betrag_monat", nullable = false, precision = 10, scale = 2)
    private BigDecimal betragMonat;
}
