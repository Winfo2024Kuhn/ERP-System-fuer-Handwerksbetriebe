package org.example.kalkulationsprogramm.domain;

import java.time.LocalDateTime;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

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
 * Ein festgehaltener Stand des Organigramms (V489) mit den Namen von damals. Stände werden nie geändert oder gelöscht.
 */
@Getter
@Setter
@Entity
@Table(name = "organigramm_stand")
public class OrganigrammStand {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Fortlaufend ab 1. */
    @Column(nullable = false, unique = true)
    private Integer nummer;

    @Column(name = "erstellt_am", nullable = false)
    private LocalDateTime erstelltAm;

    @Column(name = "erstellt_von", length = 200)
    private String erstelltVon;

    @Column(length = 200)
    private String notiz;

    @Column(name = "anzahl_karten", nullable = false)
    private Integer anzahlKarten;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private OrganigrammFormat format;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private OrganigrammAusrichtung ausrichtung;

    /** JSON von {@code dto.Organigramm.OrganigrammAnzeige}. */
    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    @Column(nullable = false)
    private String inhalt;
}
