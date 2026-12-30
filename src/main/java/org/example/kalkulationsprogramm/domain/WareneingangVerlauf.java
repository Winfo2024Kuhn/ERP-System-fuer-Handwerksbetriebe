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
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

/** Eine Änderung nach der Wareneingangskontrolle. Ohne Setter: Der Verlauf ist ein Nachweis und bleibt, wie er ist. */
@Getter
@Entity
@Immutable
@Table(name = "wareneingang_verlauf")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WareneingangVerlauf {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "kontrolle_id", nullable = false)
    private WareneingangKontrolle kontrolle;

    @Column(nullable = false)
    private LocalDateTime am;

    /** {@code null}, wenn dem angemeldeten Benutzer kein Mitarbeiter zugeordnet war. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "mitarbeiter_id")
    private Mitarbeiter mitarbeiter;

    /** Der Name von damals, auch wenn der Mitarbeiter später anders heißt. */
    @Column(name = "von_name", nullable = false, length = 200)
    private String vonName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private WareneingangVerlaufArt art;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String text;

    public WareneingangVerlauf(WareneingangKontrolle kontrolle, LocalDateTime am, Mitarbeiter mitarbeiter,
                               String vonName, WareneingangVerlaufArt art, String text) {
        this.kontrolle = kontrolle;
        this.am = am;
        this.mitarbeiter = mitarbeiter;
        this.vonName = vonName;
        this.art = art;
        this.text = text;
    }
}
