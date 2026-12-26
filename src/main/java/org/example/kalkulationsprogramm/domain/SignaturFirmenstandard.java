package org.example.kalkulationsprogramm.domain;

import java.time.LocalDateTime;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.Setter;

/**
 * Der Firmenstandard für E-Mail-Signaturen: höchstens eine Zeile ({@link #EINZIGE_ID}). Solange es sie nicht gibt,
 * behält jeder Benutzer seine bisherige Signatur.
 */
@Getter
@Setter
@Entity
@Table(name = "signatur_firmenstandard")
public class SignaturFirmenstandard {

    public static final long EINZIGE_ID = 1L;

    @Id
    private Long id = EINZIGE_ID;

    /** {@code SignaturDaten} als JSON; persönliche Felder sind leer. */
    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    @Column(name = "daten", nullable = false)
    private String daten;

    /** Handynummer des Mitarbeiters übernehmen. Aus, weil dort oft eine private Nummer steht. */
    @Column(name = "handy_aus_mitarbeiter", nullable = false)
    private boolean handyAusMitarbeiter = false;

    /** Festnetznummer des Mitarbeiters statt der Firmennummer. Aus, weil dort oft eine private Nummer steht. */
    @Column(name = "festnetz_aus_mitarbeiter", nullable = false)
    private boolean festnetzAusMitarbeiter = false;

    @Column(name = "geaendert_am", nullable = false)
    private LocalDateTime geaendertAm;

    @Column(name = "geaendert_von", length = 200)
    private String geaendertVon;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;
}
