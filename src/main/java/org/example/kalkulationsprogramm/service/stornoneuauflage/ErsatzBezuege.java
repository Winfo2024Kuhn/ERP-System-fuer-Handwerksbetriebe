package org.example.kalkulationsprogramm.service.stornoneuauflage;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AusgangsGeschaeftsDokumentResponseDto;
import org.example.kalkulationsprogramm.repository.ErsatzBezug;

/**
 * Trägt „Ersatz für“ / „Ersetzt durch“ in fertige Antwort-DTOs ein („Ersetzt durch“ auch an der
 * Stornorechnung der ersetzten Rechnung). Rein, ohne Spring: Die Bezüge
 * kommen über {@code laden} (im Betrieb {@code AusgangsGeschaeftsDokumentRepository::findeErsatzBezuege})
 * in einer Abfrage für die ganze Liste. Virtuelle Mahn-Einträge (negative IDs) zählen nicht.
 */
public final class ErsatzBezuege {

    private ErsatzBezuege() {
    }

    /** Ergänzt alle DTOs der Liste mit einer Abfrage; ohne echte IDs gibt es keine Abfrage. */
    public static List<AusgangsGeschaeftsDokumentResponseDto> ergaenze(List<AusgangsGeschaeftsDokumentResponseDto> dtos,
            Function<Collection<Long>, List<ErsatzBezug>> laden) {
        Set<Long> ids = dtos.stream()
                .map(AusgangsGeschaeftsDokumentResponseDto::getId)
                .filter(id -> id != null && id > 0)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (ids.isEmpty()) {
            return dtos;
        }
        List<ErsatzBezug> bezuege = laden.apply(ids);
        if (bezuege.isEmpty()) {
            return dtos;
        }
        Map<Long, ErsatzBezug> nachErsatz = bezuege.stream()
                .collect(Collectors.toMap(ErsatzBezug::ersatzId, b -> b, (a, b) -> a));
        Map<Long, ErsatzBezug> nachOriginal = bezuege.stream()
                .collect(Collectors.toMap(ErsatzBezug::originalId, b -> b, (a, b) -> a));
        Map<Long, ErsatzBezug> nachStorno = bezuege.stream()
                .filter(b -> b.stornoId() != null)
                .collect(Collectors.toMap(ErsatzBezug::stornoId, b -> b, (a, b) -> a));
        for (AusgangsGeschaeftsDokumentResponseDto dto : dtos) {
            ErsatzBezug alsErsatz = nachErsatz.get(dto.getId());
            if (alsErsatz != null) {
                dto.setErsatzFuerId(alsErsatz.originalId());
                dto.setErsatzFuerNummer(alsErsatz.originalNummer());
            }
            ErsatzBezug alsOriginal = nachOriginal.getOrDefault(dto.getId(), nachStorno.get(dto.getId()));
            if (alsOriginal != null) {
                dto.setErsetztDurchId(alsOriginal.ersatzId());
                dto.setErsetztDurchNummer(alsOriginal.ersatzNummer());
            }
        }
        return dtos;
    }

    /** Wie {@link #ergaenze(List, Function)} für ein einzelnes Dokument; {@code null} bleibt {@code null}. */
    public static AusgangsGeschaeftsDokumentResponseDto ergaenze(AusgangsGeschaeftsDokumentResponseDto dto,
            Function<Collection<Long>, List<ErsatzBezug>> laden) {
        if (dto != null) {
            ergaenze(List.of(dto), laden);
        }
        return dto;
    }
}
