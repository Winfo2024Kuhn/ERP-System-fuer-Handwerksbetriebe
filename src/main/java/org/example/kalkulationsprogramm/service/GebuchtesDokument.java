package org.example.kalkulationsprogramm.service;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;

/**
 * Ergebnis des Buchens.
 *
 * @param hinweis was der Nutzer danach prüfen muss, z. B. weil eine Gutschrift die Zahlung der Rechnung ändert;
 *                {@code null} = nichts
 */
public record GebuchtesDokument(AusgangsGeschaeftsDokument dokument, String hinweis) {
}
