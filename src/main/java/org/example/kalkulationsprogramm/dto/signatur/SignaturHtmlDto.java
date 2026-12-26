package org.example.kalkulationsprogramm.dto.signatur;

import java.util.List;

/** Fertiges Signatur-HTML für Vorschau und Auswahl. */
public record SignaturHtmlDto(String html) {

    /** Beispiel eines Aufbaus für die Auswahlkacheln. */
    public record Aufbau(String id, String html) {
    }

    /** Geprüftes eigenes HTML; {@code hinweise} sind verständliche Sätze für den Admin. */
    public record Geprueft(String html, List<String> hinweise) {
    }

    /** Anfrage mit den Angaben einer Signatur (Vorschau, Vorlage aus Aufbau, Signatur für automatische E-Mails). */
    public record Anfrage(SignaturDaten daten) {
    }
}
