package org.example.kalkulationsprogramm.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag;

/**
 * Ein Mitarbeiter möchte einen genehmigten Antrag zurückziehen; ein Admin entscheidet.
 *
 * @param schonBegonnen der erste Tag ist heute oder vorbei – beim Genehmigen wird trotzdem der ganze Zeitraum storniert
 */
public record RueckzugsanfrageDto(Long id, Long mitarbeiterId, String mitarbeiterName, Urlaubsantrag.Typ typ, LocalDate von,
        LocalDate bis, String bemerkung, LocalDateTime rueckzugBeantragtAm, boolean schonBegonnen) {

    public static RueckzugsanfrageDto von(Urlaubsantrag a, LocalDate heute) {
        Mitarbeiter m = a.getMitarbeiter();
        return new RueckzugsanfrageDto(a.getId(), m.getId(), m.getVorname() + " " + m.getNachname(), a.getTyp(), a.getVonDatum(),
                a.getBisDatum(), a.getBemerkung(), a.getRueckzugBeantragtAm(), !a.getVonDatum().isAfter(heute));
    }
}
