package org.example.kalkulationsprogramm.dto.lieferantduplikat;

import java.util.List;

/**
 * Was das Löschen der doppelten Belege tun würde.
 *
 * @param duplikateGesamt       Anzahl der Belege, die gelöscht würden
 * @param gruppenVonHandPruefen Anzahl der Gruppen, die stehen bleiben
 */
public record NummernDoppelVorschauDto(String message, int duplikateGesamt, int gruppenVonHandPruefen,
        List<NummernDoppelGruppeDto> gruppen) {
}
