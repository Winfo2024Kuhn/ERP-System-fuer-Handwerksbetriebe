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
 * Das eine Organigramm des Betriebs (V489), Zeile {@link #EINZIGE_ID}. Solange nichts gespeichert ist, gibt es keine
 * Zeile. {@code inhalt} und {@code merker} sind JSON; Namen von Mitarbeitern stehen in keinem davon. Geschrieben nur
 * über {@code service.organigramm.OrganigrammAblage}.
 */
@Getter
@Setter
@Entity
@Table(name = "organigramm")
public class Organigramm {

    public static final long EINZIGE_ID = 1L;

    @Id
    private Long id = EINZIGE_ID;

    /** Zählt ab 0; nach außen um eins höher, dort heißt 0 „noch nichts gespeichert“. */
    @Version
    @Column(nullable = false)
    private Long version;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    @Column(nullable = false)
    private String inhalt;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    @Column(nullable = false)
    private String merker;

    @Column(name = "geaendert_am", nullable = false)
    private LocalDateTime geaendertAm;

    @Column(name = "geaendert_von", length = 200)
    private String geaendertVon;
}
