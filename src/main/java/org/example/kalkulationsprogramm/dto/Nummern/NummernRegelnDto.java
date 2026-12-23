package org.example.kalkulationsprogramm.dto.Nummern;

import java.util.List;

/** Alle drei Nummernkreise in fester Reihenfolge (AUFTRAG, DOKUMENT, ANFRAGE), darum ohne Seiten. */
public record NummernRegelnDto(List<NummernRegelDto> regeln) {
}
