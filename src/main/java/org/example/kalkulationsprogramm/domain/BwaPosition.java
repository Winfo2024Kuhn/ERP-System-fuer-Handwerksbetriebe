package org.example.kalkulationsprogramm.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * Eine Kostenzeile einer BWA: Konto, Bezeichnung, Betrag des Monats und Betrag seit
 * Jahresbeginn. Es gibt nur Zeilen der laufenden Kosten (siehe {@link BwaKostengruppe}).
 * Gelesene Zeilen ({@link BwaLeseQuelle#LOKAL}/{@link BwaLeseQuelle#KI}) ersetzt „Neu lesen“;
 * von Hand angelegte oder geänderte Zeilen ({@code manuellGeaendert}) bleiben immer stehen.
 */
@Getter
@Setter
@Entity
@Table(name = "bwa_position")
public class BwaPosition {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "bwa_upload_id", nullable = false)
    private BwaUpload bwaUpload;

    /** SKR03/04-Kontonummer (z. B. "4360"), leer möglich bei Handeingabe. */
    @Column(length = 20)
    private String kontonummer;

    @Column(nullable = false)
    private String bezeichnung;

    /** Betrag des Monats; {@code null}, wenn die Datei ihn nicht ausweist. */
    @Column(precision = 14, scale = 2)
    private BigDecimal betragMonat;

    /** Betrag seit Jahresbeginn bis zum Monat der BWA; {@code null}, wenn unbekannt. */
    @Column(precision = 14, scale = 2)
    private BigDecimal betragKumuliert;

    @Enumerated(EnumType.STRING)
    @Column(name = "kostengruppe", length = 30, nullable = false)
    private BwaKostengruppe kostengruppe;

    @Enumerated(EnumType.STRING)
    @Column(name = "quelle", length = 10, nullable = false)
    private BwaLeseQuelle quelle;

    /** Von Hand angelegt oder geändert: „Neu lesen“ lässt die Zeile stehen. */
    @Column(name = "manuell_geaendert", nullable = false)
    private boolean manuellGeaendert;
}
