package org.example.kalkulationsprogramm.dto.bgbescheid;

import java.math.BigDecimal;

/**
 * Was die KI aus einem Bescheid gelesen hat; speichert nichts. Fehlende Werte sind {@code null}.
 *
 * @param kiVerfuegbar {@code false}, wenn für „Lohnabrechnungen auslesen“ keine KI eingerichtet ist
 * @param hinweis      Satz für den Nutzer oder {@code null}
 */
public record BgBescheidVorschlagDto(boolean kiVerfuegbar, Integer jahr, BigDecimal beitrag, BigDecimal lohnsumme,
        String hinweis) {
}
