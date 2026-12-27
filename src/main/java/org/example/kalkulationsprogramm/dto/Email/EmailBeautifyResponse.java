package org.example.kalkulationsprogramm.dto.Email;

import java.util.List;

/**
 * Antwort von {@code POST /api/email/beautify}.
 *
 * @param body           bereinigtes HTML des neu formulierten Texts; Tabellen, Bilder und gesperrte Blöcke unverändert. Leer,
 *                       wenn nichts zu formulieren war oder die KI etwas weggelassen hat
 * @param fehlendePunkte was die KI auch nach einer Nachfrage weggelassen hat, im Original; höchstens 5 zu je 200 Zeichen
 */
public record EmailBeautifyResponse(String body, List<String> fehlendePunkte) {

    public static EmailBeautifyResponse fertig(String body) {
        return new EmailBeautifyResponse(body, List.of());
    }
}
