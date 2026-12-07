package org.example.kalkulationsprogramm.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Früherer Stand eines {@link BgBeitragsbescheid}s (Migration V459): Bevor Jahr, Beitrag, Lohnsumme oder
 * PDF geändert werden oder ein Korrekturbescheid eingetragen wird, wird der bisherige Stand hier
 * aufbewahrt. Die PDF bleibt im Bescheid-Ordner liegen.
 */
@Entity
@Table(name = "bg_beitragsbescheid_fassung", indexes = {
    @Index(name = "idx_bg_beitragsbescheid_fassung_bescheid", columnList = "bescheid_id")
})
@Getter
@Setter
@NoArgsConstructor
public class BgBeitragsbescheidFassung {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "bescheid_id", nullable = false)
    private BgBeitragsbescheid bescheid;

    @Column(nullable = false)
    private Integer jahr;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal beitrag;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal lohnsumme;

    @Column(name = "pdf_dateiname", length = 255)
    private String pdfDateiname;

    @Column(name = "pdf_originalname", length = 255)
    private String pdfOriginalname;

    /** Wann dieser Stand ersetzt wurde. */
    @Column(name = "ersetzt_am", nullable = false)
    private LocalDateTime ersetztAm;

    /** Wer diesen Stand ersetzt hat (Anzeigename des PC-Benutzers), sonst leer. */
    @Column(name = "ersetzt_von", length = 200)
    private String ersetztVon;
}
