package org.example.kalkulationsprogramm.mapper;

import org.example.kalkulationsprogramm.domain.LieferantAnsprechpartner;
import org.example.kalkulationsprogramm.dto.Lieferant.LieferantAnsprechpartnerDto;
import org.example.kalkulationsprogramm.dto.Lieferant.LieferantAnsprechpartnerKurzDto;

/** DTOs der Lieferanten-Ansprechpartner; die gemeinsamen Felder kommen aus {@link AnsprechpartnerMapper}. */
public final class LieferantAnsprechpartnerMapper {

    private LieferantAnsprechpartnerMapper() {
    }

    public static LieferantAnsprechpartnerDto toDto(LieferantAnsprechpartner a) {
        LieferantAnsprechpartnerDto dto = new LieferantAnsprechpartnerDto();
        dto.setId(a.getId());
        AnsprechpartnerMapper.fuelle(a, dto);
        return dto;
    }

    /** Kurzform für die Handy-App. */
    public static LieferantAnsprechpartnerKurzDto toKurzDto(LieferantAnsprechpartner a) {
        return new LieferantAnsprechpartnerKurzDto(a.getId(), AnsprechpartnerMapper.anzeigename(a), a.getAufgabe(),
                a.getTelefon(), a.getMobiltelefon(), a.getEmail());
    }
}
