package org.example.kalkulationsprogramm.service.leistungsdatum;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

import org.example.kalkulationsprogramm.domain.AusgangsDokumentStand;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Tag oder Zeitraum, in dem die Arbeit ausgeführt wurde (§ 14 UStG). Einzige Stelle, die das
 * Leistungsdatum eines Ausgangsdokuments prüft, überträgt und als Text schreibt.
 *
 * <p>{@code von} ist der Tag oder der Beginn, {@code bis} das Ende ({@code null} = einzelner Tag);
 * beide {@code null} = nichts eingetragen ({@link #LEER}).</p>
 */
public record Leistungszeitraum(LocalDate von, LocalDate bis) {

    public static final Leistungszeitraum LEER = new Leistungszeitraum(null, null);

    static final String BEGINN_FEHLT = "Bitte auch den Beginn der Arbeiten eintragen.";
    static final String ENDE_VOR_BEGINN = "Das Ende der Arbeiten liegt vor dem Beginn. Bitte die Daten prüfen.";
    static final String UNLESBAR = "Das Leistungsdatum ist ungültig. Bitte neu eintragen.";

    private static final DateTimeFormatter ANZEIGE = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    /** Ein einzelner Tag; {@code null} = nichts eingetragen. */
    public static Leistungszeitraum tag(LocalDate tag) {
        return tag == null ? LEER : new Leistungszeitraum(tag, null);
    }

    /**
     * Eingabe des Nutzers: Ende gleich Beginn wird zum einzelnen Tag, Daten in der Zukunft sind erlaubt.
     *
     * @throws ResponseStatusException 400, wenn der Beginn fehlt oder das Ende davor liegt
     */
    public static Leistungszeitraum geprueft(LocalDate von, LocalDate bis) {
        if (bis == null || bis.equals(von)) {
            return tag(von);
        }
        if (von == null) {
            throw ungueltig(BEGINN_FEHLT);
        }
        if (bis.isBefore(von)) {
            throw ungueltig(ENDE_VOR_BEGINN);
        }
        return new Leistungszeitraum(von, bis);
    }

    /** Wie {@link #geprueft}, aus ISO-Texten ({@code 2026-12-15}); leer = nicht eingetragen, unlesbar = 400. */
    public static Leistungszeitraum ausText(String von, String bis) {
        return geprueft(lies(von), lies(bis));
    }

    public static Leistungszeitraum von(AusgangsGeschaeftsDokument dokument) {
        return new Leistungszeitraum(dokument.getLeistungsdatum(), dokument.getLeistungsdatumBis());
    }

    public static Leistungszeitraum von(AusgangsDokumentStand stand) {
        return new Leistungszeitraum(stand.getLeistungsdatum(), stand.getLeistungsdatumBis());
    }

    /** Schreibt beide Felder; {@link #LEER} löscht den Eintrag. */
    public void setzeAn(AusgangsGeschaeftsDokument dokument) {
        dokument.setLeistungsdatum(von);
        dokument.setLeistungsdatumBis(bis);
    }

    public void setzeAn(AusgangsDokumentStand stand) {
        stand.setLeistungsdatum(von);
        stand.setLeistungsdatumBis(bis);
    }

    public boolean istLeer() {
        return von == null;
    }

    /** Dieser Wert oder, wenn nichts eingetragen ist, der Ersatztag (Rechnungsdatum). */
    public Leistungszeitraum oderTag(LocalDate ersatz) {
        return istLeer() ? tag(ersatz) : this;
    }

    /** „15.12.2026“, „01.12.2026 bis 15.12.2026“ oder leer, wenn nichts eingetragen ist. */
    public String text() {
        if (istLeer()) {
            return "";
        }
        return bis == null ? ANZEIGE.format(von) : ANZEIGE.format(von) + " bis " + ANZEIGE.format(bis);
    }

    private static LocalDate lies(String iso) {
        if (iso == null || iso.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(iso.trim());
        } catch (DateTimeException e) {
            throw ungueltig(UNLESBAR);
        }
    }

    private static ResponseStatusException ungueltig(String meldung) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, meldung);
    }
}
