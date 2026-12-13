package org.example.kalkulationsprogramm.service.einordnung;

import java.time.LocalDateTime;

import org.example.kalkulationsprogramm.domain.Email;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Urteil eines Menschen über eine Mail: Spam oder kein Spam. Höchstens eine Zeile je Mail; sie
 * fällt mit der Mail weg ({@code ON DELETE CASCADE}). Geschrieben nur vom Kern
 * {@link EinordnungService} (Konstruktor und Änderung sind paketintern).
 *
 * <p>{@link UrteilQuelle#HAND} = Knopf im E-Mail-Center, {@link UrteilQuelle#STILL} = aus einer
 * Handlung geschlossen (Antwort, Zuordnung von Hand, zwei Monate unauffällig im Posteingang). Ein
 * stilles Urteil überschreibt nie ein Urteil von Hand. Die Tabelle ist ein Protokoll; die
 * Spam-Auswertung ({@link SpamAuswertungService}) zählt die Urteile von Hand, ein Lernfilter liest sie nicht.</p>
 */
@Entity
@Table(name = "spam_urteil")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SpamUrteil {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "email_id", nullable = false, unique = true)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Email email;

    @Enumerated(EnumType.STRING)
    @Column(name = "urteil", nullable = false, length = 20)
    private SpamUrteilArt urteil;

    @Enumerated(EnumType.STRING)
    @Column(name = "quelle", nullable = false, length = 20)
    private UrteilQuelle quelle;

    @Column(name = "erstellt_am", nullable = false)
    private LocalDateTime erstelltAm;

    SpamUrteil(Email email, SpamUrteilArt urteil, UrteilQuelle quelle, LocalDateTime jetzt) {
        this.email = email;
        aendere(urteil, quelle, jetzt);
    }

    void aendere(SpamUrteilArt neuesUrteil, UrteilQuelle neueQuelle, LocalDateTime jetzt) {
        this.urteil = neuesUrteil;
        this.quelle = neueQuelle;
        this.erstelltAm = jetzt;
    }

    /** Spam-Urteil? */
    public enum SpamUrteilArt {
        SPAM,
        KEIN_SPAM
    }

    /** Woher das Urteil kommt. */
    public enum UrteilQuelle {
        HAND,
        STILL
    }
}
