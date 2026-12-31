package org.example.kalkulationsprogramm.domain;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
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

/**
 * Eine von Hand gewählte Position als Kopie. Über Beleg und Merkmale findet das Programm sie wieder, wenn der Beleg
 * neu ausgelesen wurde.
 */
@Getter
@Entity
@NoArgsConstructor
@Table(name = "zeugnis_zeile_position")
public class ZeugnisZeilePosition {

    /**
     * Eine gewählte Position, wie sie beim Speichern auf dem Beleg stand.
     *
     * @param rang   die wievielte von gleichen Zeilen des Belegs, ab 1
     * @param anzahl so viele gleiche Zeilen hatte der Beleg
     */
    public record Wahl(LieferantDokument dokument, int rang, int anzahl, ZeugnisMerkmale merkmale) {
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "zeile_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private ZeugnisZeile zeile;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "dokument_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private LieferantDokument dokument;

    /** Die wievielte von gleichen Zeilen des Belegs, ab 1. */
    @Column(name = "gleiche_rang", nullable = false)
    private int gleicheRang;

    /** So viele gleiche Zeilen hatte der Beleg. Hat er jetzt mehr oder weniger, ist die Wahl nicht mehr eindeutig. */
    @Column(name = "gleiche_anzahl", nullable = false)
    private int gleicheAnzahl;

    @Embedded
    private ZeugnisMerkmale merkmale;

    ZeugnisZeilePosition(ZeugnisZeile zeile, Wahl wahl) {
        this.zeile = zeile;
        this.dokument = wahl.dokument();
        this.gleicheRang = wahl.rang();
        this.gleicheAnzahl = wahl.anzahl();
        this.merkmale = wahl.merkmale();
    }

    /** Zum unveränderten Übernehmen in eine neue Entscheidung. */
    public Wahl alsWahl() {
        return new Wahl(dokument, gleicheRang, gleicheAnzahl, merkmale);
    }
}
