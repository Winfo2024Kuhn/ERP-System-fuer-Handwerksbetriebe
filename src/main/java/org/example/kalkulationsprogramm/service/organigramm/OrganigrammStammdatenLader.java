package org.example.kalkulationsprogramm.service.organigramm;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MitarbeiterPosition;
import org.example.kalkulationsprogramm.dto.Organigramm.IdName;
import org.example.kalkulationsprogramm.repository.AbteilungRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterPositionRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.service.organigramm.OrganigrammStammdaten.Person;
import org.example.kalkulationsprogramm.util.NamensReihenfolge;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/** Lädt Mitarbeiter (nur Menschen), Abteilungen und Positionen in genau drei Abfragen. */
@Component
@RequiredArgsConstructor
class OrganigrammStammdatenLader {

    private final MitarbeiterRepository mitarbeiter;
    private final AbteilungRepository abteilungen;
    private final MitarbeiterPositionRepository positionen;

    OrganigrammStammdaten laden() {
        return new OrganigrammStammdaten(mitarbeiter.findMenschen().stream().map(OrganigrammStammdatenLader::person).toList(),
                abteilungen.findAll().stream().map(a -> new IdName(a.getId(), a.getName())).toList(),
                positionen.findAll().stream().map(p -> new IdName(p.getId(), p.getName())).toList());
    }

    private static Person person(Mitarbeiter m) {
        MitarbeiterPosition position = m.getPosition();
        String name = Stream.of(m.getVorname(), m.getNachname()).filter(n -> n != null && !n.isBlank())
                .map(String::strip).collect(Collectors.joining(" "));
        List<IdName> gehoertZu = m.getAbteilungen().stream().map(a -> new IdName(a.getId(), a.getName()))
                .sorted((a, b) -> NamensReihenfolge.vergleiche(a.name(), b.name())).toList();
        // Leer zählt als aktiv, wie in der Mitarbeiter-Übersicht
        return new Person(m.getId(), name, !Boolean.FALSE.equals(m.getAktiv()), m.getNichtAktivSeit(),
                position == null ? null : position.getId(), position == null ? null : position.getName(), gehoertZu,
                Boolean.TRUE.equals(m.getIstGeschaeftsfuehrer()));
    }
}
