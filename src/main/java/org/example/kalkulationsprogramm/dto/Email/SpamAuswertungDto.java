package org.example.kalkulationsprogramm.dto.Email;

/**
 * Spam-Auswertung der letzten {@code tage} Tage (heute eingeschlossen) – nur Zahlen, keine Mails.
 *
 * @param istSpamVonHand      Mails, die jemand von Hand als Spam markiert hat
 * @param keinSpamVonHand     Mails, die jemand von Hand als „kein Spam“ markiert hat
 * @param automatischSpam     Mails, die die Prüfung selbst in den Spam gelegt hat (Regeln oder KI)
 * @param kiPruefungen        Aufrufe der KI-Spam-Prüfung
 * @param vielleichtSpamOffen Mails, die jetzt mit „Vielleicht Spam“ im Posteingang liegen (ohne Zeitraum)
 */
public record SpamAuswertungDto(
        int tage,
        long istSpamVonHand,
        long keinSpamVonHand,
        long automatischSpam,
        long kiPruefungen,
        long vielleichtSpamOffen) {
}
