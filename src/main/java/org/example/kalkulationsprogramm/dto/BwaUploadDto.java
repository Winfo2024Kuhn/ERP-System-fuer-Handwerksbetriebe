package org.example.kalkulationsprogramm.dto;

import lombok.Data;
import org.example.kalkulationsprogramm.domain.BwaDokumentArt;
import org.example.kalkulationsprogramm.domain.BwaHerkunft;
import org.example.kalkulationsprogramm.domain.BwaKontenrahmen;
import org.example.kalkulationsprogramm.domain.BwaLeseQuelle;
import org.example.kalkulationsprogramm.domain.BwaLeseStatus;
import org.example.kalkulationsprogramm.domain.BwaTyp;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Eine BWA für die Oberfläche (docs/stundensatz-rechner-api.md, Abschnitt „BWA“). */
@Data
public class BwaUploadDto {
    private Long id;
    private Integer jahr;
    private Integer monat;
    private BwaTyp typ;
    private BwaDokumentArt dokumentArt;
    private boolean zaehltFuerStundensatz;
    private BwaLeseStatus leseStatus;
    private BwaLeseQuelle leseQuelle;
    private BwaKontenrahmen kontenrahmen;
    private String originalDateiname;
    /** {@code null} bei einer von Hand angelegten BWA ohne Datei. */
    private String pdfUrl;
    private LocalDateTime uploadDatum;
    private BwaHerkunft herkunft;
    private String steuerberaterName;
    /** Summe der Zeilen: kumuliert, sonst Monat. */
    private BigDecimal summeKosten = BigDecimal.ZERO;
    private long anzahlZeilen;
    /** Nur bei {@code GET /api/bwa/{id}} und nach Hochladen/Neu lesen befüllt. */
    private List<BwaPositionDto> positionen = new ArrayList<>();
}
