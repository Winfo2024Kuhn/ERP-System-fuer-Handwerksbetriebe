package org.example.kalkulationsprogramm.dto.Skonto;

import java.math.BigDecimal;

import org.example.kalkulationsprogramm.service.skonto.SkontoHerkunft;
import org.example.kalkulationsprogramm.service.skonto.SkontoVorgaben;

/** Skonto, das für ein neues Dokument ohne Vorgänger gilt; ohne Skonto sind beide Werte {@code null}. */
public record KundenSkontoDto(BigDecimal prozent, Integer tage, SkontoHerkunft herkunft) {

    public static KundenSkontoDto aus(SkontoVorgaben.Vorgabe vorgabe) {
        return new KundenSkontoDto(vorgabe.skonto().prozent(), vorgabe.skonto().tage(), vorgabe.herkunft());
    }
}
