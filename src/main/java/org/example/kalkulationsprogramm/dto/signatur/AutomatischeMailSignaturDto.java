package org.example.kalkulationsprogramm.dto.signatur;

/**
 * Signatur unter E-Mails, die das Programm selbst verschickt (Mahnungen, Auftragsbestätigungen …).
 *
 * @param eingerichtet {@code false}, wenn es keine gibt oder noch der Platzhalter der Installation drinsteht
 * @param mitFormular  {@code false} = nicht über das Formular entstanden; {@code daten} ist dann ein Vorschlag
 * @param html         aktuelle Signatur, {@code null} wenn nicht eingerichtet
 */
public record AutomatischeMailSignaturDto(boolean eingerichtet, boolean mitFormular, SignaturDaten daten, String html) {
}
