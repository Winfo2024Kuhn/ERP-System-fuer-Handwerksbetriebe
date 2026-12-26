package org.example.kalkulationsprogramm.dto.signatur;

/**
 * Zeile der Admin-Übersicht „Wer hat welche Signatur“.
 *
 * @param angepasst der Benutzer hat mindestens eine Angabe selbst festgelegt
 * @param email     Adresse, die in der Signatur steht
 */
public record SignaturBenutzerDto(Long profilId, String name, boolean mitarbeiterZugewiesen, boolean hatPosition,
        boolean hatFoto, boolean angepasst, String email) {
}
