package org.example.kalkulationsprogramm.service.erfolgsanalyse;

import java.time.LocalDate;

import org.example.kalkulationsprogramm.dto.Projekt.ConversionRateDto;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.springframework.stereotype.Component;

/**
 * Anfragen, aus denen ein Projekt wurde: Projekte des Jahres im Verhältnis zu Projekten plus noch offenen
 * Anfragen des Jahres (beides nach Anlegedatum, als Zählabfrage in der Datenbank).
 */
@Component
public class KonversionRechnung {

    private final AnfrageRepository anfragen;
    private final ProjektRepository projekte;

    public KonversionRechnung(AnfrageRepository anfragen, ProjektRepository projekte) {
        this.anfragen = anfragen;
        this.projekte = projekte;
    }

    public ConversionRateDto fuer(int jahr) {
        LocalDate start = LocalDate.of(jahr, 1, 1);
        LocalDate ende = LocalDate.of(jahr, 12, 31);
        long anzahlAnfragen = anfragen.countByAnlegedatumBetween(start, ende);
        long anzahlProjekte = projekte.countByAnlegedatumBetween(start, ende);
        long gesamt = anzahlProjekte + anzahlAnfragen;
        ConversionRateDto dto = new ConversionRateDto();
        dto.setJahr(jahr);
        dto.setAnfragenGesamt(gesamt);
        dto.setAnfragenZuProjekt(anzahlProjekte);
        dto.setConversionRate(gesamt > 0 ? (anzahlProjekte * 100d) / gesamt : 0d);
        return dto;
    }
}
