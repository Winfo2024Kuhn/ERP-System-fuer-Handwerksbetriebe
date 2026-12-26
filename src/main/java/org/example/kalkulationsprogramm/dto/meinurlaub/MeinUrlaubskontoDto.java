package org.example.kalkulationsprogramm.dto.meinurlaub;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.example.kalkulationsprogramm.service.Urlaubskonto;

/** Resturlaub eines Jahres; ohne zugeordneten Mitarbeiter sind alle Werte leer. */
public record MeinUrlaubskontoDto(boolean mitarbeiterZugeordnet, int jahr, BigDecimal verbleibend, BigDecimal ausVorjahrOffen,
        BigDecimal verfallen, LocalDate verfallsdatum) {

    public static MeinUrlaubskontoDto von(int jahr, Urlaubskonto konto) {
        return new MeinUrlaubskontoDto(true, jahr, konto.verbleibend(), konto.ausVorjahrOffen(), konto.verfallen(), konto.verfallsdatum());
    }

    public static MeinUrlaubskontoDto ohneMitarbeiter(int jahr) {
        return new MeinUrlaubskontoDto(false, jahr, null, null, null, null);
    }
}
