package org.example.kalkulationsprogramm.domain;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Vermerk „Kein Lohn in diesem Monat“: Für diesen Mitarbeiter und Monat wird bewusst keine
 * Lohnabrechnung erwartet (z. B. unbezahlter Urlaub, Elternzeit). Die Erfolgsanalyse meldet den
 * Monat dann nicht als fehlend. Wird ein Lohn nachgetragen, verschwindet der Vermerk.
 */
@Entity
@Table(name = "lohnabrechnung_kein_lohn", uniqueConstraints = @UniqueConstraint(
        name = "uk_lohnabrechnung_kein_lohn_monat", columnNames = {"mitarbeiter_id", "jahr", "monat"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LohnabrechnungKeinLohn {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "mitarbeiter_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Mitarbeiter mitarbeiter;

    @Column(nullable = false)
    private Integer jahr;

    @Column(nullable = false)
    private Integer monat;

    @Column(name = "erstellt_am", nullable = false)
    private LocalDateTime erstelltAm;

    public LohnabrechnungKeinLohn(Mitarbeiter mitarbeiter, int jahr, int monat) {
        this.mitarbeiter = mitarbeiter;
        this.jahr = jahr;
        this.monat = monat;
        this.erstelltAm = LocalDateTime.now();
    }
}
