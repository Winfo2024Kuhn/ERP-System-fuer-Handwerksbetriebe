package org.example.kalkulationsprogramm.dto.Organigramm;

import java.util.List;

/** Was sich auf das Blatt ziehen lässt: aktive Mitarbeiter, Abteilungen und Positionen, je nach Name sortiert. */
public record OrganigrammBausteineDto(List<Person> mitarbeiter, List<IdName> abteilungen, List<IdName> positionen) {

    public record Person(Long id, String name, Long positionId, String positionName, List<IdName> abteilungen,
            boolean geschaeftsfuehrung) {
    }
}
