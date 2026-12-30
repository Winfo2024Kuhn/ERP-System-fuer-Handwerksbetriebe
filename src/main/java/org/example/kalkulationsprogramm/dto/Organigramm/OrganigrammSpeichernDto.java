package org.example.kalkulationsprogramm.dto.Organigramm;

/**
 * Body von {@code PUT /api/organigramm}.
 *
 * @param version die zuletzt geladene (0 = noch nichts gespeichert)
 * @param bekannt {@code null} = keine Angabe
 */
public record OrganigrammSpeichernDto(Long version, OrganigrammInhalt inhalt, OrganigrammBekannt bekannt) {
}
