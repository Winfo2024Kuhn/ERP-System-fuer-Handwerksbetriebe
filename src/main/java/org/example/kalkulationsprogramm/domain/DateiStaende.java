package org.example.kalkulationsprogramm.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * „Frühere Stände aufheben“ zu einer Planungsdatei, je gespeichertem Dateinamen höchstens eine Zeile. Sie bleibt beim
 * Ausschalten stehen ({@code aktiv = false}), weil alle Arbeiten an den Ständen einer Datei über ihre Zeilensperre
 * nacheinander laufen. Ohne Verweis auf das Dokument: So wandern die Stände von der Anfrage zum Projekt mit.
 */
@Getter
@Setter
@Entity
@Table(name = "datei_staende")
public class DateiStaende {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String dateiname;

    @Column(nullable = false)
    private boolean aktiv;

    /** Dateigröße, bei der der Inhalt zuletzt dem neuesten Stand entsprach. */
    private Long geprueftGroesse;

    /** Änderungszeit zu {@link #geprueftGroesse}. */
    private Instant geprueftGeaendertAm;

    /** Warum die letzte Sicherung nicht ging; {@code null}, sobald der Inhalt wieder gesichert ist. */
    @Enumerated(EnumType.STRING)
    @Column(length = 40)
    private DateiStaendeFehler letzterFehler;
}
