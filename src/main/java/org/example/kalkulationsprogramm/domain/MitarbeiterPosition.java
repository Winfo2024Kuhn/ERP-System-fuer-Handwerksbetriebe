package org.example.kalkulationsprogramm.domain;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * Aufgabe im Betrieb, z. B. Werkstattleiter oder Büro (V489). Unabhängig von der {@link Qualifikation}
 * (Auszubildender, Facharbeiter, Meister). Gepflegt über {@code service.PositionService}.
 */
@Getter
@Setter
@Entity
@Table(name = "mitarbeiter_position")
public class MitarbeiterPosition {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Eindeutig ohne Groß- und Kleinschreibung (Index in V489). */
    @Column(nullable = false, length = 100)
    private String name;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    @Column
    private String beschreibung;
}
