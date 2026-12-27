package org.example.kalkulationsprogramm.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/**
 * Ansprechpartner eines Kunden (1:n), z. B. Bauleitung, Buchhaltung, Hausmeister.
 *
 * <p>Höchstens einer je Kunde ist Hauptansprechpartner (Teilindex {@code uk_kunde_hauptansprechpartner}, V482).
 * Sein Name und seine Anrede stehen zusätzlich am {@link Kunde}, damit Listen und Dokumente nichts nachladen
 * müssen; beides pflegt nur {@code KundeAnsprechpartnerService}. Wird der Kunde gelöscht, löscht die Datenbank
 * die Ansprechpartner mit ({@code ON DELETE CASCADE}, DSGVO).</p>
 */
@Getter
@Setter
@Entity
@Table(name = "kunde_ansprechpartner",
        indexes = @Index(name = "idx_kunde_ansprechpartner_kunde", columnList = "kunde_id"))
public class KundeAnsprechpartner extends Ansprechpartner {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "kunde_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Kunde kunde;

    @Column(nullable = false)
    private boolean hauptansprechpartner;
}
