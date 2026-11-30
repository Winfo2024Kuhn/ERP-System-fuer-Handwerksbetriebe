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
 * Vom Nutzer überschriebener Jahresbetrag einer Kostenzeile im Stundensatz-Rechner.
 * {@code schluessel} ist {@code BWA:<KOSTENGRUPPE>} oder {@code KS:<kostenstelleId>}.
 */
@Getter
@Setter
@Entity
@Table(name = "stundensatz_gemeinkosten_eigen")
public class StundensatzGemeinkostenEigen {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Integer jahr;

    @Column(length = 60, nullable = false)
    private String schluessel;

    @Column(name = "betrag_jahr", precision = 14, scale = 2, nullable = false)
    private BigDecimal betragJahr;
}
