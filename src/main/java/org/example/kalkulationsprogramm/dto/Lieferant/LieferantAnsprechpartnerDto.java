package org.example.kalkulationsprogramm.dto.Lieferant;

import org.example.kalkulationsprogramm.dto.ansprechpartner.AnsprechpartnerFelderDto;

import lombok.Getter;
import lombok.Setter;

/**
 * Ansprechpartner eines Lieferanten für den Reiter „Ansprechpartner“
 * ({@code GET/POST/PUT /api/lieferanten/{lieferantId}/ansprechpartner}).
 */
@Getter
@Setter
public class LieferantAnsprechpartnerDto extends AnsprechpartnerFelderDto {
    private Long id;
}
