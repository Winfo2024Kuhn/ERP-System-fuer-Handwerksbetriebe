package org.example.kalkulationsprogramm.service.einordnung;

import java.time.Duration;
import java.time.Instant;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.service.SpamFilterService;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Prüft eine Mail für die automatische Einordnung: Regel-Punkte ({@link SpamFilterService}), Hinweise
 * aus dem Import ({@link ImportHinweise}: Abmelde-Kopfzeile, Spam-Kennzeichnung des Anbieters,
 * Altbestand, siehe {@link #ALTBESTAND_AB_TAGEN}) und Absendername ({@link AbsenderNamePruefung}).
 * Entschieden wird in {@link SpamEntscheidung}. Ändert nichts an der Mail.
 */
@Component
@RequiredArgsConstructor
public class SpamPruefer {

    /**
     * Version der Entscheidungsregel, mit der automatisch eingeordnet wurde. 1 = Regeln + Lernfilter
     * (bis Issue #387), 2 = feste Regeln, Anbieter-Kennzeichnung, Absendername, KI-Prüfung bei unklaren
     * Mails. Gespeichert an jeder automatisch eingeordneten Mail; nichts bewertet alte Mails neu.
     */
    public static final int REGEL_VERSION = 2;

    /**
     * Mails, die der Mailserver vor mehr als so vielen Tagen empfangen hat, sind Altbestand – typisch
     * beim Erstabruf eines neuen Postfachs. Sie bekommen keinen Verdacht und gehen nie an die KI;
     * eindeutiger Spam bleibt Spam ({@link SpamEntscheidung}). Beurteilt beim Import
     * ({@link ImportHinweise#altbestand()}); der Nachlauf ({@link ImportHinweise#KEINE}) kennt die
     * Empfangszeit nicht und macht keinen Altbestand-Sonderfall.
     */
    public static final int ALTBESTAND_AB_TAGEN = 3;

    private final SpamFilterService spamFilterService;

    /** Kategorie, Verdacht und Belege für die Mail. */
    SpamEntscheidung.Ergebnis pruefe(Email email, ImportHinweise hinweise) {
        ImportHinweise h = hinweise == null ? ImportHinweise.KEINE : hinweise;
        SpamFilterService.Bewertung bewertung = spamFilterService.bewerte(email, h.abmeldeKopf());
        boolean namePasstNicht = AbsenderNamePruefung.passtNicht(email.getFromAnzeigename(), email.getFromAddress());
        return SpamEntscheidung.entscheide(bewertung, h.anbieterSpam(), namePasstNicht, h.altbestand());
    }

    /**
     * Altbestand nach der Empfangszeit des Mailservers (IMAP-INTERNALDATE) – nie nach der
     * Date-Kopfzeile, die der Absender selbst setzt. Ohne Empfangszeit gilt die Mail als neu.
     */
    public static boolean istAltbestand(Instant empfangen, Instant jetzt) {
        return empfangen != null && empfangen.isBefore(jetzt.minus(Duration.ofDays(ALTBESTAND_AB_TAGEN)));
    }
}
