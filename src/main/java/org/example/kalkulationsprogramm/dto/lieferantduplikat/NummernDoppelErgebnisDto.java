package org.example.kalkulationsprogramm.dto.lieferantduplikat;

import java.util.List;

/**
 * Ergebnis beim Löschen der doppelten Belege.
 *
 * @param geloescht        Anzahl gelöschter Belege
 * @param uebersprungen    Anzahl stehen gelassener Gruppen
 * @param gruppenBereinigt Anzahl der Gruppen, in denen gelöscht wurde
 * @param vonHandPruefen   die stehen gelassenen Gruppen mit Grund
 */
public record NummernDoppelErgebnisDto(String message, int geloescht, int uebersprungen, int gruppenBereinigt,
        List<NummernDoppelGruppeDto> vonHandPruefen) {
}
