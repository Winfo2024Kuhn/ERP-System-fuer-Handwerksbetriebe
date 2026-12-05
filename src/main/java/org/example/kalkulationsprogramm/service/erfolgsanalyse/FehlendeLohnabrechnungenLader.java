package org.example.kalkulationsprogramm.service.erfolgsanalyse;

import java.time.Clock;
import java.time.YearMonth;

import org.example.kalkulationsprogramm.repository.LohnabrechnungKeinLohnRepository;
import org.example.kalkulationsprogramm.repository.LohnabrechnungRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Lädt für {@link FehlendeLohnabrechnungen} die Daten eines Jahres mit drei gebündelten Abfragen
 * (lohnpflichtige Mitarbeiter, Monate mit Brutto, Kein-Lohn-Vermerke) – nie eine Abfrage je Monat
 * oder Mitarbeiter.
 */
@Component
@RequiredArgsConstructor
public class FehlendeLohnabrechnungenLader {

    private final MitarbeiterRepository mitarbeiterRepository;
    private final LohnabrechnungRepository lohnabrechnungRepository;
    private final LohnabrechnungKeinLohnRepository keinLohnRepository;
    private final Clock clock;

    @Transactional(readOnly = true)
    public FehlendeLohnabrechnungen.Ergebnis fuer(int jahr, Integer bisMonat) {
        return FehlendeLohnabrechnungen.pruefe(jahr, bisMonat, YearMonth.now(clock),
                mitarbeiterRepository.findLohnpflichtige(),
                lohnabrechnungRepository.mitarbeiterMonateMitBrutto(jahr),
                keinLohnRepository.mitarbeiterMonate(jahr));
    }
}
