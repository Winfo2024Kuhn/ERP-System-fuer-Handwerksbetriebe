package org.example.kalkulationsprogramm.dto.Benachrichtigung;

/**
 * Ein Eintrag der Glocke. {@code id} ist eindeutig und stabil (Art und Kennung, z. B. {@code TERMIN:123})
 * und wird zum Erledigen zurückgeschickt.
 *
 * @param art        Aufgabe oder Neuigkeit
 * @param dringend   Aufgabe, die ganz oben stehen soll; bei Neuigkeiten immer {@code false}
 * @param wegklicken was beim Wegklicken passiert
 */
public record BenachrichtigungEintragDto(
        String id,
        String type,
        String title,
        String subtitle,
        String timestamp,
        String link,
        Meldungsart art,
        boolean dringend,
        Wegklicken wegklicken) {

    /** So liefern ihn die Quellen; die letzten drei Felder ergänzt {@code MeldungsEinordnung} an einer Stelle für alle. */
    public BenachrichtigungEintragDto(String id, String type, String title, String subtitle, String timestamp, String link) {
        this(id, type, title, subtitle, timestamp, link, null, false, null);
    }
}
