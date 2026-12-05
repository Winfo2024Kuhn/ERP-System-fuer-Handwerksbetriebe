package org.example.kalkulationsprogramm.service.lohn;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.SvSatz;
import org.example.kalkulationsprogramm.domain.SvSatzTyp;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;
import org.example.kalkulationsprogramm.repository.SvSatzRepository;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Lädt die {@link LohnnebenkostenSaetze} eines Jahres: Sozialversicherungs-Sätze zum 1. Januar
 * (fehlt ein Satz, gilt 0 %) und den BG-Satz der Firma. Einmal je Jahr aufrufen, nicht je Person.
 */
@Component
@RequiredArgsConstructor
public class LohnnebenkostenSaetzeLader {

    private static final long FIRMA_ID = 1L;

    private final SvSatzRepository svSatzRepository;
    private final FirmeninformationRepository firmeninformationRepository;

    public LohnnebenkostenSaetze fuerJahr(int jahr) {
        LocalDate stichtag = LocalDate.of(jahr, 1, 1);
        SvSaetze sv = new SvSaetze(
                prozent(SvSatzTyp.KV_GESAMT, stichtag),
                prozent(SvSatzTyp.PV_GESAMT, stichtag),
                prozent(SvSatzTyp.RV_GESAMT, stichtag),
                prozent(SvSatzTyp.AV_GESAMT, stichtag),
                prozent(SvSatzTyp.MINIJOB_AG_KV, stichtag),
                prozent(SvSatzTyp.MINIJOB_AG_RV, stichtag),
                prozent(SvSatzTyp.MINIJOB_AG_PAUSCHALSTEUER, stichtag),
                prozent(SvSatzTyp.U1_UMLAGE, stichtag),
                prozent(SvSatzTyp.U2_UMLAGE, stichtag),
                prozent(SvSatzTyp.INSOLVENZGELDUMLAGE, stichtag));
        BigDecimal bg = LohnnebenkostenSaetze.bgSatz(firmeninformationRepository.findById(FIRMA_ID).orElse(null));
        return new LohnnebenkostenSaetze(sv, bg);
    }

    private BigDecimal prozent(SvSatzTyp typ, LocalDate stichtag) {
        return svSatzRepository.findFirstBySatzTypAndGueltigAbLessThanEqualOrderByGueltigAbDesc(typ, stichtag)
                .map(SvSatz::getProzent)
                .orElse(BigDecimal.ZERO);
    }
}
