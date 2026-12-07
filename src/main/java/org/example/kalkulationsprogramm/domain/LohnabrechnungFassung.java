package org.example.kalkulationsprogramm.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Früherer Stand einer {@link Lohnabrechnung}: Bevor Bruttolohn oder PDF korrigiert werden, wird der
 * bisherige Stand hier aufbewahrt (Migration V458). Die PDF-Datei der Fassung bleibt im
 * Lohnabrechnungs-Ordner liegen und lässt sich weiter herunterladen.
 */
@Entity
@Table(name = "lohnabrechnung_fassung", indexes = {
    @Index(name = "idx_lohnabrechnung_fassung_abrechnung", columnList = "lohnabrechnung_id")
})
@Getter
@Setter
@NoArgsConstructor
public class LohnabrechnungFassung {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lohnabrechnung_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Lohnabrechnung lohnabrechnung;

    /** Datei im Lohnabrechnungs-Ordner; leer, wenn die Abrechnung damals keine PDF hatte. */
    @Column(length = 255)
    private String gespeicherterDateiname;

    @Column(length = 255)
    private String originalDateiname;

    @Column(precision = 10, scale = 2)
    private BigDecimal bruttolohn;

    @Column(precision = 10, scale = 2)
    private BigDecimal nettolohn;

    /** Wann dieser Stand ersetzt wurde. */
    @Column(nullable = false)
    private LocalDateTime ersetztAm;

    /** Wer ihn ersetzt hat (Anzeigename des PC-Benutzers), sonst leer. */
    @Column(length = 200)
    private String ersetztVon;
}
