package org.example.kalkulationsprogramm.dto.Organigramm;

/** Body von {@code POST /api/organigramm/staende/{id}/wiederherstellen}, wie {@link OrganigrammSpeichernDto} ohne Inhalt. */
public record OrganigrammWiederherstellenDto(Long version, OrganigrammBekannt bekannt) {
}
