package org.example.kalkulationsprogramm.service.lohn;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Mitarbeiter.MitarbeiterDto;
import org.example.kalkulationsprogramm.dto.Mitarbeiter.MitarbeiterErstellenDto;

/**
 * Lohnfelder eines Mitarbeiters: Sie sieht und ändert nur, wen {@code LohnZugriff} durchlässt (Admin,
 * Geschäftsführung, Abteilung mit „Löhne sehen“; docs/benutzer/mitarbeiter-lohn.md). Die Handy-App nie.
 * Dazu zählen Stundenlohn, Lohnart mit festem Monatslohn, „keine verkaufbaren Stunden“, das
 * Geschäftsführer-Kennzeichen mit kalkulatorischem Lohn und geldwertem Vorteil sowie die produktiven
 * Stunden pro Woche. Rein, ohne Spring; {@code MitarbeiterService} überträgt die Felder nur mit
 * Lohn-Recht, {@code MitarbeiterController} leert sie in Antworten an alle anderen.
 */
public final class MitarbeiterLohnfelder {

    private MitarbeiterLohnfelder() {
    }

    /**
     * Überträgt alle Lohnfelder aus dem Formular und prüft sie. Erst nach der Beschäftigungsart
     * aufrufen: die Minijob-Grenze hängt davon ab.
     *
     * @param admin nur ein Admin ändert den Geschäftsführer-Haken (er gibt Lohn-, Finanzen- und
     *              Zeiterfassungs-Rechte); sonst gilt der gespeicherte Wert
     */
    public static void uebernehme(MitarbeiterErstellenDto dto, Mitarbeiter entity, boolean admin) {
        entity.setStundenlohn(dto.getStundenlohn());
        MitarbeiterLohnartPruefung.uebernehme(dto, entity);

        boolean geschaeftsfuehrer = admin
                ? Boolean.TRUE.equals(dto.getIstGeschaeftsfuehrer())
                : Boolean.TRUE.equals(entity.getIstGeschaeftsfuehrer());
        entity.setIstGeschaeftsfuehrer(geschaeftsfuehrer);
        if (geschaeftsfuehrer) {
            pruefeGeschaeftsfuehrer(dto);
            entity.setKalkulatorischerLohnMonat(dto.getKalkulatorischerLohnMonat());
            entity.setGeldwertVorteilMonat(dto.getGeldwertVorteilMonat());
        } else {
            entity.setKalkulatorischerLohnMonat(null);
            entity.setGeldwertVorteilMonat(null);
        }
        // Fachregel 11 (docs/stundensatz-rechner-api.md): nur beim Geschäftsführer, sonst leer.
        entity.setProduktiveStundenProWoche(
                ProduktiveStundenPruefung.pruefe(geschaeftsfuehrer, dto.getProduktiveStundenProWoche()));
    }

    /** Leert die Lohnbeträge in einer Antwort an jemanden ohne Lohn-Recht. */
    public static MitarbeiterDto verberge(MitarbeiterDto dto) {
        if (dto == null) {
            return null;
        }
        dto.setStundenlohn(null);
        dto.setFesterMonatslohn(null);
        dto.setMonatslohnAktuell(null);
        dto.setKalkulatorischerLohnMonat(null);
        dto.setGeldwertVorteilMonat(null);
        dto.setProduktiveStundenProWoche(null);
        return dto;
    }

    private static void pruefeGeschaeftsfuehrer(MitarbeiterErstellenDto dto) {
        if (dto.getKalkulatorischerLohnMonat() == null || dto.getKalkulatorischerLohnMonat().signum() < 0) {
            throw new IllegalArgumentException(
                    "Kalkulatorischer Lohn pro Monat ist Pflicht und darf nicht negativ sein, wenn die Person als Geschaeftsfuehrer markiert ist.");
        }
        if (dto.getGeldwertVorteilMonat() != null && dto.getGeldwertVorteilMonat().signum() < 0) {
            throw new IllegalArgumentException("Geldwerte Vorteile pro Monat duerfen nicht negativ sein.");
        }
    }
}
