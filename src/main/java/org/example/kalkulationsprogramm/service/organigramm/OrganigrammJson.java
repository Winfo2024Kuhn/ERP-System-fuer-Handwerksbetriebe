package org.example.kalkulationsprogramm.service.organigramm;

import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammAnzeige;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammInhalt;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.ObjectMapper;

/** Die JSON-Spalten von {@code organigramm} und {@code organigramm_stand}. */
@Component
@RequiredArgsConstructor
class OrganigrammJson {

    private final ObjectMapper mapper;

    String schreibe(Object wert) {
        return mapper.writeValueAsString(wert);
    }

    OrganigrammInhalt inhalt(String json) {
        return mapper.readValue(json, OrganigrammInhalt.class);
    }

    OrganigrammMerker merker(String json) {
        return mapper.readValue(json, OrganigrammMerker.class);
    }

    OrganigrammAnzeige stand(String json) {
        return mapper.readValue(json, OrganigrammAnzeige.class);
    }
}
