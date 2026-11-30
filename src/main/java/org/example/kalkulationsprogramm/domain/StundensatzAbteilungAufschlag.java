package org.example.kalkulationsprogramm.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** Auf- oder Abschlag einer Abteilung auf den Stundensatz eines Jahres (Euro je Stunde). */
@Getter
@Setter
@Entity
@Table(name = "stundensatz_abteilung_aufschlag")
public class StundensatzAbteilungAufschlag {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Integer jahr;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "abteilung_id", nullable = false)
    private Abteilung abteilung;

    @Column(name = "aufschlag_euro", precision = 10, scale = 2, nullable = false)
    private BigDecimal aufschlagEuro;
}
