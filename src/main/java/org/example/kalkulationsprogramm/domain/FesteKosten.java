package org.example.kalkulationsprogramm.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.Setter;

/**
 * Kosten, die ohne Eingangsrechnung vom Konto gehen (Miete, Versicherungen, Kfz-Steuer, Grundsteuer,
 * Bankgebühren …). Der Inhaber trägt sie einmal ein; die Erfolgsanalyse zieht sie gleichmäßig
 * verteilt je Monat ab ({@code service.festekosten.FesteKostenVerteilung}), der Stundensatz-Rechner
 * nutzt sie, wenn für eine Kostengruppe weder BWA-Wert noch eigener Wert da ist.
 */
@Getter
@Setter
@Entity
@Table(name = "feste_kosten")
public class FesteKosten {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String bezeichnung;

    /** Betrag je Zahlung (je Monat, Vierteljahr oder Jahr, siehe {@link #rhythmus}). */
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal betrag;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private FesteKostenRhythmus rhythmus;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private BwaKostengruppe kostengruppe;

    /** Erster Monat, in dem die Kosten zählen (immer der 1.). */
    @Column(name = "ab_monat", nullable = false)
    private LocalDate abMonat;

    /** Letzter Monat (immer der 1.); {@code null} = läuft weiter. */
    @Column(name = "bis_monat")
    private LocalDate bisMonat;

    /** Konto der BWA, aus dessen Vorschlag der Eintrag stammt; {@code null} = von Hand. */
    @Column(name = "bwa_kontonummer", length = 20)
    private String bwaKontonummer;

    @Version
    private Long version;
}
