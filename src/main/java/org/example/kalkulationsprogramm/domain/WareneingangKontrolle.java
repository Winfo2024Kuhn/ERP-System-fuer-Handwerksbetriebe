package org.example.kalkulationsprogramm.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import jakarta.persistence.CascadeType;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/**
 * Ein Mitarbeiter hat eine Lieferung kontrolliert (docs/WARENEINGANG.md). Je Lieferschein höchstens eine Kontrolle; die
 * Datenbank sichert das ab.
 */
@Getter
@Setter
@Entity
@Table(name = "wareneingang_kontrolle", uniqueConstraints = {
        @UniqueConstraint(name = "uk_wareneingang_kontrolle_lieferschein", columnNames = "lieferschein_id"),
        @UniqueConstraint(name = "uk_wareneingang_kontrolle_vorgang", columnNames = {"mitarbeiter_id", "vorgang_id"})})
public class WareneingangKontrolle {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Wer im Büro klärt oder berichtigt, schickt sie mit. Ist sie inzwischen höher, war jemand anders schneller. */
    @Version
    @Column(nullable = false)
    private long version;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lieferschein_id", nullable = false)
    private LieferantDokument lieferschein;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "mitarbeiter_id", nullable = false)
    private Mitarbeiter mitarbeiter;

    /** Vom Handy vergeben. Kommt derselbe Vorgang noch einmal an, war nur die Antwort verloren gegangen. */
    @Column(name = "vorgang_id", nullable = false, length = 36)
    private String vorgangId;

    @Column(name = "kontrolliert_am", nullable = false)
    private LocalDateTime kontrolliertAm;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private WareneingangErgebnis ergebnis;

    /**
     * Die neueste; geklärte Mängel können noch an einer älteren hängen ({@link WareneingangPosition#getReklamation()}).
     * {@code null} ohne Mangel, oder wenn sie vor V490 gelöscht wurde.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reklamation_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private LieferantReklamation reklamation;

    /** {@code null} = nicht im Büro geklärt; ob die Reklamation offen ist, sagt nur ihr Status. */
    @Enumerated(EnumType.STRING)
    @Column(name = "klaerung_ergebnis", length = 40)
    private KlaerungErgebnis klaerungErgebnis;

    @Column(name = "klaerung_am")
    private LocalDateTime klaerungAm;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "klaerung_von_id")
    private Mitarbeiter klaerungVon;

    @Column(name = "klaerung_bemerkung", length = 500)
    private String klaerungBemerkung;

    @OneToMany(mappedBy = "kontrolle", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("positionNr")
    private List<WareneingangPosition> positionen = new ArrayList<>();

    public boolean hatOffeneReklamation() {
        return reklamation != null && reklamation.getStatus().istOffen();
    }

    /** Die Reklamation merkt sich ihre Kontrolle für immer, auch wenn später eine neue an ihre Stelle tritt. */
    public void reklamiere(LieferantReklamation neu, Collection<WareneingangPosition> maengel) {
        reklamation = neu;
        neu.setKontrolle(this);
        ordneZu(maengel);
    }

    /** Diese Mängel meldet die aktuelle Reklamation. */
    public void ordneZu(Collection<WareneingangPosition> maengel) {
        maengel.forEach(p -> p.setReklamation(reklamation));
    }

    /** Mängel, die noch niemand geklärt hat: die der aktuellen Reklamation, solange sie offen ist. */
    public List<WareneingangPosition> offeneMaengel() {
        return hatOffeneReklamation() ? positionen.stream().filter(this::meldetAktuelle).toList() : List.of();
    }

    private boolean meldetAktuelle(WareneingangPosition p) {
        return p.getMangel() != null && p.getReklamation() != null
                && p.getReklamation().getId().equals(reklamation.getId());
    }

    public void klaere(KlaerungErgebnis wie, LocalDateTime am, Mitarbeiter von, String bemerkung) {
        klaerungErgebnis = wie;
        klaerungAm = am;
        klaerungVon = von;
        klaerungBemerkung = bemerkung;
    }

    /** Die Reklamation ist wieder offen. Wie sie einmal geklärt war, steht nur noch im Verlauf. */
    public void vergissKlaerung() {
        klaere(null, null, null, null);
    }

    public void nimmAuf(WareneingangPosition position) {
        position.setKontrolle(this);
        position.setPositionNr(positionen.size() + 1);
        positionen.add(position);
    }
}
