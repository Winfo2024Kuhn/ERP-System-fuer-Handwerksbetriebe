package org.example.kalkulationsprogramm.service.erfolgsanalyse;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

import org.example.kalkulationsprogramm.repository.BelegausgabenJeMonat;
import org.example.kalkulationsprogramm.repository.BelegausgabenRepository;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * „Kassenbons & Barausgaben“ eines Jahres für die Erfolgsanalyse. Was zählt, entscheidet nur
 * {@link BelegausgabenRepository}; hier wird netto oder brutto gewählt.
 */
@Component
@RequiredArgsConstructor
public class ErfolgsanalyseBelegausgaben {

    private final BelegausgabenRepository belegausgaben;

    /**
     * Summe je Monat, 2 Stellen; Index 1–12 = Monat, Index 0 bleibt leer.
     *
     * @param brutto mit Umsatzsteuer (Kleinunternehmer bekommen keine Vorsteuer zurück)
     */
    public double[] jeMonat(int jahr, boolean brutto) {
        double[] jeMonat = new double[13];
        for (BelegausgabenJeMonat zeile
                : belegausgaben.summeJeMonat(LocalDate.of(jahr, 1, 1), LocalDate.of(jahr, 12, 31))) {
            BigDecimal summe = brutto ? zeile.brutto() : zeile.netto();
            // null = alle Belege des Monats ohne Betrag
            jeMonat[zeile.monat()] = summe == null ? 0d : summe.setScale(2, RoundingMode.HALF_UP).doubleValue();
        }
        return jeMonat;
    }
}
