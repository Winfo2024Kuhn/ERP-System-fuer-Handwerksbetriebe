package org.example.kalkulationsprogramm.service.verrechnungslohn;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.ZeitkontoVersion;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.DatenLuecke;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.LueckenArt;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.Modus;

import java.time.LocalDate;
import java.util.Map;
import java.util.Set;

/**
 * Was Lohn- und Stunden-Block für einen Mitarbeiter in einem Jahr gemeinsam brauchen.
 *
 * @param versionen    gültige Vertragsversion je Kalendertag des Jahres (fehlender Tag = keine Arbeitszeit hinterlegt)
 * @param ausgeklammert Kalendertage in Krankengeld- oder Wiedereingliederungsphasen
 */
public record MitarbeiterJahr(Mitarbeiter mitarbeiter, int jahr, Modus modus,
                              Map<LocalDate, ZeitkontoVersion> versionen, Set<LocalDate> ausgeklammert) {

    public LocalDate jahresStart() {
        return LocalDate.of(jahr, 1, 1);
    }

    public LocalDate jahresEnde() {
        return LocalDate.of(jahr, 12, 31);
    }

    public String name() {
        return mitarbeiter.getVorname() + " " + mitarbeiter.getNachname();
    }

    /** Eine Datenlücke dieses Mitarbeiters; {@code art} steuert den „Beheben“-Link der Oberfläche. */
    public DatenLuecke luecke(LueckenArt art, String problem) {
        DatenLuecke luecke = new DatenLuecke();
        luecke.setMitarbeiterId(mitarbeiter.getId());
        luecke.setMitarbeiterName(name());
        luecke.setProblem(problem);
        luecke.setArt(art);
        return luecke;
    }
}
