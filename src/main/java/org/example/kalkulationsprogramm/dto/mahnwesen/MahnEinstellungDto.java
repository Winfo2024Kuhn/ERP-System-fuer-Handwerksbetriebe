package org.example.kalkulationsprogramm.dto.mahnwesen;

/**
 * Automatisches Mahnen, Antwort von {@code /api/firma/mahnverfahren}.
 *
 * @param tageBisZahlungserinnerung Tage nach Fälligkeit der Rechnung
 * @param fristZahlungserinnerung   Frist in Tagen auf der Zahlungserinnerung; danach folgt die 1. Mahnung
 * @param fristErsteMahnung         Frist in Tagen auf der 1. Mahnung; danach folgt die 2. Mahnung
 * @param fristZweiteMahnung        Frist in Tagen auf der 2. Mahnung
 */
public record MahnEinstellungDto(boolean aktiv, int tageBisZahlungserinnerung, int fristZahlungserinnerung,
        int fristErsteMahnung, int fristZweiteMahnung) {
}
