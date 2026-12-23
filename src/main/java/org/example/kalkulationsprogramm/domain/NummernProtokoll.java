package org.example.kalkulationsprogramm.domain;

import java.time.LocalDateTime;

import org.hibernate.annotations.Immutable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Wer wann welche Regel eines Nummernkreises geändert hat (GoBD). Nur anhängbar: keine Setter,
 * {@link Immutable}, und das Repository kennt weder Ändern noch Löschen.
 */
@Entity
@Immutable
@Table(name = "nummern_protokoll")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NummernProtokoll {

    public static final int MAX_BENUTZER = 200;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "zeitpunkt", nullable = false)
    private LocalDateTime zeitpunkt;

    @Column(name = "benutzer", nullable = false, length = MAX_BENUTZER)
    private String benutzer;

    @Enumerated(EnumType.STRING)
    @Column(name = "bereich", nullable = false, length = 20, columnDefinition = "VARCHAR(20)")
    private NummernBereich bereich;

    /** Lesbar, alter → neuer Wert. */
    @Column(name = "beschreibung", nullable = false, columnDefinition = "TEXT")
    private String beschreibung;

    public NummernProtokoll(LocalDateTime zeitpunkt, String benutzer, NummernBereich bereich, String beschreibung) {
        this.zeitpunkt = zeitpunkt;
        this.benutzer = benutzer;
        this.bereich = bereich;
        this.beschreibung = beschreibung;
    }
}
