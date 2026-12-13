package org.example.kalkulationsprogramm.service.einordnung;

import java.util.Set;

import org.example.kalkulationsprogramm.service.SpamFilterService;
import org.example.kalkulationsprogramm.service.SpamFilterService.Bewertung;
import org.example.kalkulationsprogramm.service.SpamFilterService.Grund;

/**
 * Die Entscheidungsregel der automatischen Einordnung (Issue #387), rein und ohne Spring. Der erste
 * Schritt, der greift, entscheidet:
 * <ol>
 *   <li><b>Geschützt</b> (ausgehend, zugeordnet, bekannter Lieferant oder Kunde): Posteingang.</li>
 *   <li><i>Gesperrter Absender</i> – prüft der Kern vorher ({@link EinordnungService}).</li>
 *   <li><b>Anbieter sagt Spam</b> ({@link AnbieterSpamKopfzeilen}): Spam.</li>
 *   <li><b>Regeln eindeutig Spam</b> (ab {@value SpamFilterService#SPAM_AB} Punkten, darunter auch jeder
 *       ausführbare Anhang mit 100 Punkten): Spam.</li>
 *   <li><b>Altbestand</b> (älter als {@value SpamPruefer#ALTBESTAND_AB_TAGEN} Tage, z. B. beim Erstabruf
 *       eines Postfachs): wie bewertet ohne Verdacht und ohne KI; Beleg {@code ALTBESTAND}, wenn der
 *       Verdacht sonst gegriffen hätte.</li>
 *   <li><b>Gefälschter Absendername</b> ({@link AbsenderNamePruefung}): Posteingang mit Verdacht, ohne KI.</li>
 *   <li><b>Regeln unauffällig</b> (unter {@value #UNAUFFAELLIG_UNTER} Punkten) <b>oder Newsletter</b>
 *       (Abmelde-Kopf, Newsletter-Merkmal, bis {@value SpamFilterService#SPAM_AB} Punkte): Posteingang
 *       oder Newsletter wie bewertet.</li>
 *   <li><b>Regeln unklar</b> (dazwischen): Posteingang mit Verdacht; neu importierte Mails prüft danach
 *       die KI ({@link SpamKiNachpruefung}).</li>
 * </ol>
 * Schritt 4 steht bewusst vor Schritt 5: Eine eindeutige Spam-Mail mit falschem Namen (typisches
 * Phishing) geht direkt in den Spam, statt nur einen Hinweis zu bekommen.
 */
public final class SpamEntscheidung {

    /** Unter dieser Punktzahl gilt eine Mail als unauffällig. */
    public static final int UNAUFFAELLIG_UNTER = 40;

    /**
     * Nur unter dieser Punktzahl darf ein sicheres „echt“ der KI den Verdacht entfernen
     * ({@link EinordnungService#uebernimmKiUrteil}); darüber bleibt „Vielleicht Spam“, damit eine
     * Mail die KI nicht per Prompt-Injection zur Entwarnung überreden kann.
     */
    public static final int KI_ENTWARNUNG_UNTER = 60;

    /** Beleg für eine alte Mail beim Erstabruf (siehe {@link SpamPruefer#ALTBESTAND_AB_TAGEN}). */
    static final String ALTBESTAND = "ALTBESTAND";

    /** Beleg, wenn der Mail-Anbieter die Mail als Spam gekennzeichnet hat. */
    static final String ANBIETER_SPAM = "ANBIETER_SPAM";

    private static final Set<Grund> GESCHUETZT = Set.of(Grund.AUSGEHEND, Grund.ZUGEORDNET, Grund.LIEFERANT,
            Grund.KUNDE);

    private SpamEntscheidung() {
    }

    /**
     * @param bewertung       Regel-Bewertung aus {@link SpamFilterService#bewerte}
     * @param anbieterSpam    der Mail-Anbieter hat die Mail als Spam gekennzeichnet
     * @param namePasstNicht  der Absendername passt nicht zur Adresse
     * @param altbestand      alte Mail (Erstabruf eines Postfachs): kein Verdacht, keine KI – klare
     *                        Fälle (Anbieter-Spam, ab {@value SpamFilterService#SPAM_AB} Punkten) bleiben Spam
     */
    public static Ergebnis entscheide(Bewertung bewertung, boolean anbieterSpam, boolean namePasstNicht,
            boolean altbestand) {
        if (GESCHUETZT.contains(bewertung.grund())) {
            return new Ergebnis(EinordnungKategorie.POSTEINGANG, false, bewertung.grund().name(), false);
        }
        String punkte = "PUNKTE_" + (bewertung.punkte() == null ? 0 : bewertung.punkte());
        if (anbieterSpam) {
            return new Ergebnis(EinordnungKategorie.SPAM, false, ANBIETER_SPAM + "," + punkte, false);
        }
        if (bewertung.ergebnis() == SpamFilterService.Ergebnis.SPAM) {
            return new Ergebnis(EinordnungKategorie.SPAM, false, punkte, false);
        }
        boolean unauffaellig = bewertung.punkte() == null || bewertung.punkte() < UNAUFFAELLIG_UNTER;
        if (altbestand) {
            return unauffaellig && !namePasstNicht
                    ? new Ergebnis(kategorie(bewertung.ergebnis()), false, belege(bewertung, punkte), false)
                    : new Ergebnis(kategorie(bewertung.ergebnis()), false, ALTBESTAND + "," + punkte, false);
        }
        if (namePasstNicht) {
            return new Ergebnis(EinordnungKategorie.POSTEINGANG, true,
                    SpamVerdachtGrund.ABSENDERNAME + "," + punkte, false);
        }
        if (unauffaellig || bewertung.ergebnis() == SpamFilterService.Ergebnis.NEWSLETTER) {
            return new Ergebnis(kategorie(bewertung.ergebnis()), false, belege(bewertung, punkte), false);
        }
        return new Ergebnis(EinordnungKategorie.POSTEINGANG, true, SpamVerdachtGrund.UNKLAR + "," + punkte, true);
    }

    /** Darf ein sicheres „echt“ der KI bei diesen Regelpunkten den Verdacht entfernen? Ohne Punkte: nein. */
    public static boolean kiDarfEntwarnen(Integer punkte) {
        return punkte != null && punkte < KI_ENTWARNUNG_UNTER;
    }

    private static EinordnungKategorie kategorie(SpamFilterService.Ergebnis ergebnis) {
        return ergebnis == SpamFilterService.Ergebnis.NEWSLETTER
                ? EinordnungKategorie.NEWSLETTER
                : EinordnungKategorie.POSTEINGANG;
    }

    /** {@code PUNKTE_12} oder mit Newsletter-Grund {@code ABMELDE_KOPF,PUNKTE_12}. */
    private static String belege(Bewertung bewertung, String punkte) {
        return bewertung.grund() == Grund.PUNKTE ? punkte : bewertung.grund().name() + "," + punkte;
    }

    /**
     * @param kategorie Ablage
     * @param verdacht  „Vielleicht Spam“ (nur im Posteingang)
     * @param belege    Beleg-Kürzel, kommagetrennt
     * @param kiPruefen die Regeln waren unklar: eine neu importierte Mail darf die KI nachprüfen
     */
    public record Ergebnis(EinordnungKategorie kategorie, boolean verdacht, String belege, boolean kiPruefen) {
    }
}
