package org.example.kalkulationsprogramm.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

public class SachkontoDto {

    private SachkontoDto() {}

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Response {
        private Long id;
        private String nummer;
        private String bezeichnung;
        private String kontoTyp;
        private String beschreibung;
        private boolean aktiv;
        private int sortierung;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UpsertRequest {
        private String nummer;
        private String bezeichnung;
        private String kontoTyp;
        private String beschreibung;
        private Boolean aktiv;
        private Integer sortierung;
    }
}
