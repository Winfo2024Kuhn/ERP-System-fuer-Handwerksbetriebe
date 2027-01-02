package org.example.kalkulationsprogramm.service;

import org.example.kalkulationsprogramm.domain.Beleg;

/**
 * Ergebnis eines Kassen-Stornos.
 *
 * @param hinweis was der Nutzer danach prüfen muss; {@code null} = nichts
 */
public record Stornobuchung(Beleg gegenbuchung, String hinweis) {
}
