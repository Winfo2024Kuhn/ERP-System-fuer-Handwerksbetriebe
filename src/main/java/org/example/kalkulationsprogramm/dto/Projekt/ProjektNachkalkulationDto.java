package org.example.kalkulationsprogramm.dto.Projekt;

import java.math.BigDecimal;

import org.example.kalkulationsprogramm.service.nachkalkulation.ProjektErgebnis;

/**
 * Ergebnis eines Projekts laut Nachkalkulation (netto, zwei Nachkommastellen). {@code material} und
 * {@code ergebnis} sind {@code null}, wenn der Aufrufer keine Lieferantenrechnungen sehen darf.
 *
 * @param kundenabzuege Skonto und Nachlässe der Kundenrechnungen; im {@code ergebnis} schon abgezogen
 */
public record ProjektNachkalkulationDto(BigDecimal netto, BigDecimal arbeitskosten, BigDecimal material,
        BigDecimal kundenabzuege, BigDecimal ergebnis) {

    /** @param mitMaterial Aufrufer darf Lieferantenrechnungen sehen */
    public static ProjektNachkalkulationDto aus(ProjektErgebnis ergebnis, boolean mitMaterial) {
        return new ProjektNachkalkulationDto(ergebnis.netto(), ergebnis.arbeitskosten(),
                mitMaterial ? ergebnis.material() : null, ergebnis.kundenabzuege(), mitMaterial ? ergebnis.ergebnis() : null);
    }
}
