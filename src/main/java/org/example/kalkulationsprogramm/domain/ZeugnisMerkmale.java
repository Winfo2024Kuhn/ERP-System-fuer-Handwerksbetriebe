package org.example.kalkulationsprogramm.domain;

import java.math.BigDecimal;

import org.example.kalkulationsprogramm.dto.GespeichertePosition;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Woran sich ein Erzeugnis wiedererkennen lässt. Eigene Kopie, weil die ausgelesenen Positionen bei jedem Auslesen
 * gelöscht und neu angelegt werden.
 */
@Getter
@Embeddable
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class ZeugnisMerkmale {

    @Column(nullable = false, length = 500)
    private String bezeichnung;

    @Column(length = 64)
    private String artikelnummer;

    @Column(length = 100)
    private String werkstoff;

    /** Charge bzw. Schmelze. */
    @Column(length = 100)
    private String charge;

    @Column(length = 100)
    private String abmessung;

    @Column(precision = 15, scale = 3)
    private BigDecimal menge;

    @Column(length = 20)
    private String einheit;

    public static ZeugnisMerkmale von(GespeichertePosition p) {
        return new ZeugnisMerkmale(p.bezeichnung(), p.externeArtikelnummer(), p.werkstoff(), p.charge(),
                p.abmessung(), p.menge(), p.mengeneinheit());
    }

    /** Nur ein Name, sonst nichts bekannt. */
    public static ZeugnisMerkmale nurName(String bezeichnung) {
        return new ZeugnisMerkmale(bezeichnung, null, null, null, null, null, null);
    }

    /** Ohne Nullen am Ende der Menge: 10 und 10,000 sind dieselbe Angabe. */
    public ZeugnisMerkmale vereinheitlicht() {
        return new ZeugnisMerkmale(bezeichnung, artikelnummer, werkstoff, charge, abmessung,
                menge == null ? null : menge.stripTrailingZeros(), einheit);
    }

    /** Zum Vergleich mit Positionen auf Belegen. */
    public GespeichertePosition alsPosition(Long id) {
        return new GespeichertePosition(id, null, PositionsArt.WARE, artikelnummer, bezeichnung, menge, einheit,
                werkstoff, charge, abmessung);
    }

    String suchtext() {
        return PositionsSuchtext.bilde(bezeichnung, artikelnummer, werkstoff, charge, abmessung);
    }
}
