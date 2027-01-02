package org.example.kalkulationsprogramm.dto.mahnwesen;

import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;

/**
 * Mahnung zum Drucken: Adresse der aktuellen PDF, Briefdatum, neue Zahlungsfrist und Druckdatum.
 *
 * @param url        ändert sich, wenn „Druck vorbereiten“ den Brief erneuert hat
 * @param faelligkeitsdatum Ende der Frist auf dem Brief; {@code null}, solange er weder gedruckt noch gemailt ist
 * @param gedrucktAm {@code null} = noch nicht gedruckt
 */
public record MahnungDruckDto(Long id, String url, LocalDate rechnungsdatum, LocalDate faelligkeitsdatum,
        LocalDate gedrucktAm)
{
    public static MahnungDruckDto von(ProjektGeschaeftsdokument mahnung)
    {
        return new MahnungDruckDto(mahnung.getId(), "/api/dokumente/" + mahnung.getGespeicherterDateiname(),
                mahnung.getRechnungsdatum(), mahnung.getFaelligkeitsdatum(), mahnung.getGedrucktAm());
    }
}
