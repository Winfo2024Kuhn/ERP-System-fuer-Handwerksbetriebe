package org.example.kalkulationsprogramm.dto.Bestellung;

import java.util.List;

/**
 * Die Frage „Ist das die neue Version?“ an der Kette der neuen Auftragsbestätigung.
 *
 * @param unterschiede was sich gegenüber der alten geändert hat, z. B. „2 % günstiger“
 * @param gruende      warum das Programm fragt, z. B. „Gleiche Bestellnummer 4711“
 */
public record FassungsVorschlag(DokumentRef neu, DokumentRef alt, List<String> unterschiede, List<String> gruende) {
}
