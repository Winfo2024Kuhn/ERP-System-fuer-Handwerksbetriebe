package org.example.kalkulationsprogramm.dto.Lieferant;

import java.math.BigDecimal;

/**
 * Vorschlag, zu welchem Artikel eine neue Artikelnummer gehört.
 *
 * @param bisherigeArtikelnummer Nummer, unter der der Lieferant den Artikel bisher führt
 * @param aktuellerPreis         aktueller Preis dieses Lieferanten je Verrechnungseinheit
 * @param verrechnungseinheit    Enum-Name der Einheit des Artikels (z. B. {@code KILOGRAMM}), {@code null} = keine
 */
public record ArtikelVorschlagDto(Long artikelId, String artikelName, String bisherigeArtikelnummer,
        BigDecimal aktuellerPreis, String verrechnungseinheit) {
}
