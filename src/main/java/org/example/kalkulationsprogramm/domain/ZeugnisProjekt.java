package org.example.kalkulationsprogramm.domain;

import java.time.LocalDateTime;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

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
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Von Hand zum Projekt hinzugefügtes Zeugnis, z. B. für Lagerware oder Reststücke. */
@Getter
@Entity
@NoArgsConstructor
@Table(name = "zeugnis_projekt", uniqueConstraints = @UniqueConstraint(name = "uk_zeugnis_projekt",
        columnNames = { "teil_id", "projekt_id" }))
public class ZeugnisProjekt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teil_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private ZeugnisTeil teil;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "projekt_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Projekt projekt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "hinzugefuegt_von_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private Mitarbeiter hinzugefuegtVon;

    @Column(name = "hinzugefuegt_am", nullable = false)
    private LocalDateTime hinzugefuegtAm;

    public ZeugnisProjekt(ZeugnisTeil teil, Projekt projekt, Mitarbeiter hinzugefuegtVon,
            LocalDateTime hinzugefuegtAm) {
        this.teil = teil;
        this.projekt = projekt;
        this.hinzugefuegtVon = hinzugefuegtVon;
        this.hinzugefuegtAm = hinzugefuegtAm;
    }
}
