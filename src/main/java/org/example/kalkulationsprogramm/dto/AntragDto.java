package org.example.kalkulationsprogramm.dto;

import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag;

/**
 * Antrag eines Mitarbeiters, wie ihn die Admins unter „Urlaubsanträge“ sehen.
 *
 * @param jahresUrlaub      Urlaubstage im Jahr, {@code null} wenn nicht hinterlegt
 * @param rueckzugBeantragt der Mitarbeiter möchte den genehmigten Antrag zurückziehen, ein Admin hat noch nicht entschieden
 */
public record AntragDto(Long id, Long mitarbeiterId, String mitarbeiterName, Integer jahresUrlaub, Urlaubsantrag.Typ typ,
        LocalDate von, LocalDate bis, String bemerkung, Urlaubsantrag.Status status, boolean rueckzugBeantragt) {

    public static AntragDto von(Urlaubsantrag a) {
        Mitarbeiter m = a.getMitarbeiter();
        return new AntragDto(a.getId(), m.getId(), m.getVorname() + " " + m.getNachname(), m.getJahresUrlaub(), a.getTyp(),
                a.getVonDatum(), a.getBisDatum(), a.getBemerkung(), a.getStatus(), a.getRueckzugBeantragtAm() != null);
    }
}
