package org.example.kalkulationsprogramm.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Beitragsbescheid der Berufsgenossenschaft für ein Kalenderjahr (Migration V459): Beitrag und
 * Lohnsumme laut Bescheid plus die PDF. Höchstens einer je Jahr. Wird nie gelöscht; jede Korrektur
 * sichert vorher den alten Stand als {@link BgBeitragsbescheidFassung}.
 */
@Entity
@Table(name = "bg_beitragsbescheid")
@Getter
@Setter
@NoArgsConstructor
public class BgBeitragsbescheid {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private Integer jahr;

    /** Gesamtbetrag laut Bescheid (mit Zuschlägen und Umlagen). */
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal beitrag;

    /** Lohnsumme laut Bescheid. */
    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal lohnsumme;

    /** Gespeicherter Name im Bescheid-Ordner ({@code <uuid>.pdf}). */
    @Column(name = "pdf_dateiname", length = 255)
    private String pdfDateiname;

    /** Bereinigter Dateiname des Browsers, nur zur Anzeige. */
    @Column(name = "pdf_originalname", length = 255)
    private String pdfOriginalname;

    @Column(name = "eingetragen_am", nullable = false)
    private LocalDateTime eingetragenAm;

    @Column(name = "geaendert_am", nullable = false)
    private LocalDateTime geaendertAm;

    /** Wer zuletzt eingetragen oder korrigiert hat (Anzeigename des PC-Benutzers), sonst leer. */
    @Column(name = "geaendert_von", length = 200)
    private String geaendertVon;

    @Version
    private Long version;
}
