package org.example.kalkulationsprogramm.domain;

import java.time.Instant;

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
 * Wartende Mail zu einem freigegebenen Zugang, höchstens eine je Anfrage und Adresse. Nur IDs statt Beziehungen:
 * Der Zeitgeber liest sie außerhalb einer Transaktion, mit der Anfrage löscht die Datenbank sie von selbst.
 */
@Getter
@Setter
@Entity
@Table(name = "anfrage_zugang_mail")
public class AnfrageZugangMail {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long anfrageId;

    /** Wer freigegeben hat; Verfasser der Notiz, wenn die Mail nicht rausgeht. */
    @Column(nullable = false)
    private Long mitarbeiterId;

    @Column(nullable = false)
    private String email;

    @Column(length = 200, nullable = false)
    private String betreff;

    /** Schon bereinigt, ohne Signatur. */
    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    @Column(nullable = false)
    private String html;

    @Column(nullable = false)
    private Instant naechsterVersuch;

    @Column(nullable = false)
    private int versuche;
}
