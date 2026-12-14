package org.example.kalkulationsprogramm.domain;

import java.util.HashSet;
import java.util.Set;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Wer sieht einen {@link SichtBereich}? {@code nurAbteilungen = false}: alle; sonst nur Mitarbeiter in den
 * eingetragenen Abteilungen (Admin, Geschäftsführung und der Betroffene selbst sehen ihn immer). Gelesen
 * und geschrieben nur über {@code service/sichtregel/}.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "sichtregel")
public class Sichtregel {

    @Id
    @Enumerated(EnumType.STRING)
    @Column(length = 60)
    private SichtBereich bereich;

    @Column(name = "nur_abteilungen", nullable = false)
    private boolean nurAbteilungen;

    /** Bei {@code nurAbteilungen = false} leer. Wenige Zeilen je Regel, daher gleich mitgeladen. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "sichtregel_abteilung", joinColumns = @JoinColumn(name = "bereich"))
    @Column(name = "abteilung_id", nullable = false)
    private Set<Long> abteilungIds = new HashSet<>();

    public Sichtregel(SichtBereich bereich) {
        this.bereich = bereich;
    }
}
