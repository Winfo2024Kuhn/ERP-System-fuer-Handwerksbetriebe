package org.example.kalkulationsprogramm.dto.Email;

/**
 * Anfrage an {@code POST /api/email/ki-antworten} („Antwort schreiben“).
 *
 * @param verlauf    zitierte E-Mail als Klartext, Pflicht
 * @param stichworte was in die Antwort soll, Klartext oder HTML; freiwillig, höchstens 5.000 Zeichen
 * @param betreff    höchstens 500 Zeichen zählen
 * @param bezug      nur zum Austauschen bekannter Namen und Daten vor der KI
 */
public record EmailKiAntwortenRequest(String verlauf, String stichworte, String betreff, EmailKiBezug bezug) {
}
