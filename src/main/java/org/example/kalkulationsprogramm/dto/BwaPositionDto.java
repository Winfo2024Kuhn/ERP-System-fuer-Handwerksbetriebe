package org.example.kalkulationsprogramm.dto;

import lombok.Data;
import org.example.kalkulationsprogramm.domain.BwaKostengruppe;
import org.example.kalkulationsprogramm.domain.BwaLeseQuelle;

import java.math.BigDecimal;

/** Eine Kostenzeile einer BWA. */
@Data
public class BwaPositionDto {
    private Long id;
    private String kontonummer;
    private String bezeichnung;
    private BigDecimal betragMonat;
    private BigDecimal betragKumuliert;
    private BwaKostengruppe kostengruppe;
    private String kostengruppeName;
    private BwaLeseQuelle quelle;
    private boolean manuellGeaendert;
}
