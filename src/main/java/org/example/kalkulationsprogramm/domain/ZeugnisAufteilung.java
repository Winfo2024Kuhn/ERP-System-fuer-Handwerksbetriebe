package org.example.kalkulationsprogramm.domain;

import java.time.Duration;
import java.time.LocalDateTime;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Stand der Aufteilung eines Werkstoffzeugnis-Dokuments. Wer Teile, Zeilen oder Entscheidungen ändert, sperrt zuerst
 * diese Zeile ({@code ZeugnisAufteilungRepository.sperre}).
 */
@Getter
@Setter
@Entity
@NoArgsConstructor
@Table(name = "zeugnis_aufteilung")
public class ZeugnisAufteilung {

    /** So lange nach seinem Beginn gilt ein Lauf als abgebrochen, etwa weil das Programm neu gestartet wurde. */
    public static final Duration LAUF_HOECHSTENS = Duration.ofMinutes(30);

    @Id
    @Column(name = "dokument_id")
    private Long dokumentId;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId
    @JoinColumn(name = "dokument_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    private LieferantDokument dokument;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ZeugnisStand stand = ZeugnisStand.GANZ;

    /** Zählt jede Änderung der Aufteilung. Kein {@code @Version}: Auch eine Änderung nur an den Teilen zählt. */
    @Column(nullable = false)
    private long version;

    /** Von Hand gespeichert; das Auslesen ändert daran nichts mehr. */
    @Column(name = "von_hand", nullable = false)
    private boolean vonHand;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "bearbeitet_von_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private Mitarbeiter bearbeitetVon;

    @Column(name = "bearbeitet_am")
    private LocalDateTime bearbeitetAm;

    /** Beginn des letzten Laufs; {@code null} = keiner, oder er wartet noch, bis er an der Reihe ist. */
    @Column(name = "lauf_seit")
    private LocalDateTime laufSeit;

    /** Bis zu dieser gelesenen Position sind die Zeilen übernommen; gibt es eine neuere, fehlt noch etwas. */
    @Column(name = "positionen_bis")
    private Long positionenBis;

    public ZeugnisAufteilung(LieferantDokument dokument) {
        this.dokument = dokument;
    }

    public void erhoeheVersion() {
        version++;
    }

    /** Jede Änderung von Hand: Ab jetzt überschreibt das Auslesen nichts mehr. */
    public void speichereVonHand(ZeugnisStand neuerStand, Mitarbeiter von, LocalDateTime am) {
        stand = neuerStand;
        vonHand = true;
        bearbeitetVon = von;
        bearbeitetAm = am;
        erhoeheVersion();
    }

    /** Der Stand, wie er gilt: Ein Lauf, der zu lange dauert, ist abgebrochen, ein wartender nicht. */
    public ZeugnisStand geltenderStand(LocalDateTime jetzt) {
        boolean abgebrochen = stand == ZeugnisStand.WIRD_GELESEN
                && laufSeit != null && laufSeit.isBefore(jetzt.minus(LAUF_HOECHSTENS));
        return abgebrochen ? ZeugnisStand.NICHT_GELESEN : stand;
    }

    public boolean wirdGelesen(LocalDateTime jetzt) {
        return geltenderStand(jetzt) == ZeugnisStand.WIRD_GELESEN;
    }
}
