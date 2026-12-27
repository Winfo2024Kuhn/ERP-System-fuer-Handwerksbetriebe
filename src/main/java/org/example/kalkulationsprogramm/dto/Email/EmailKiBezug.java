package org.example.kalkulationsprogramm.dto.Email;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Zusammenhang einer Mail für die E-Mail-KI. Dient nur dazu, bekannte Namen und Daten vor der KI gegen Beispielwerte zu
 * tauschen; nichts davon geht an die KI oder steht in Antwort oder Fehlertext. Unbekannte IDs bleiben ohne Folge.
 *
 * @param adressen Empfänger und Kopien, gern „Max Mustermann &lt;max@example.org&gt;“
 */
public record EmailKiBezug(Long projektId, Long anfrageId, Long kundeId, Long lieferantId, List<String> adressen) {

    private static final int MAX_ADRESSEN = 50;
    private static final int MAX_ADRESSE_ZEICHEN = 320;

    /** Nie {@code null}; 400 bei zu vielen oder zu langen Adressen. */
    public static EmailKiBezug geprueft(EmailKiBezug bezug) {
        if (bezug == null) {
            return new EmailKiBezug(null, null, null, null, List.of());
        }
        List<String> adressen = bezug.adressen == null ? List.of() : bezug.adressen.stream().filter(a -> a != null && !a.isBlank()).toList();
        if (bezug.adressen != null && bezug.adressen.size() > MAX_ADRESSEN
                || adressen.stream().anyMatch(a -> a.length() > MAX_ADRESSE_ZEICHEN)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Zu viele oder zu lange Empfänger-Adressen.");
        }
        return new EmailKiBezug(bezug.projektId, bezug.anfrageId, bezug.kundeId, bezug.lieferantId, adressen);
    }
}
