package org.example.kalkulationsprogramm.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import java.math.BigDecimal;

@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Leistung {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String bezeichnung;

    @Column(columnDefinition = "TEXT")
    private String beschreibung;

    /**
     * Frei eingegebene Einheit („Std“, „km“, „psch“, „Sack“), höchstens
     * {@link org.example.kalkulationsprogramm.util.LeistungEinheit#MAX_LAENGE} Zeichen (V463).
     * Bereinigt und vorbelegt über {@code util/LeistungEinheit}. Auswertungen rechnen nicht damit,
     * sondern mit der {@link Verrechnungseinheit} des Ordners.
     */
    @Column(nullable = false, length = 20)
    private String einheit;

    @Column(precision = 19, scale = 2)
    private BigDecimal preis;

    @ManyToOne(fetch = FetchType.LAZY)
    private Produktkategorie kategorie;
}
