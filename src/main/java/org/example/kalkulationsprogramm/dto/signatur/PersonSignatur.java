package org.example.kalkulationsprogramm.dto.signatur;

/**
 * Die Signatur eines Benutzers, wie „Meine Signatur“ sie zeigt.
 *
 * @param fotoMoeglich zeigt der Aufbau des Firmenstandards ein Foto?
 * @param vorgabe      automatische Werte aus Mitarbeiter, Postfach und Firmenstandard; nie {@code null}
 * @param eigene       selbst festgelegte Werte; {@code null} = automatisch
 * @param html         aktuelle Signatur; ohne Firmenstandard die bisherige, sonst {@code null}
 */
public record PersonSignatur(Long profilId, boolean firmenstandardVorhanden, boolean mitarbeiterZugewiesen,
        boolean fotoMoeglich, SignaturPerson vorgabe, SignaturPerson eigene, String html) {
}
