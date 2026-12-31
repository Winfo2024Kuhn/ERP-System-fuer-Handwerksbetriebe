package org.example.kalkulationsprogramm.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Das Ehegattengehalt eines Monats ist ausgezahlt. Je Monat höchstens eine Zeile; wird die Lohnbuchung storniert, gilt
 * der Monat wieder als offen und dieselbe Zeile zeigt nach der nächsten Übergabe auf die neue Buchung.
 */
@Getter
@Setter
@Entity
@Table(name = "ehegattengehalt_zahlung")
public class EhegattengehaltZahlung {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** JJJJ-MM: der Monat, für den der Lohn ist, nicht der Tag der Übergabe. */
    @Column(nullable = false, length = 7, unique = true)
    private String monat;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EhegattengehaltZahlweg zahlweg;

    /** Wann das Geld übergeben oder überwiesen wurde. */
    @Column(nullable = false)
    private LocalDate datum;

    /** Bei einer Überweisung {@code null}, wenn gerade kein Monatslohn hinterlegt war. */
    @Column(precision = 10, scale = 2)
    private BigDecimal betrag;

    /** Die Buchung im Kassenbuch; {@code null} bei einer Überweisung. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "beleg_id")
    private Beleg beleg;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "erfasst_von_id")
    private Mitarbeiter erfasstVon;

    @Column(name = "erfasst_am", nullable = false)
    private LocalDateTime erfasstAm;
}
