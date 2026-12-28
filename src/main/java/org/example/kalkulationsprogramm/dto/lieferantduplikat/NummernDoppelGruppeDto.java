package org.example.kalkulationsprogramm.dto.lieferantduplikat;

import java.util.List;

/**
 * Belege mit gleichem Lieferanten, gleicher Dokumentart und gleicher Nummer.
 *
 * @param behalteId       der Beleg, der bleibt; {@code null}, wenn die Gruppe von Hand zu prüfen ist
 * @param loescheIds      die Belege, die gelöscht werden; leer, wenn die Gruppe von Hand zu prüfen ist
 * @param anzahlDuplikate Anzahl aller Belege der Gruppe, auch des bleibenden
 * @param dokumentIds     IDs aller Belege der Gruppe, aufsteigend
 * @param grund           warum die Gruppe stehen bleibt (verständlicher Satz), sonst {@code null}
 */
public record NummernDoppelGruppeDto(String dokumentNummer, String typ, String lieferantName, Long behalteId,
        List<Long> loescheIds, int anzahlDuplikate, List<Long> dokumentIds, boolean vonHandPruefen, String grund) {
}
