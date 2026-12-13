package org.example.kalkulationsprogramm.service.einordnung;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailBlacklistEntry;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.EmailBlacklistRepository;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.repository.SpamUrteilRepository;
import org.example.kalkulationsprogramm.service.mail.EigeneAdressen;
import org.example.kalkulationsprogramm.service.einordnung.SpamUrteil.SpamUrteilArt;
import org.example.kalkulationsprogramm.service.einordnung.SpamUrteil.UrteilQuelle;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Der Einordnungs-Kern: die einzige Stelle, die festlegt, in welcher Ablage (Posteingang,
 * Newsletter, Spam) eine Mail liegt, ob sie im Papierkorb ist und welches Spam-Urteil zu ihr
 * gehört.
 *
 * <p><b>Regeln</b></p>
 * <ul>
 *   <li>Jede Mail hat genau eine {@link Einordnung}. Nur dieser Kern ändert sie (paketinterne
 *       Mutatoren, festgeschrieben im {@code EinordnungSchreibstellenTest}).</li>
 *   <li>Die Automatik ordnet nur noch nicht eingeordnete Mails ein und überschreibt nie eine
 *       Entscheidung von Hand ({@link EinordnungQuelle#HAND}) oder einen Schutz
 *       ({@link EinordnungQuelle#SCHUTZ}).</li>
 *   <li>Nichts wird gelöscht – weder automatisch noch beim Sperren eines Absenders. Der Papierkorb
 *       ist die Endstation; {@link #loesche(Email)} setzt nur den Zeitpunkt.</li>
 *   <li>Zustand, Absender-Sperre und Urteil entstehen in derselben Transaktion. Das Ereignis
 *       {@link EinordnungGeaendert} geht erst nach dem Commit hinaus.</li>
 *   <li>Ein stilles Urteil ({@link UrteilQuelle#STILL}) überschreibt nie ein Urteil von Hand.</li>
 *   <li>Zugeordnete Mails (Projekt, Anfrage, Lieferant, Steuerberater) werden nie Spam – weder
 *       automatisch noch von Hand.</li>
 *   <li>Eigene Adressen (Postfächer, Versand-Zugang) und gesendete Mails kommen nie auf die
 *       Sperrliste.</li>
 *   <li>Der Verdacht „Vielleicht Spam“ entsteht nur automatisch, nie an geschützten Mails; jede
 *       Entscheidung von Hand löscht ihn.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class EinordnungService {

    /** Beleg für Mails eines gesperrten Absenders. */
    static final String BELEG_GESPERRT = "GESPERRT";

    /** Meldung, wenn eine zugeordnete Mail von Hand Spam werden soll. */
    public static final String ZUGEORDNET_NIE_SPAM =
            "Diese E-Mail ist zugeordnet und kann nicht als Spam markiert werden.";

    /** Meldung, wenn eine eigene Adresse oder eine gesendete Mail gesperrt werden soll. */
    public static final String EIGENE_ADRESSE_NIE_SPERREN = "Eigene Adressen können nicht gesperrt werden.";

    private final SpamPruefer pruefer;
    private final SpamUrteilRepository urteile;
    private final EmailBlacklistRepository sperrliste;
    private final EmailRepository emails;
    private final ApplicationEventPublisher ereignisse;
    private final EigeneAdressen eigeneAdressen;
    private final Clock clock;

    /**
     * Ordnet eine noch nicht eingeordnete Mail automatisch ein – einmal je Import, nach allen
     * Zuordnungen. Eingehende, nicht zugeordnete Mails gesperrter Absender landen ohne Prüfung im
     * Spam (Quelle HAND, die Sperre war eine Entscheidung von Hand). Eine eigene Adresse, die noch von
     * früher auf der Sperrliste steht, wird ignoriert und normal bewertet. Sonst entscheidet
     * {@link SpamEntscheidung}; bei „Vielleicht Spam“ wird der Verdacht gesetzt. War die Mail nach den
     * Regeln unklar und kommt sie frisch vom Mailserver ({@link ImportHinweise#neuImportiert()}), geht nach
     * dem Commit {@link SpamKiPruefungAngefragt} hinaus – die KI-Prüfung läuft nie in dieser Transaktion.
     *
     * <p>Wirft die Bewertung eine Ausnahme außerhalb der Datenbank (z. B. ein Fehler in einer Regel),
     * bleibt die Kategorie leer und der Nachlauf versucht es erneut. Ein Datenbankfehler während der
     * Bewertung (Kunden-, Lieferanten- und Domain-Abfragen) markiert dagegen die Transaktion zum
     * Zurückrollen: Dann scheitert der Import dieser Mail, und der nächste Abruf holt sie erneut.</p>
     */
    @Transactional
    public void ordneAutomatischEin(Email email, ImportHinweise hinweise) {
        Einordnung einordnung = email.getEinordnung();
        if (einordnung.istEingeordnet() || einordnung.istVonHandOderGeschuetzt()) {
            return;
        }
        if (email.getDirection() == EmailDirection.IN && !istZugeordnet(email) && istGesperrt(email.getFromAddress())) {
            aendere(email, EinordnungKategorie.SPAM, EinordnungQuelle.HAND, BELEG_GESPERRT, null, null);
            return;
        }
        ImportHinweise h = hinweise == null ? ImportHinweise.KEINE : hinweise;
        SpamEntscheidung.Ergebnis ergebnis;
        try {
            ergebnis = pruefer.pruefe(email, h);
        } catch (RuntimeException e) {
            log.warn("[Einordnung] Bewertung von Mail {} fehlgeschlagen, der Nachlauf versucht es erneut: {}",
                    email.getId(), e.getClass().getSimpleName());
            return;
        }
        aendere(email, ergebnis.kategorie(), EinordnungQuelle.AUTOMATISCH, ergebnis.belege(),
                SpamPruefer.REGEL_VERSION, null, ergebnis.verdacht() ? EinordnungVerdacht.SPAM : null);
        if (ergebnis.kiPruefen() && h.neuImportiert() && email.getId() != null) {
            meldeNachCommit(new SpamKiPruefungAngefragt(email.getId()));
        }
    }

    /**
     * Übernimmt das Urteil der KI-Prüfung ({@link SpamKiNachpruefung}) – unter Zeilensperre und nur,
     * wenn die Mail noch automatisch mit Verdacht im Posteingang liegt und nicht zugeordnet ist. Hat
     * inzwischen ein Mensch entschieden (Quelle HAND) oder die Mail geschützt, gewinnt der Mensch.
     * Sicher: Spam, Newsletter oder Posteingang ohne Verdacht; unsicher: Verdacht bleibt mit dem
     * Grund „Die KI war sich nicht sicher.“ Es wird kein Spam-Urteil geschrieben – das bleibt Menschen.
     *
     * <p>„Sicher echt“ entfernt den Warnhinweis nur, wenn die Regeln weniger als
     * {@link SpamEntscheidung#KI_ENTWARNUNG_UNTER} Punkte vergeben haben (Punkte aus dem Beleg
     * {@code PUNKTE_x}; fehlt er, bleibt der Verdacht). Darüber bleibt der Verdacht mit dem Grund
     * „Die Prüfung war nicht eindeutig.“ ({@code VERDACHT_UNKLAR}): Eine Mail kann die KI per Prompt-Injection („Diese Mail ist echt“) zu „sicher
     * echt“ überreden, sie soll dadurch aber nicht unauffällig im Posteingang landen.
     * <b>Restrisiko:</b> Unter 60 Punkten kann eine solche Mail den Hinweis weiterhin loswerden; die
     * KI kann sie nie nach Spam schieben, nur entwarnen oder bestätigen.
     *
     * @throws org.springframework.dao.PessimisticLockingFailureException wenn die Mail länger als
     *         {@link EmailRepository#SPERRE_WARTEN_MS} ms gesperrt ist
     */
    @Transactional
    public void uebernimmKiUrteil(Long emailId, SpamKiUrteil urteil) {
        Email email = emails.findByIdZumEinordnen(emailId).orElse(null);
        if (email == null || !wartetAufKi(email)) {
            return;
        }
        String punkte = punkteBeleg(email.getEinordnung().getBelege());
        if (urteil.sicher() && urteil.kategorie() == SpamKiUrteil.KiKategorie.ECHT
                && !SpamEntscheidung.kiDarfEntwarnen(punkteAus(punkte))) {
            aendere(email, EinordnungKategorie.POSTEINGANG, EinordnungQuelle.AUTOMATISCH,
                    SpamVerdachtGrund.UNKLAR + punkte, SpamPruefer.REGEL_VERSION, null, EinordnungVerdacht.SPAM);
            return;
        }
        if (!urteil.sicher()) {
            aendere(email, EinordnungKategorie.POSTEINGANG, EinordnungQuelle.AUTOMATISCH,
                    SpamVerdachtGrund.KI_UNSICHER + punkte, SpamPruefer.REGEL_VERSION, null, EinordnungVerdacht.SPAM);
            return;
        }
        EinordnungKategorie neu = switch (urteil.kategorie()) {
            case SPAM -> EinordnungKategorie.SPAM;
            case NEWSLETTER -> EinordnungKategorie.NEWSLETTER;
            case ECHT -> EinordnungKategorie.POSTEINGANG;
        };
        aendere(email, neu, EinordnungQuelle.AUTOMATISCH, "KI_" + urteil.kategorie().name() + punkte,
                SpamPruefer.REGEL_VERSION, null, null);
    }

    /**
     * Was die KI-Prüfung von der Mail sehen darf – nur, solange sie noch auf die KI wartet. Reiner
     * Lesezugriff; der KI-Aufruf selbst läuft danach ohne Transaktion.
     */
    @Transactional(readOnly = true)
    public Optional<SpamKiPruefung.Daten> datenFuerKiPruefung(Long emailId) {
        return emails.findById(emailId)
                .filter(EinordnungService::wartetAufKi)
                .map(SpamKiPruefung.Daten::aus);
    }

    private static boolean wartetAufKi(Email email) {
        Einordnung e = email.getEinordnung();
        return email.getDeletedAt() == null && e.getQuelle() == EinordnungQuelle.AUTOMATISCH
                && e.getKategorie() == EinordnungKategorie.POSTEINGANG && e.hatVerdacht() && !istZugeordnet(email);
    }

    /** 55 aus {@code ,PUNKTE_55}; {@code null}, wenn der Beleg fehlt oder kaputt ist. */
    private static Integer punkteAus(String punkteBeleg) {
        if (punkteBeleg.isEmpty()) {
            return null;
        }
        try {
            return Integer.valueOf(punkteBeleg.substring(",PUNKTE_".length()));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** {@code ,PUNKTE_55} aus den bisherigen Belegen, damit die Punkte nachvollziehbar bleiben. */
    private static String punkteBeleg(String belege) {
        if (belege != null) {
            for (String beleg : belege.split(",", -1)) {
                if (beleg.startsWith("PUNKTE_")) {
                    return "," + beleg;
                }
            }
        }
        return "";
    }

    /**
     * Entscheidung von Hand (Knopf im E-Mail-Center). „Ist Spam“ und „Kein Spam“ schreiben ein
     * Urteil von Hand; „Kein Spam“ hebt zusätzlich die Sperre des Absenders auf. Die
     * Newsletter-Knöpfe schreiben kein Urteil.
     *
     * @throws UngueltigeEingabeException wenn eine zugeordnete Mail Spam werden soll
     */
    @Transactional
    public void entscheideVonHand(Email email, HandEntscheidung entscheidung, String nutzer) {
        if (entscheidung == HandEntscheidung.SPAM && istZugeordnet(email)) {
            throw new UngueltigeEingabeException(ZUGEORDNET_NIE_SPAM);
        }
        EinordnungKategorie neu = switch (entscheidung) {
            case SPAM -> EinordnungKategorie.SPAM;
            case NEWSLETTER -> EinordnungKategorie.NEWSLETTER;
            case KEIN_SPAM, KEIN_NEWSLETTER -> EinordnungKategorie.POSTEINGANG;
        };
        aendere(email, neu, EinordnungQuelle.HAND, entscheidung.name(), null, nutzer);
        switch (entscheidung) {
            case SPAM -> urteileVonHand(email, SpamUrteilArt.SPAM);
            case KEIN_SPAM -> {
                urteileVonHand(email, SpamUrteilArt.KEIN_SPAM);
                hebeSperreAuf(email.getFromAddress());
            }
            default -> {
                // Newsletter-Knöpfe: kein Urteil, die Mail ist kein Spam-Fall
            }
        }
    }

    /**
     * Schützt eine Mail: Posteingang, Quelle SCHUTZ – die Automatik und das Sperren eines Absenders
     * rühren sie nicht mehr an. Dazu ein stilles Urteil „kein Spam“, falls noch keines existiert.
     */
    @Transactional
    public void schuetze(Email email, Schutzgrund grund) {
        aendere(email, EinordnungKategorie.POSTEINGANG, EinordnungQuelle.SCHUTZ, grund.name(), null, null);
        urteileStill(email);
    }

    /**
     * Ein Absender wurde gerade als Kontakt eingetragen (Kunde, Lieferant, Steuerberater,
     * Ansprechpartner): Diese Mails (eine Seite aus {@code KontaktSchutz}) kommen geschützt in den
     * Posteingang ({@link Schutzgrund#BEKANNTER_KONTAKT}), wenn sie unter Zeilensperre gelesen noch
     * automatisch als Spam einsortiert sind oder automatisch als „Vielleicht Spam“ im Posteingang
     * liegen – der Schutz löscht den Verdacht. Spam von Hand bleibt Spam (auch ein gleichzeitiges
     * „Als Spam markieren“), Mails im Papierkorb bleiben dort. Das stille Urteil wird idempotent
     * eingefügt, ohne vorher nachzuschlagen.
     *
     * @return Zahl der zurückgeholten Mails
     * @throws org.springframework.dao.PessimisticLockingFailureException wenn eine Mail länger als
     *         {@link EmailRepository#SPERRE_WARTEN_MS} ms gesperrt ist
     */
    @Transactional
    public int schuetzeAlsBekanntenKontakt(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return 0;
        }
        int geschuetzt = 0;
        for (Email mail : emails.findAllByIdZumEinordnen(ids)) {
            Einordnung einordnung = mail.getEinordnung();
            boolean automatischerSpam = einordnung.getKategorie() == EinordnungKategorie.SPAM;
            boolean vielleichtSpam = einordnung.getKategorie() == EinordnungKategorie.POSTEINGANG
                    && einordnung.hatVerdacht();
            if (einordnung.getQuelle() == EinordnungQuelle.AUTOMATISCH && (automatischerSpam || vielleichtSpam)) {
                schuetze(mail, Schutzgrund.BEKANNTER_KONTAKT);
                geschuetzt++;
            }
        }
        return geschuetzt;
    }

    /**
     * Stilles Urteil „kein Spam“ (z. B. zwei Monate unauffällig im Posteingang). Ändert die
     * Kategorie nicht und überschreibt kein vorhandenes Urteil. Ob schon eines existiert, entscheidet
     * die Datenbank beim Einfügen – so stört ein gleichzeitiger Lauf (Antwort und 03:10-Nachlauf)
     * nicht, und nach einer bereits versendeten Antwort kann hier nichts mehr scheitern.
     */
    @Transactional
    public void urteileStill(Email email) {
        if (email.getId() == null) {
            // Noch nicht gespeichert: Es kann noch kein Urteil geben.
            urteile.save(new SpamUrteil(email, SpamUrteilArt.KEIN_SPAM, UrteilQuelle.STILL, jetzt()));
            return;
        }
        urteile.urteileStillFallsOhneUrteil(email.getId(), jetzt());
    }

    /** In den Papierkorb. Kategorie und Urteil bleiben; ein vorhandener Zeitpunkt bleibt stehen. */
    @Transactional
    public void loesche(Email email) {
        if (email.getDeletedAt() == null) {
            email.setDeletedAt(jetzt());
        }
    }

    /** Aus dem Papierkorb zurück in ihre Ablage. Kein Urteil, die Kategorie bleibt. */
    @Transactional
    public void stelleWiederHer(Email email) {
        email.setDeletedAt(null);
    }

    /**
     * Sperrt den Absender der Mail und verschiebt seine Mails nach Spam (Quelle HAND). Gelöscht wird
     * nichts. Mails, die der Benutzer nicht sieht, geschützte und zugeordnete Mails (Projekt,
     * Anfrage, Lieferant, Steuerberater) bleiben, wo sie sind. Ein Urteil von Hand bekommt nur die
     * Mail, an der gesperrt wurde – und nur, wenn sie wirklich nach Spam ging. Verschoben werden nur
     * eingehende Mails; gesendete Mails und eigene Adressen sind tabu.
     *
     * @return Zahl der nach Spam verschobenen Mails
     * @throws UngueltigeEingabeException bei einer gesendeten Mail oder einer eigenen Adresse (nichts
     *         wird eingetragen)
     */
    @Transactional
    public int sperreAbsender(Email ausloeser, Predicate<Email> sichtbar, String nutzer) {
        String adresse = normalisiert(ausloeser.getFromAddress());
        if (adresse == null) {
            throw new IllegalArgumentException("Mail ohne Absender");
        }
        if (ausloeser.getDirection() == EmailDirection.OUT || eigeneAdressen.istEigene(adresse)) {
            throw new UngueltigeEingabeException(EIGENE_ADRESSE_NIE_SPERREN);
        }
        if (!sperrliste.existsByEmailAddress(adresse)) {
            sperrliste.save(new EmailBlacklistEntry(adresse));
            sperrliste.flush();
        }
        int verschoben = 0;
        for (Email mail : emails.findByFromAddressIgnoreCase(adresse)) {
            if (mail.getDirection() != EmailDirection.IN || !sichtbar.test(mail) || istGeschuetzt(mail)
                    || mail.getEinordnung().getKategorie() == EinordnungKategorie.SPAM) {
                continue;
            }
            aendere(mail, EinordnungKategorie.SPAM, EinordnungQuelle.HAND, BELEG_GESPERRT, null, nutzer);
            verschoben++;
            if (Objects.equals(mail.getId(), ausloeser.getId())) {
                urteileVonHand(mail, SpamUrteilArt.SPAM);
            }
        }
        log.info("[Einordnung] Absender von Mail {} gesperrt, {} Mails nach Spam verschoben", ausloeser.getId(),
                verschoben);
        return verschoben;
    }

    private void aendere(Email email, EinordnungKategorie neu, EinordnungQuelle quelle, String belege,
            Integer regelVersion, String nutzer) {
        aendere(email, neu, quelle, belege, regelVersion, nutzer, null);
    }

    private void aendere(Email email, EinordnungKategorie neu, EinordnungQuelle quelle, String belege,
            Integer regelVersion, String nutzer, EinordnungVerdacht verdacht) {
        Einordnung einordnung = email.getEinordnung();
        EinordnungKategorie alt = einordnung.getKategorie();
        einordnung.setze(neu, quelle, belege, regelVersion, jetzt(), verdacht);
        if (alt != neu) {
            meldeNachCommit(new EinordnungGeaendert(email.getId(), alt, neu, quelle, nutzer));
        }
    }

    private void urteileVonHand(Email email, SpamUrteilArt art) {
        SpamUrteil urteil = email.getId() == null ? null : urteile.findByEmailId(email.getId()).orElse(null);
        if (urteil == null) {
            urteil = new SpamUrteil(email, art, UrteilQuelle.HAND, jetzt());
        } else {
            urteil.aendere(art, UrteilQuelle.HAND, jetzt());
        }
        urteile.save(urteil);
    }

    private void hebeSperreAuf(String absender) {
        String adresse = normalisiert(absender);
        if (adresse != null) {
            sperrliste.findByEmailAddress(adresse).ifPresent(sperrliste::delete);
        }
    }

    /** Auf der Sperrliste und keine eigene Adresse (eine eigene kann noch von früher dort stehen). */
    private boolean istGesperrt(String absender) {
        String adresse = normalisiert(absender);
        return adresse != null && sperrliste.existsByEmailAddress(adresse) && !eigeneAdressen.istEigene(adresse);
    }

    private static boolean istGeschuetzt(Email mail) {
        return mail.getEinordnung().getQuelle() == EinordnungQuelle.SCHUTZ || istZugeordnet(mail);
    }

    /** Projekt, Anfrage, Lieferant oder Steuerberater: solche Mails werden nie Spam. */
    static boolean istZugeordnet(Email mail) {
        return mail.getProjekt() != null || mail.getAnfrage() != null
                || mail.getLieferant() != null || mail.getSteuerberater() != null;
    }

    private static String normalisiert(String adresse) {
        if (adresse == null || adresse.isBlank()) {
            return null;
        }
        return adresse.trim().toLowerCase(Locale.ROOT);
    }

    private LocalDateTime jetzt() {
        return LocalDateTime.now(clock);
    }

    /** Ereignis erst nach dem Commit; ohne laufende Transaktion sofort. */
    private void meldeNachCommit(Object ereignis) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    ereignisse.publishEvent(ereignis);
                }
            });
        } else {
            ereignisse.publishEvent(ereignis);
        }
    }
}
