package org.example.kalkulationsprogramm.service.lohn;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.Lohnabrechnung;
import org.example.kalkulationsprogramm.dto.LohnabrechnungDto;
import org.example.kalkulationsprogramm.repository.LohnabrechnungFassungRepository;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Lohnabrechnungen für die Oberfläche: {@link LohnabrechnungDto#aus} plus die Zahl der früheren
 * Fassungen. Für Listen eine einzige Zählabfrage, nicht eine je Abrechnung. In einer Transaktion
 * aufrufen (Mitarbeiter und Steuerberater werden gelesen).
 */
@Component
@RequiredArgsConstructor
public class LohnabrechnungAnzeige {

    private final LohnabrechnungFassungRepository fassungRepository;

    public LohnabrechnungDto dto(Lohnabrechnung abrechnung) {
        LohnabrechnungDto dto = LohnabrechnungDto.aus(abrechnung);
        if (abrechnung.getId() != null) {
            dto.setAnzahlFassungen((int) fassungRepository.countByLohnabrechnungId(abrechnung.getId()));
        }
        return dto;
    }

    public List<LohnabrechnungDto> dtos(List<Lohnabrechnung> abrechnungen) {
        if (abrechnungen.isEmpty()) {
            return List.of();
        }
        List<Long> ids = abrechnungen.stream().map(Lohnabrechnung::getId).toList();
        Map<Long, Integer> anzahl = new HashMap<>();
        for (Object[] zeile : fassungRepository.anzahlJeAbrechnung(ids)) {
            anzahl.put((Long) zeile[0], ((Number) zeile[1]).intValue());
        }
        return abrechnungen.stream().map(a -> {
            LohnabrechnungDto dto = LohnabrechnungDto.aus(a);
            dto.setAnzahlFassungen(anzahl.getOrDefault(a.getId(), 0));
            return dto;
        }).toList();
    }
}
