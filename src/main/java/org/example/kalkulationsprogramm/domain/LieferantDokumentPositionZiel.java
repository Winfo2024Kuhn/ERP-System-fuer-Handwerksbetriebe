package org.example.kalkulationsprogramm.domain;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/**
 * Teilmenge einer Position für ein Projekt oder eine Kostenstelle. Zeilen gibt es nur, wenn eine Position mehrere
 * Ziele hat; bei einem Ziel steht es direkt an der Position. Gelesen und geschrieben wird nur über
 * {@link LieferantDokumentPosition#zielanteile()} und {@link LieferantDokumentPosition#setzeZiele}.
 */
@Getter
@NoArgsConstructor
@Entity
@Table(name = "lieferant_dokument_position_ziel")
public class LieferantDokumentPositionZiel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "position_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private LieferantDokumentPosition position;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "projekt_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Projekt projekt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "kostenstelle_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Kostenstelle kostenstelle;

    @Column(nullable = false, precision = 15, scale = 3)
    private BigDecimal menge;

    LieferantDokumentPositionZiel(LieferantDokumentPosition position, PositionsZielanteil anteil) {
        this.position = position;
        this.projekt = anteil.projekt();
        this.kostenstelle = anteil.kostenstelle();
        this.menge = anteil.menge();
    }
}
