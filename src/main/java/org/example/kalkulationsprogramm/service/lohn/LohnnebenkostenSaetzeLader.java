package org.example.kalkulationsprogramm.service.lohn;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.SvSatz;
import org.example.kalkulationsprogramm.domain.SvSatzTyp;
import org.example.kalkulationsprogramm.repository.SvSatzRepository;
import org.example.kalkulationsprogramm.service.bgbescheid.BgSatzRegel;
import org.example.kalkulationsprogramm.service.bgbescheid.BgSatzRegelLader;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Lädt die {@link LohnnebenkostenSaetze} eines Jahres: Sozialversicherungs-Sätze zum 1. Januar
 * (fehlt ein Satz, gilt 0 %) und den BG-Satz des Jahres nach {@code BgSatzRegel} (Beitragsbescheide,
 * eigener Satz, Gewerk) samt Beitrag laut Bescheid des Jahres – eine Abfrage der Bescheide. Einmal je
 * Jahr aufrufen, nicht je Person.
 */
@Component
@RequiredArgsConstructor
public class LohnnebenkostenSaetzeLader {

    private final SvSatzRepository svSatzRepository;
    private final BgSatzRegelLader bgSatzRegelLader;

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
        BgSatzRegel bg = bgSatzRegelLader.lade();
        return new LohnnebenkostenSaetze(sv, bg.fuerJahr(jahr), bg.beitragLautBescheid(jahr));
    }

    private BigDecimal prozent(SvSatzTyp typ, LocalDate stichtag) {
        return svSatzRepository.findFirstBySatzTypAndGueltigAbLessThanEqualOrderByGueltigAbDesc(typ, stichtag)
                .map(SvSatz::getProzent)
                .orElse(BigDecimal.ZERO);
    }
}
