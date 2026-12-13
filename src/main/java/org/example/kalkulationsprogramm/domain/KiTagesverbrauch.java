package org.example.kalkulationsprogramm.domain;

import java.io.Serializable;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Wie oft eine KI-Funktion an einem Tag (deutsches Datum) aufgerufen wurde ({@code ki_tagesverbrauch},
 * V467). Geschrieben wird nur über das atomare Hochzählen in
 * {@link org.example.kalkulationsprogramm.repository.KiTagesverbrauchRepositoryErweiterung#reserviere};
 * die Entity dient zum Lesen und damit das H2-Testschema die Tabelle kennt.
 */
@Entity
@Table(name = "ki_tagesverbrauch")
@IdClass(KiTagesverbrauch.Schluessel.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class KiTagesverbrauch {

    @Id
    @Column(name = "funktion", nullable = false, length = 40)
    private String funktion;

    @Id
    @Column(name = "tag", nullable = false)
    private LocalDate tag;

    @Column(name = "anzahl", nullable = false)
    private int anzahl;

    /** Zusammengesetzter Schlüssel aus Funktion und Tag. */
    @NoArgsConstructor
    @EqualsAndHashCode
    public static class Schluessel implements Serializable {
        private String funktion;
        private LocalDate tag;
    }
}
