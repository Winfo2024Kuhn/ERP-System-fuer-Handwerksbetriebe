package org.example.kalkulationsprogramm.dto.Email;

/**
 * Signatur, die beim Schreiben einer Mail unter dem Text steht.
 *
 * @param html fertiges, beim Speichern bereinigtes Signatur-HTML
 */
public record EmailSignaturDto(Long id, String name, String html) {
}
