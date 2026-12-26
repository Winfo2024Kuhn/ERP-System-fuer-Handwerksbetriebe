package org.example.kalkulationsprogramm.dto.signatur;

import java.util.stream.Stream;

/**
 * Die persönlichen Angaben einer Signatur. Als eigene Angaben eines Benutzers heißt {@code null} „automatisch“ und
 * {@code ""} „bewusst leer“; als Vorgabe ist nie etwas {@code null}.
 */
public record SignaturPerson(String name, String position, String abteilung, String telefon, String mobil, String email,
        String fotoUrl) {

    /** Nichts selbst festgelegt. */
    public static final SignaturPerson AUTOMATISCH = new SignaturPerson(null, null, null, null, null, null, null);

    /** Hat der Benutzer mindestens eine Angabe selbst festgelegt? */
    public boolean angepasst() {
        return Stream.of(name, position, abteilung, telefon, mobil, email, fotoUrl).anyMatch(wert -> wert != null);
    }
}
