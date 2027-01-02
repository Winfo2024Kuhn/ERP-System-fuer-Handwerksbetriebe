package org.example.kalkulationsprogramm.dto.Bestellung;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;

/**
 * Was das Fenster „Rechnung hochladen“ von der Bestellung schon weiß.
 *
 * @param bestellDokumentNummer Nummer der Auftragsbestätigung oder des Lieferscheins, {@code null} = nicht bekannt
 * @param bestellnummer         unsere Bestellnummer laut diesem Papier, {@code null} = nicht bekannt
 */
public record RechnungVorgabeDto(Long lieferantId, String lieferantName, String bestellDokumentNummer,
        LieferantDokumentTyp bestellDokumentTyp, String bestellnummer) {
}
