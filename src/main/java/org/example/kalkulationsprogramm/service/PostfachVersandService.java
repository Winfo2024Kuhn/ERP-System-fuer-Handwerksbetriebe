package org.example.kalkulationsprogramm.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.example.email.EmailService;
import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailAbsender;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.EmailPostfachZuordnung;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.repository.EmailAbsenderRepository;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.service.mail.PostfachZugang;
import org.example.kalkulationsprogramm.service.mail.PostfachZugangService;
import org.example.kalkulationsprogramm.service.mail.SentMailArchiver;
import org.example.kalkulationsprogramm.util.EmailThreadTeilnehmer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.SendFailedException;
import jakarta.mail.internet.AddressException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Entscheidet, über welches Postfach eine Mail aus dem E-Mail-Center rausgeht, und
 * baut den passenden Versand (SMTP-Zugang, Absender, Gesendet-Kopie).
 *
 * <ul>
 *   <li>Antwort/Weiterleitung: fest das Postfach, in dem die Original-Mail ankam
 *       ({@link #antwortPostfach(Email)}).</li>
 *   <li>Rechnung, Mahnung, Angebot, AB: das Postfach für Geschäftsdokumente.</li>
 *   <li>Neue Mail: das gewählte Postfach, sonst das eigene, sonst das Hauptpostfach. Das
 *       Postfach für Geschäftsdokumente ist dafür nicht wählbar ({@link #istFreiWaehlbar}).</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PostfachVersandService {

    /** Obergrenze für Sammel-Mails – darüber sperrt der Anbieter das Postfach gern als Spam-Schleuder. */
    public static final int MAX_EINZELVERSAND_EMPFAENGER = 50;

    private final EmailAbsenderRepository postfachRepository;
    private final FrontendUserProfileRepository frontendUserProfileRepository;
    private final PostfachZugangService postfachZugangService;
    private final SystemSettingsService systemSettingsService;
    private final SentMailArchiver sentMailArchiver;

    /**
     * Fertiger Versand: Dienst mit Zugang und Gesendet-Kopie, Absender-Adresse und das
     * Postfach, dem die gespeicherte Mail zugeordnet wird ({@code null} ohne Postfächer).
     */
    public record Versand(EmailService dienst, String absenderAdresse, EmailAbsender postfach) {
    }

    // ==================== Postfach bestimmen ====================

    /**
     * Postfach für eine neue Mail.
     *
     * @throws IllegalArgumentException gewähltes Postfach unbekannt, ausgeschaltet, auslaufend oder
     *                                  das Postfach für Rechnungen &amp; Mahnungen
     */
    @Transactional(readOnly = true)
    public EmailAbsender postfachFuerNeueMail(Long gewaehltesPostfachId, Long frontendUserId,
            boolean geschaeftsdokument) {
        if (geschaeftsdokument) {
            Optional<EmailAbsender> rechnung = postfachRepository
                    .findFirstByFuerGeschaeftsdokumenteTrueAndAktivTrueOrderByIdAsc();
            if (rechnung.isPresent()) {
                return rechnung.get();
            }
            return hauptpostfach().orElse(null);
        }
        if (gewaehltesPostfachId != null) {
            EmailAbsender gewaehlt = postfachRepository.findById(gewaehltesPostfachId)
                    .filter(EmailAbsender::isAktiv)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Dieses Postfach gibt es nicht (mehr) oder es ist ausgeschaltet. Bitte ein anderes wählen."));
            if (gewaehlt.isLaeuftAus()) {
                throw new IllegalArgumentException("Dieses Postfach läuft aus. Bitte ein anderes Postfach wählen.");
            }
            if (!istFreiWaehlbar(gewaehlt)) {
                throw new IllegalArgumentException("Über das Postfach für Rechnungen & Mahnungen gehen nur Dokumente "
                        + "aus dem Dokument-Editor raus. Bitte ein anderes Postfach wählen.");
            }
            return gewaehlt;
        }
        return eigenesPostfach(frontendUserId)
                .or(this::hauptpostfach)
                .or(() -> postfachRepository.findFirstByAktivTrueOrderBySortierungAscIdAsc())
                .orElse(null);
    }

    /**
     * Darf man dieses Postfach im E-Mail-Center als Absender wählen? Nicht das Postfach für Rechnungen
     * &amp; Mahnungen – darüber gehen nur Dokumente aus dem Dokument-Editor raus, automatisch. Außer es
     * ist zugleich das Hauptpostfach.
     */
    public static boolean istFreiWaehlbar(EmailAbsender postfach) {
        return !postfach.isFuerGeschaeftsdokumente() || postfach.isHauptpostfach();
    }

    /**
     * Eigenes, aktives Postfach eines Benutzers. Ein auslaufendes zählt nicht (dann Hauptpostfach),
     * das Postfach für Rechnungen &amp; Mahnungen auch nicht – sonst gingen seine normalen Mails darüber.
     */
    @Transactional(readOnly = true)
    public Optional<EmailAbsender> eigenesPostfach(Long frontendUserId) {
        if (frontendUserId == null) {
            return Optional.empty();
        }
        return frontendUserProfileRepository.findById(frontendUserId)
                .map(FrontendUserProfile::getEmailAbsender)
                .filter(p -> p.isAktiv() && !p.isLaeuftAus() && istFreiWaehlbar(p));
    }

    /**
     * Postfach, aus dem eine Antwort oder Weiterleitung auf {@code email} rausgeht –
     * fest, ohne Auswahl. Wie {@link #antwortPostfachFuer} für jemanden, der alles sieht und
     * kein eigenes Postfach hat.
     *
     * @return {@code null} nur, wenn es gar kein Postfach gibt
     */
    @Transactional(readOnly = true)
    public EmailAbsender antwortPostfach(Email email) {
        return antwortPostfachFuer(email, PostfachSichtbarkeit.ALLES, null);
    }

    /**
     * Postfach, aus dem eine Antwort oder Weiterleitung auf {@code email} für einen bestimmten
     * Benutzer rausgeht – fest, ohne Auswahl. Genau dieses Postfach zeigt die Detailansicht als
     * festen Absender an.
     *
     * <ul>
     *   <li>Es zählen nur Postfächer der Mail, die der Benutzer sieht (Admin: alle) und über die
     *       geantwortet wird: Das Postfach für Rechnungen und Mahnungen ist ein reines
     *       Ausgangspostfach und kommt nie in Frage – außer es ist zugleich das Hauptpostfach.
     *       Ein auslaufendes Postfach (z. B. alte T-Online-Adresse) ebenfalls nicht.</li>
     *   <li>Darunter: eigene gesendete Mail – das Postfach, aus dem sie rausging; Eingang – das
     *       Postfach aus dem „An“, sonst aus dem „CC“, sonst das Hauptpostfach, sonst das erste.</li>
     *   <li>Mail aus der Zeit vor den Postfächern: Postfach mit der Absender-Adresse (Ausgang),
     *       sonst das Hauptpostfach.</li>
     *   <li>Ist das ermittelte Postfach ausgeschaltet: das Hauptpostfach.</li>
     *   <li>Kommt keins der Postfächer der Mail in Frage: Lag sie in einem auslaufenden Postfach,
     *       das Hauptpostfach (die Kunden sollen die neue Adresse lernen); sonst das eigene
     *       Postfach, sonst das Hauptpostfach.</li>
     * </ul>
     *
     * @param sichtbarkeit    was der Benutzer sieht; {@code null} = alles
     * @param eigenesPostfach eigenes Postfach des Benutzers ({@link #eigenesPostfach(Long)}), einmal je
     *                        Anfrage geladen – Listen fragen es so nicht pro Zeile ab
     * @return {@code null} nur, wenn es gar kein Postfach gibt
     */
    @Transactional(readOnly = true)
    public EmailAbsender antwortPostfachFuer(Email email, PostfachSichtbarkeit sichtbarkeit, EmailAbsender eigenesPostfach) {
        PostfachSichtbarkeit sicht = sichtbarkeit == null ? PostfachSichtbarkeit.ALLES : sichtbarkeit;
        java.util.function.Predicate<EmailAbsender> erlaubt =
                p -> p != null && istAntwortPostfach(p) && sicht.siehtPostfach(p);
        // Liegt die Mail nur in Postfächern, die nicht in Frage kommen (fremd oder rechnungen@),
        // geht es über das eigene Postfach – nicht stillschweigend übers Hauptpostfach.
        List<EmailAbsender> herkunft = herkunftsPostfaecher(email);
        boolean keinsKommtInFrage = !herkunft.isEmpty() && herkunft.stream().noneMatch(erlaubt);
        if (!keinsKommtInFrage) {
            EmailAbsender postfach = antwortPostfachOhnePruefung(email, erlaubt);
            if (postfach != null && erlaubt.test(postfach)) {
                // Ein ausgeschaltetes Postfach verschickt nichts mehr – dann übers Hauptpostfach.
                return postfach.isAktiv() ? postfach : hauptpostfach().orElse(null);
            }
        }
        if (herkunft.stream().anyMatch(p -> p.isLaeuftAus() && sicht.siehtPostfach(p))) {
            return hauptpostfach().orElse(null);
        }
        return Optional.ofNullable(eigenesPostfach).filter(p -> p.isAktiv() && !p.isLaeuftAus() && istFreiWaehlbar(p))
                .or(this::hauptpostfach).orElse(null);
    }

    /**
     * Wird über dieses Postfach geantwortet? Nicht über das reine Rechnungs-Ausgangspostfach
     * (außer es ist zugleich das Hauptpostfach) und nicht über ein auslaufendes Postfach.
     */
    static boolean istAntwortPostfach(EmailAbsender postfach) {
        return !postfach.isLaeuftAus() && istFreiWaehlbar(postfach);
    }

    /**
     * Postfächer, in denen die Mail liegt; bei alten Ausgangsmails ohne Zuordnung das Postfach
     * mit ihrer Absender-Adresse.
     */
    private List<EmailAbsender> herkunftsPostfaecher(Email email) {
        if (email == null) {
            return List.of();
        }
        if (email.getPostfachZuordnungen() != null && !email.getPostfachZuordnungen().isEmpty()) {
            return email.getPostfachZuordnungen().stream()
                    .map(EmailPostfachZuordnung::getPostfach)
                    .filter(p -> p != null)
                    .toList();
        }
        if (email.getDirection() == EmailDirection.OUT) {
            return postfachMitAdresse(email.getFromAddress()).map(List::of).orElse(List.of());
        }
        return List.of();
    }

    private EmailAbsender antwortPostfachOhnePruefung(Email email, java.util.function.Predicate<EmailAbsender> zulassen) {
        if (email == null) {
            return hauptpostfach().orElse(null);
        }
        List<EmailAbsender> postfaecher = email.getPostfachZuordnungen() == null ? List.of()
                : email.getPostfachZuordnungen().stream()
                        .sorted(Comparator.comparing(EmailPostfachZuordnung::getId,
                                Comparator.nullsLast(Comparator.naturalOrder())))
                        .map(EmailPostfachZuordnung::getPostfach)
                        .filter(p -> p != null && zulassen.test(p))
                        .toList();

        if (email.getDirection() == EmailDirection.OUT) {
            if (!postfaecher.isEmpty()) {
                return postfaecher.get(0);
            }
            Optional<EmailAbsender> absender = postfachMitAdresse(email.getFromAddress());
            if (absender.isPresent() && !zulassen.test(absender.get())) {
                // Ging über ein Postfach raus, das nicht in Frage kommt: eigenes bzw. Hauptpostfach.
                return null;
            }
            return absender.or(this::hauptpostfach).orElse(null);
        }

        if (postfaecher.isEmpty()) {
            return hauptpostfach().orElse(null);
        }
        Optional<EmailAbsender> imAn = erstesMitAdresseIn(postfaecher, email.getRecipient());
        if (imAn.isPresent()) {
            return imAn.get();
        }
        Optional<EmailAbsender> imCc = erstesMitAdresseIn(postfaecher, email.getCc());
        if (imCc.isPresent()) {
            return imCc.get();
        }
        return postfaecher.stream().filter(EmailAbsender::isHauptpostfach).findFirst()
                .orElse(postfaecher.get(0));
    }

    // ==================== Versand bauen ====================

    /**
     * Versand über ein Postfach.
     *
     * <ul>
     *   <li>Postfach mit eigenem Zugang: dessen SMTP, Gesendet-Kopie in dessen Posteingang.</li>
     *   <li>Reine Absender-Adresse ohne Zugang: über das Hauptpostfach mit dieser
     *       Adresse als Absender – wie vor den Postfächern.</li>
     *   <li>{@code null} (gar kein Postfach): Standard-Konto aus den Einstellungen.</li>
     * </ul>
     */
    @Transactional(readOnly = true)
    public Versand versandUeber(EmailAbsender postfach) {
        if (postfach == null) {
            SystemSettingsService.MailKonto konto = systemSettingsService.getStandardMailKonto();
            EmailService dienst = dienst(konto, konto.fromName())
                    .mitSentKopie(sentMailArchiver.fuer(systemSettingsService.getStandardImapZugang()));
            return new Versand(dienst, konto.fromAddress(), null);
        }
        PostfachZugang zugang = postfachZugangService.zugangVon(postfach);
        if (zugang.hatVersandZugang()) {
            SystemSettingsService.MailKonto konto = zugang.mailKonto();
            EmailService dienst = dienst(konto, anzeigenameOder(postfach, systemSettingsService.getMailAbsenderName()))
                    .mitSentKopie(sentMailArchiver.fuer(zugang.imapZugang()));
            return new Versand(dienst, postfach.getEmailAdresse(), postfach);
        }
        SystemSettingsService.MailKonto standard = systemSettingsService.getStandardMailKonto();
        EmailService dienst = dienst(standard, anzeigenameOder(postfach, standard.fromName()))
                .mitSentKopie(sentMailArchiver.fuer(systemSettingsService.getStandardImapZugang()));
        return new Versand(dienst, postfach.getEmailAdresse(), postfach);
    }

    // ==================== Einzelversand ====================

    /** Eine einzelne Sendung an genau einen Empfänger; liefert z. B. die gespeicherte Mail. */
    @FunctionalInterface
    public interface Einzelsendung<T> {
        T sendeAn(String empfaenger) throws Exception;
    }

    public record Fehlschlag(String adresse, String grund) {
    }

    public record EinzelversandErgebnis<T>(List<T> verschickt, List<Fehlschlag> fehlgeschlagen) {
    }

    /**
     * Prüft die Empfängerliste für eine Sammel-Mail.
     *
     * @return bereinigte Empfänger (getrimmt, ohne Leere und ohne Doppelte)
     * @throws IllegalArgumentException mit Meldung in Handwerker-Sprache
     */
    public List<String> pruefeEinzelversand(List<String> empfaenger, List<String> cc) {
        if (cc != null && cc.stream().anyMatch(a -> a != null && !a.isBlank())) {
            throw new IllegalArgumentException("Beim einzelnen Verschicken bitte keine Kopie-Empfänger eintragen.");
        }
        List<String> bereinigt = new ArrayList<>();
        Set<String> gesehen = new java.util.HashSet<>();
        if (empfaenger != null) {
            for (String adresse : empfaenger) {
                if (adresse == null || adresse.isBlank()) {
                    continue;
                }
                String getrimmt = adresse.trim();
                if (gesehen.add(getrimmt.toLowerCase(Locale.ROOT))) {
                    bereinigt.add(getrimmt);
                }
            }
        }
        if (bereinigt.isEmpty()) {
            throw new IllegalArgumentException("Bitte mindestens einen Empfänger angeben.");
        }
        if (bereinigt.size() > MAX_EINZELVERSAND_EMPFAENGER) {
            throw new IllegalArgumentException("Höchstens " + MAX_EINZELVERSAND_EMPFAENGER
                    + " Empfänger pro Sammel-Mail.");
        }
        return bereinigt;
    }

    /**
     * Schickt jedem Empfänger eine eigene Mail. Ein Fehler bei einem Empfänger hält die
     * anderen nicht auf. Schlägt die Anmeldung am Postfach fehl, wird nicht weiter
     * probiert – jeder weitere Versuch würde genauso scheitern und kann das Postfach
     * sperren lassen.
     */
    public <T> EinzelversandErgebnis<T> versendeEinzeln(List<String> empfaenger, Einzelsendung<T> sendung) {
        List<T> verschickt = new ArrayList<>();
        List<Fehlschlag> fehlgeschlagen = new ArrayList<>();
        String abbruchGrund = null;
        for (String adresse : empfaenger) {
            if (abbruchGrund != null) {
                fehlgeschlagen.add(new Fehlschlag(adresse, abbruchGrund));
                continue;
            }
            try {
                verschickt.add(sendung.sendeAn(adresse));
            } catch (Exception e) {
                String grund = fehlerGrund(e);
                fehlgeschlagen.add(new Fehlschlag(adresse, grund));
                // Bewusst ohne Adresse geloggt (DSGVO).
                log.warn("[Einzelversand] Versand an einen Empfänger fehlgeschlagen: {}", e.getClass().getSimpleName());
                if (istAnmeldeFehler(e)) {
                    abbruchGrund = grund;
                }
            }
        }
        return new EinzelversandErgebnis<>(verschickt, fehlgeschlagen);
    }

    /** Verständlicher Grund für die Ergebnis-Anzeige. */
    static String fehlerGrund(Throwable e) {
        if (istAnmeldeFehler(e)) {
            return "Anmeldung am Postfach fehlgeschlagen";
        }
        Throwable t = e;
        while (t != null) {
            if (t instanceof AddressException) {
                return "Adresse ungültig";
            }
            if (t instanceof SendFailedException) {
                return "Empfänger vom Mail-Server abgelehnt";
            }
            t = t.getCause();
        }
        return "Versand fehlgeschlagen";
    }

    private static boolean istAnmeldeFehler(Throwable e) {
        Throwable t = e;
        while (t != null) {
            if (t instanceof AuthenticationFailedException) {
                return true;
            }
            t = t.getCause();
        }
        return false;
    }

    // ==================== intern ====================

    private Optional<EmailAbsender> hauptpostfach() {
        return postfachRepository.findFirstByHauptpostfachTrueOrderByIdAsc().filter(EmailAbsender::isAktiv);
    }

    private Optional<EmailAbsender> postfachMitAdresse(String adresse) {
        if (adresse == null || adresse.isBlank()) {
            return Optional.empty();
        }
        Set<String> gesucht = EmailThreadTeilnehmer.adressen(adresse);
        return postfachRepository.findAllByOrderBySortierungAscIdAsc().stream()
                .filter(p -> p.getEmailAdresse() != null
                        && gesucht.contains(p.getEmailAdresse().trim().toLowerCase(Locale.ROOT)))
                .findFirst();
    }

    private static Optional<EmailAbsender> erstesMitAdresseIn(List<EmailAbsender> postfaecher, String kopfzeile) {
        if (kopfzeile == null || kopfzeile.isBlank()) {
            return Optional.empty();
        }
        Set<String> adressen = EmailThreadTeilnehmer.adressen(kopfzeile).stream()
                .map(a -> a.toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());
        return postfaecher.stream()
                .filter(p -> p.getEmailAdresse() != null
                        && adressen.contains(p.getEmailAdresse().trim().toLowerCase(Locale.ROOT)))
                .findFirst();
    }

    private static String anzeigenameOder(EmailAbsender postfach, String ersatz) {
        return postfach.getAnzeigename() != null && !postfach.getAnzeigename().isBlank()
                ? postfach.getAnzeigename()
                : ersatz;
    }

    /** Eigene Methode, damit Tests den Dienst ohne echten Mail-Server prüfen können. */
    EmailService dienst(SystemSettingsService.MailKonto konto, String anzeigename) {
        return new EmailService(konto.host(), konto.port(), konto.username(), konto.password())
                .mitAbsenderName(anzeigename);
    }
}
