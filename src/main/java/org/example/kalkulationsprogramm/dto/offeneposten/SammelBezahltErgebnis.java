package org.example.kalkulationsprogramm.dto.offeneposten;

/**
 * Antwort von {@code POST /api/offene-posten/eingang/bezahlt-sammel}: wie viele Rechnungen jetzt als
 * bezahlt gelten und wie viele übersprungen wurden (schon bezahlt, nicht sichtbar, inzwischen gesperrt).
 */
public record SammelBezahltErgebnis(int anzahl, int uebersprungen) {
}
