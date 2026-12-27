package org.example.kalkulationsprogramm.domain;

import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import lombok.Getter;
import lombok.Setter;

/** Eine Person bei einem Kunden ({@link KundeAnsprechpartner}) oder Lieferanten ({@link LieferantAnsprechpartner}). */
@Getter
@Setter
@MappedSuperclass
public abstract class Ansprechpartner {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(length = 32)
    private Anrede anrede;

    @Column(length = 100)
    private String vorname;

    @Column(nullable = false, length = 255)
    private String nachname;

    /** Freier Text, z. B. „Außendienst“, „Bauleitung“, „Buchhaltung“. */
    @Column(length = 100)
    private String aufgabe;

    @Column(length = 50)
    private String telefon;

    @Column(length = 50)
    private String mobiltelefon;

    @Column(length = 255)
    private String email;

    @Column(length = 1000)
    private String notiz;

    /** Geburtstag; erscheint im Kalender ohne Jahr und Alter. */
    private LocalDate geburtstag;
}
