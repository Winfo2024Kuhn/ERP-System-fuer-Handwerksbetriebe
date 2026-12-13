package org.example.kalkulationsprogramm.service.einordnung;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.service.SpamFilterService;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Übergangs-Prüfer: übersetzt die Bewertung des bisherigen {@link SpamFilterService} (gleiche
 * Regeln, gleiche Schwellen) in Kategorie und Beleg-Kürzel. Wird mit der neuen Erkennung aus
 * Prüfern und Entscheidungsregel ersetzt.
 */
@Component
@RequiredArgsConstructor
public class UebergangsPruefer {

    /** Version der Entscheidungsregel, mit der automatisch eingeordnet wurde. */
    public static final int REGEL_VERSION = 1;

    private final SpamFilterService spamFilterService;

    /** Kategorie und Belege für die Mail; ändert nichts an der Mail. */
    Ergebnis pruefe(Email email, boolean abmeldeKopf) {
        SpamFilterService.Bewertung bewertung = spamFilterService.bewerte(email, abmeldeKopf);
        return new Ergebnis(kategorie(bewertung.ergebnis()), belege(bewertung));
    }

    private static EinordnungKategorie kategorie(SpamFilterService.Ergebnis ergebnis) {
        return switch (ergebnis) {
            case SPAM -> EinordnungKategorie.SPAM;
            case NEWSLETTER -> EinordnungKategorie.NEWSLETTER;
            case KEIN_SPAM -> EinordnungKategorie.POSTEINGANG;
        };
    }

    /** {@code PUNKTE_92}, {@code ABMELDE_KOPF,PUNKTE_12} oder nur der Grund (z. B. {@code LIEFERANT}). */
    private static String belege(SpamFilterService.Bewertung bewertung) {
        String punkte = bewertung.punkte() == null ? null : "PUNKTE_" + bewertung.punkte();
        if (bewertung.grund() == SpamFilterService.Grund.PUNKTE) {
            return punkte;
        }
        return punkte == null ? bewertung.grund().name() : bewertung.grund().name() + "," + punkte;
    }

    /** Kategorie und Beleg-Kürzel (kommagetrennt). */
    public record Ergebnis(EinordnungKategorie kategorie, String belege) {
    }
}
