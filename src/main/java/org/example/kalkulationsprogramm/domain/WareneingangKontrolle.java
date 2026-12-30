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
import jakarta.persistence.CascadeType;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import java.time.LocalDateTime;
import java.util.ArrayList;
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

    /** {@code null} ohne Mangel, oder wenn das Büro die Reklamation später gelöscht hat. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reklamation_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private LieferantReklamation reklamation;

    @OneToMany(mappedBy = "kontrolle", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("positionNr")
    private List<WareneingangPosition> positionen = new ArrayList<>();

    public void nimmAuf(WareneingangPosition position) {
        position.setKontrolle(this);
        position.setPositionNr(positionen.size() + 1);
        positionen.add(position);
    }
}
