package org.example.kalkulationsprogramm.domain;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Ein Erzeugnis je Charge in einem Zeugnis, dazu die Entscheidung von Hand, zu welcher Position es gehört. */
@Getter
@Setter
@Entity
@NoArgsConstructor
@Table(name = "zeugnis_zeile")
public class ZeugnisZeile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teil_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private ZeugnisTeil teil;

    @Column(nullable = false)
    private int nr;

    @Embedded
    private ZeugnisMerkmale merkmale;

    @Column(length = PositionsSuchtext.MAX_LAENGE)
    private String suchtext;

    /** Nichts gelesen oder eingetragen; die Zeile trägt nur einen Namen, damit sich das Zeugnis zuordnen lässt. */
    @Setter(AccessLevel.NONE)
    @Column(nullable = false)
    private boolean platzhalter;

    /** Von Hand eingetragen; nur solche Zeilen lassen sich ändern und löschen. */
    @Setter(AccessLevel.NONE)
    @Column(name = "von_hand", nullable = false)
    private boolean vonHand;

    /** {@code null} = nichts entschieden, dann gilt die automatische Zuordnung. */
    @Setter(AccessLevel.NONE)
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private ZeugnisEntscheidung entscheidung;

    @Setter(AccessLevel.NONE)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "entschieden_von_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private Mitarbeiter entschiedenVon;

    @Setter(AccessLevel.NONE)
    @Column(name = "entschieden_am")
    private LocalDateTime entschiedenAm;

    @Setter(AccessLevel.NONE)
    @OneToMany(mappedBy = "zeile", cascade = CascadeType.ALL, orphanRemoval = true)
    @BatchSize(size = 100)
    private Set<ZeugnisZeilePosition> gewaehlt = new LinkedHashSet<>();

    public ZeugnisZeile(ZeugnisTeil teil, int nr, ZeugnisMerkmale merkmale) {
        this.teil = teil;
        this.nr = nr;
        this.merkmale = merkmale;
    }

    public static ZeugnisZeile platzhalter(ZeugnisTeil teil, int nr, String bezeichnung) {
        ZeugnisZeile zeile = new ZeugnisZeile(teil, nr, ZeugnisMerkmale.nurName(bezeichnung));
        zeile.platzhalter = true;
        return zeile;
    }

    public static ZeugnisZeile vonHand(ZeugnisTeil teil, int nr, ZeugnisMerkmale merkmale) {
        ZeugnisZeile zeile = new ZeugnisZeile(teil, nr, merkmale);
        zeile.vonHand = true;
        return zeile;
    }

    /** Echte Angaben: Danach ist die Zeile kein Platzhalter mehr. */
    public void setMerkmale(ZeugnisMerkmale merkmale) {
        this.merkmale = merkmale;
        platzhalter = false;
    }

    /** Ein Platzhalter heißt wie sein Teil, alle anderen Zeilen behalten ihren Namen. */
    public void benennePlatzhalter(String name) {
        if (platzhalter) {
            merkmale = ZeugnisMerkmale.nurName(name);
        }
    }

    /** Ein Platzhalter weicht echten Angaben, außer jemand hat ihn von Hand zugeordnet. */
    public boolean istErsetzbar() {
        return platzhalter && entscheidung == null;
    }

    /** Hält die Entscheidung von Hand fest; ohne Positionen gehört die Zeile zu keiner. */
    public void entscheide(List<ZeugnisZeilePosition.Wahl> positionen, Mitarbeiter von, LocalDateTime am) {
        gewaehlt.clear();
        positionen.forEach(w -> gewaehlt.add(new ZeugnisZeilePosition(this, w)));
        entscheidung = positionen.isEmpty() ? ZeugnisEntscheidung.KEINE : ZeugnisEntscheidung.POSITIONEN;
        entschiedenVon = von;
        entschiedenAm = am;
    }

    /** Danach gilt wieder die automatische Zuordnung. */
    public void nimmEntscheidungZurueck() {
        gewaehlt.clear();
        entscheidung = null;
        entschiedenVon = null;
        entschiedenAm = null;
    }

    @PrePersist
    @PreUpdate
    void baueSuchtext() {
        suchtext = merkmale.suchtext();
    }
}
