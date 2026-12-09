package org.example.kalkulationsprogramm.dto.Leistung;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class LeistungDto {
    private Long id;
    private String name;
    private String description;
    private BigDecimal price;
    /** Einheit als Text („m“, „Std“, „km“), nie {@code null}. */
    private String unit;
    private Long folderId;
    private String kategoriePfad;
}
