package org.example.kalkulationsprogramm.service.bgbescheid;

import org.example.kalkulationsprogramm.repository.BgBeitragsbescheidRepository;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Lädt die {@link BgSatzRegel}: die Zahlen aller Bescheide (eine Zeile je Kalenderjahr, also höchstens
 * einige Dutzend – eine kleine Abfrage) und die Firmeninformation (eigener Satz, Gewerk).
 */
@Component
@RequiredArgsConstructor
public class BgSatzRegelLader {

    private static final long FIRMA_ID = 1L;

    private final BgBeitragsbescheidRepository bescheidRepository;
    private final FirmeninformationRepository firmeninformationRepository;

    public BgSatzRegel lade() {
        return BgSatzRegel.aus(bescheidRepository.alleWerte(),
                firmeninformationRepository.findById(FIRMA_ID).orElse(null));
    }
}
