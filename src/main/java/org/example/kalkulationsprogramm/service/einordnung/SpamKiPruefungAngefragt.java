package org.example.kalkulationsprogramm.service.einordnung;

/**
 * Eine frisch importierte Mail war nach den Regeln unklar und liegt mit „Vielleicht Spam“ im
 * Posteingang. Geht nach dem Commit des Imports hinaus; {@link SpamKiNachpruefung} lässt sie dann im
 * Hintergrund von der KI prüfen.
 */
public record SpamKiPruefungAngefragt(Long emailId) {
}
