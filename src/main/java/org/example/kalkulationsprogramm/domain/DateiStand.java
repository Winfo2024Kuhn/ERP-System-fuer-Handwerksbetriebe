package org.example.kalkulationsprogramm.domain;

import java.time.Instant;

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
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

/** Ein aufgehobener Stand einer Planungsdatei. Wird nur angelegt und gelöscht, nie geändert. */
@Getter
@Setter
@Entity
@Table(name = "datei_stand", uniqueConstraints = @UniqueConstraint(columnNames = { "datei_staende_id", "platz" }))
public class DateiStand {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "datei_staende_id", nullable = false)
    private DateiStaende dateiStaende;

    /** 1 bis 6, zugleich der Name der Datei in der Ablage. */
    @Column(nullable = false)
    private int platz;

    /** SHA-256 des Inhalts als Hex-Text. */
    @Column(nullable = false, length = 64)
    private String pruefsumme;

    @Column(nullable = false)
    private long dateigroesse;

    /** Änderungszeit der Datei, nicht der Zeitpunkt der Sicherung. */
    @Column(nullable = false)
    private Instant geaendertAm;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private DateiStandAnlass anlass;
}
