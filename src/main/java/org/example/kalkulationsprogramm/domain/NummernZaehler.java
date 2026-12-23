package org.example.kalkulationsprogramm.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

/** Laufende Zahl eines Nummernkreises je Zeitraum und gegebenenfalls je Kunde (V473). */
@Entity
@Table(name = "nummern_zaehler", uniqueConstraints = @UniqueConstraint(name = "uk_nummern_zaehler",
        columnNames = { "bereich", "zeitraum", "kunde_id" }))
@Getter
@Setter
public class NummernZaehler {

    /** {@link #kundeId}, wenn der ganze Betrieb gemeinsam zählt (NULL wäre im Unique-Index nie gleich). */
    public static final long GANZER_BETRIEB = 0L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "bereich", nullable = false, length = 20, columnDefinition = "VARCHAR(20)")
    private NummernBereich bereich;

    /** „“ (zählt nie neu), „2026“ oder „2026/12“. */
    @Column(name = "zeitraum", nullable = false, length = 10)
    private String zeitraum;

    @Column(name = "kunde_id", nullable = false)
    private long kundeId;

    /** Zahl, die als nächste versucht wird. */
    @Column(name = "naechste", nullable = false)
    private long naechste;

    /**
     * Höchste wirklich vergebene Zahl, {@code null} = noch keine. Getrennt von {@link #naechste}, damit
     * eine zu hoch eingetippte, nie benutzte nächste Nummer wieder gesenkt werden kann.
     */
    @Column(name = "hoechste_vergebene")
    private Long hoechsteVergebene;
}
