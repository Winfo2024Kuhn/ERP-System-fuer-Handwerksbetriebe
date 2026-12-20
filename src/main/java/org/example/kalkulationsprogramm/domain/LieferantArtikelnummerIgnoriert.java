package org.example.kalkulationsprogramm.domain;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Eine Artikelnummer eines Lieferanten, die der Betrieb in „Neue Artikelnummern“ bewusst ausgeblendet
 * hat (V471). Die Nummer steht getrimmt und in Großbuchstaben – derselbe Schlüssel wie beim
 * Preisabgleich.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "lieferant_artikelnummer_ignoriert", uniqueConstraints = @UniqueConstraint(
        name = "uk_lieferant_artikelnummer_ignoriert", columnNames = { "lieferant_id", "externe_artikelnummer" }))
public class LieferantArtikelnummerIgnoriert {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "lieferant_id", nullable = false)
    private Long lieferantId;

    @Column(name = "externe_artikelnummer", nullable = false, length = 64)
    private String externeArtikelnummer;

    @Column(name = "ignoriert_am", nullable = false)
    private LocalDateTime ignoriertAm;

    public LieferantArtikelnummerIgnoriert(Long lieferantId, String externeArtikelnummer, LocalDateTime ignoriertAm) {
        this.lieferantId = lieferantId;
        this.externeArtikelnummer = externeArtikelnummer;
        this.ignoriertAm = ignoriertAm;
    }
}
