package org.example.kalkulationsprogramm.service.einordnung;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Email;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Verschieben per Drag &amp; Drop oder Knopf („In den Posteingang“, „Ist Spam“ …) – übersetzt das
 * Ziel-Ordner-Wort der Oberfläche in Befehle an den {@link EinordnungService}. Gelöscht wird nichts.
 *
 * <ul>
 *   <li>{@code inbox}: aus dem Papierkorb zurück; Spam wird „Kein Spam“ (Urteil von Hand, Sperre
 *       aufgehoben), Newsletter wird „Kein Newsletter“.</li>
 *   <li>{@code spam}: zurück aus dem Papierkorb und „Ist Spam“ (Urteil von Hand). Zugeordnete Mails
 *       (Projekt, Anfrage, Lieferant, Steuerberater) werden nie Spam und still übergangen.</li>
 *   <li>{@code newsletter}: zurück aus dem Papierkorb und „Ist Newsletter“ (kein Urteil).</li>
 *   <li>{@code trash}: in den Papierkorb (nur der Zeitpunkt, die Ablage bleibt).</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class OrdnerVerschiebung {

    /** Ziel-Ordner, wie die Oberfläche sie schickt. */
    public enum Ziel {
        INBOX("inbox"),
        TRASH("trash"),
        SPAM("spam"),
        NEWSLETTER("newsletter");

        private final String wort;

        Ziel(String wort) {
            this.wort = wort;
        }

        /** Ziel zum Wort der Oberfläche; leer bei unbekanntem Wort. */
        public static Optional<Ziel> von(String wort) {
            return Arrays.stream(values()).filter(z -> z.wort.equals(wort)).findFirst();
        }
    }

    private final EinordnungService kern;

    /**
     * Verschiebt die Mails (der Aufrufer hat sie schon auf sichtbare gefiltert).
     *
     * @return Zahl der verschobenen Mails (ohne still übergangene)
     */
    @Transactional
    public int verschiebe(List<Email> mails, Ziel ziel, String nutzer) {
        int verschoben = 0;
        for (Email mail : mails) {
            if (ziel == Ziel.SPAM && EinordnungService.istZugeordnet(mail)) {
                continue;
            }
            verschoben++;
            switch (ziel) {
                case TRASH -> kern.loesche(mail);
                case INBOX -> inDenPosteingang(mail, nutzer);
                case SPAM -> {
                    kern.stelleWiederHer(mail);
                    kern.entscheideVonHand(mail, HandEntscheidung.SPAM, nutzer);
                }
                case NEWSLETTER -> {
                    kern.stelleWiederHer(mail);
                    kern.entscheideVonHand(mail, HandEntscheidung.NEWSLETTER, nutzer);
                }
            }
        }
        return verschoben;
    }

    private void inDenPosteingang(Email mail, String nutzer) {
        if (mail.getDeletedAt() != null) {
            kern.stelleWiederHer(mail);
        }
        EinordnungKategorie kategorie = mail.getEinordnung().getKategorie();
        if (kategorie == EinordnungKategorie.SPAM) {
            kern.entscheideVonHand(mail, HandEntscheidung.KEIN_SPAM, nutzer);
        } else if (kategorie != EinordnungKategorie.POSTEINGANG) {
            kern.entscheideVonHand(mail, HandEntscheidung.KEIN_NEWSLETTER, nutzer);
        }
    }
}
