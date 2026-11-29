package org.example.kalkulationsprogramm.service.lohn;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Prüft die produktiven Stunden pro Woche des Geschäftsführers aus dem Mitarbeiter-Formular
 * (Fachregel 11, docs/stundensatz-rechner-api.md). Rein, ohne Spring.
 */
public final class ProduktiveStundenPruefung {

    private static final BigDecimal HOECHSTENS = BigDecimal.valueOf(80);

    private ProduktiveStundenPruefung() {
    }

    /**
     * @param geschaeftsfuehrer nur Geschäftsführer haben den Wert; bei allen anderen immer {@code null}
     * @return geprüfter Wert, auf 2 Nachkommastellen gerundet, oder {@code null} (nicht angegeben)
     */
    public static BigDecimal pruefe(boolean geschaeftsfuehrer, BigDecimal stundenProWoche) {
        if (!geschaeftsfuehrer || stundenProWoche == null) {
            return null;
        }
        if (stundenProWoche.signum() < 0 || stundenProWoche.compareTo(HOECHSTENS) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Die Stunden pro Woche müssen zwischen 0 und 80 liegen.");
        }
        return stundenProWoche.setScale(2, RoundingMode.HALF_UP);
    }
}
