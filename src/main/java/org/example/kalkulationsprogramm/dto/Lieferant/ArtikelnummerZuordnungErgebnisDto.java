package org.example.kalkulationsprogramm.dto.Lieferant;

import java.math.BigDecimal;

/**
 * Antwort auf das Zuordnen einer neuen Artikelnummer.
 *
 * @param zugeordnet       {@code true}, wenn die Nummer gespeichert wurde (am Artikel bei diesem Lieferanten); bei
 *                         {@code false} bleibt sie in der Liste offen
 * @param preisUebernommen {@code true}, wenn der aktuelle Preis dieses Lieferanten aus den Belegen neu gesetzt wurde
 * @param neuerPreis       der neue Preis je Verrechnungseinheit, sonst {@code null}
 * @param hinweis          Satz für den Nutzer, warum kein Preis übernommen wurde, sonst {@code null}
 */
public record ArtikelnummerZuordnungErgebnisDto(boolean zugeordnet, boolean preisUebernommen, BigDecimal neuerPreis, String hinweis) {
}
