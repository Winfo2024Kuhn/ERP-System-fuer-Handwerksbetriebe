package org.example.kalkulationsprogramm.dto.Anfrage;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Bild zu einer Anfrage-Notiz. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AnfrageNotizBildDto {
    private Long id;
    private String url;
    /** Verkleinertes Vorschaubild (max. 300 px) für die Kachelansicht. */
    private String thumbnailUrl;
    private String originalDateiname;
    private String erstelltAm;
}
