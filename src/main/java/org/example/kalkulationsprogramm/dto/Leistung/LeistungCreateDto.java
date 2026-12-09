package org.example.kalkulationsprogramm.dto.Leistung;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class LeistungCreateDto {
    private String name;
    private String description;
    private BigDecimal price;
    /**
     * Freie Einheit, optional. Leer = Kurzform der Ordner-Einheit, ohne Ordner „Stk“; alte
     * Enum-Namen („LAUFENDE_METER“) werden zur Kurzform. Höchstens 20 Zeichen, sonst 400.
     */
    private String unit;
    private Long folderId;
}
