package org.example.kalkulationsprogramm.service.terminkalender;

import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.service.SystemSettingsService;
import org.example.kalkulationsprogramm.service.WerktageRechner;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

/**
 * Die Antwortfrist für Website-Anfragen: gespeicherte Einstellung (Tabelle {@code system_setting}) und das
 * Datum des Rückmelde-Termins. Einzige Stelle für die Schlüssel {@code kalender.anfrage-frist.*}; den Termin
 * legt {@link AnfrageAntwortFristService} an, den Mailtext füllt {@code AnfrageBestaetigungVersandService}.
 */
@Service
@RequiredArgsConstructor
public class AnfrageAntwortFrist {

    static final String AKTIV = "kalender.anfrage-frist.aktiv";
    static final String VON = "kalender.anfrage-frist.von-werktage";
    static final String BIS = "kalender.anfrage-frist.bis-werktage";

    static final int MIN_WERKTAGE = 1;
    static final int MAX_WERKTAGE = 30;
    static final AnfrageFristEinstellung STANDARD = new AnfrageFristEinstellung(true, 3, 4);

    static final String MELDUNG_GRENZEN = "Die Frist muss zwischen 1 und 30 Werktagen liegen.";
    static final String MELDUNG_REIHENFOLGE = "‚Von‘ darf nicht größer als ‚Bis‘ sein.";

    private final SystemSettingsService settings;
    private final WerktageRechner werktageRechner;

    /** Gespeicherte Frist; unlesbare oder unstimmige Werte fallen auf 3–4 Werktage zurück. */
    public AnfrageFristEinstellung einstellung() {
        boolean aktiv = Boolean.parseBoolean(settings.get(AKTIV, String.valueOf(STANDARD.aktiv())).trim());
        Integer von = zahl(settings.get(VON, String.valueOf(STANDARD.vonWerktage())));
        Integer bis = zahl(settings.get(BIS, String.valueOf(STANDARD.bisWerktage())));
        if (von == null || bis == null || von > bis) {
            return new AnfrageFristEinstellung(aktiv, STANDARD.vonWerktage(), STANDARD.bisWerktage());
        }
        return new AnfrageFristEinstellung(aktiv, von, bis);
    }

    /** Datum des Rückmelde-Termins für eine Anfrage, die an {@code eingang} kam (letzter Tag der Frist). */
    public LocalDate datumFuer(LocalDate eingang) {
        return datumFuer(eingang, einstellung().bisWerktage());
    }

    /** Wie {@link #datumFuer(LocalDate)}, mit einer noch nicht gespeicherten Frist (Vorschau). */
    public LocalDate datumFuer(LocalDate eingang, int bisWerktage) {
        pruefeWerktage(bisWerktage);
        return werktageRechner.plusWerktage(eingang, bisWerktage);
    }

    /** Speichert die Frist; gilt nur für neue Anfragen, bestehende Termine bleiben. */
    public void speichere(AnfrageFristEinstellung neu) {
        pruefeWerktage(neu.vonWerktage());
        pruefeWerktage(neu.bisWerktage());
        if (neu.vonWerktage() > neu.bisWerktage()) {
            throw new UngueltigeEingabeException(MELDUNG_REIHENFOLGE);
        }
        settings.save(AKTIV, String.valueOf(neu.aktiv()),
                "Zu jeder Website-Anfrage einen Termin „Rückmeldung“ im Kalender anlegen");
        settings.save(VON, String.valueOf(neu.vonWerktage()),
                "Antwortfrist für Website-Anfragen: frühestens nach so vielen Werktagen");
        settings.save(BIS, String.valueOf(neu.bisWerktage()),
                "Antwortfrist für Website-Anfragen: spätestens nach so vielen Werktagen (Datum des Termins)");
    }

    /** Eingangstag einer Anfrage: Anlegedatum, sonst Tag der Anlage. Grundlage für Termin und Mailtext. */
    public static LocalDate eingang(Anfrage anfrage) {
        if (anfrage.getAnlegedatum() != null) {
            return anfrage.getAnlegedatum();
        }
        return anfrage.getCreatedAt() != null ? anfrage.getCreatedAt().toLocalDate() : LocalDate.now();
    }

    static void pruefeWerktage(int werktage) {
        if (werktage < MIN_WERKTAGE || werktage > MAX_WERKTAGE) {
            throw new UngueltigeEingabeException(MELDUNG_GRENZEN);
        }
    }

    private static Integer zahl(String text) {
        if (text == null) {
            return null;
        }
        try {
            int wert = Integer.parseInt(text.trim());
            return wert >= MIN_WERKTAGE && wert <= MAX_WERKTAGE ? wert : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
