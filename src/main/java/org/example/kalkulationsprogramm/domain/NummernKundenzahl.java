package org.example.kalkulationsprogramm.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

/**
 * „Kunde im Jahr“ ({KJ}): der wievielte Kunde des Jahres jemand ist. Die Zahl bleibt das ganze Jahr.
 * Sie ist bewusst nicht eindeutig: Alte, rein fortlaufende Auftragsnummern („2026/01/00007“) zählen als
 * Kunde 000, den sich dann mehrere teilen.
 */
@Entity
@Table(name = "nummern_kundenzahl", uniqueConstraints = @UniqueConstraint(name = "uk_nummern_kundenzahl",
        columnNames = { "bereich", "jahr", "kunde_id" }))
@Getter
@Setter
public class NummernKundenzahl {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "bereich", nullable = false, length = 20, columnDefinition = "VARCHAR(20)")
    private NummernBereich bereich;

    @Column(name = "jahr", nullable = false)
    private int jahr;

    @Column(name = "kunde_id", nullable = false)
    private long kundeId;

    @Column(name = "zahl", nullable = false)
    private long zahl;
}
