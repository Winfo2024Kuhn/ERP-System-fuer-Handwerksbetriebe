package org.example.kalkulationsprogramm.service.benachrichtigung;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.KalenderEintrag;
import org.example.kalkulationsprogramm.domain.ProjektNotiz;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungEintragDto;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungKategorieDto;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungZusammenfassungDto;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.repository.KalenderEintragRepository;
import org.example.kalkulationsprogramm.repository.MonatsSaldoRepository;
import org.example.kalkulationsprogramm.repository.ProjektNotizRepository;
import org.example.kalkulationsprogramm.service.AnfrageFunnelService;
import org.example.kalkulationsprogramm.service.EmailGelesenService;
import org.example.kalkulationsprogramm.service.FrontendUserProfileService;
import org.example.kalkulationsprogramm.service.MonatsabschlussBerechtigungService;
import org.example.kalkulationsprogramm.service.ZeiterfassungSichtbarkeitService;
import org.example.kalkulationsprogramm.service.PostfachSichtbarkeit;
import org.example.kalkulationsprogramm.service.PostfachSichtbarkeitService;
import org.example.kalkulationsprogramm.service.ZeiterfassungEinstellungService;
import org.example.kalkulationsprogramm.service.telefon.TelefonBenachrichtigungService;
import org.example.kalkulationsprogramm.service.telefon.TelefonBerechtigungService;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import lombok.RequiredArgsConstructor;

/**
 * Inhalt der Benachrichtigungs-Glocke.
 *
 * <p>Jede Quelle (Webseiten-Anfragen, ungelesene Mails, offene Anträge …) liefert ALLE ihre
 * Einträge mit einem stabilen Schlüssel. Was der Benutzer erledigt hat, fällt heraus, bevor
 * gezählt wird – Zähler und Liste meinen so immer dieselben Einträge. Angezeigt werden je
 * Kategorie nur die jüngsten paar.
 *
 * <p>Erledigen heißt bei Mails: für diesen Benutzer als gelesen markieren (das E-Mail-Center zeigt
 * dann dasselbe; „gelesen“ gilt pro Person, siehe {@link EmailGelesenService}). Alles andere merkt
 * sich {@link BenachrichtigungErledigtService} pro Benutzer.
 *
 * <p>Jede Quelle läuft in einer eigenen Transaktion: Wirft eine (auch tief in einem anderen
 * transaktionalen Service), rollt nur sie zurück – eine gemeinsame Transaktion würde sonst als
 * "nur noch zurückrollen" markiert und die ganze Glocke mit 500 abbrechen.
 *
 * <p>Diese Klasse sammelt die Quellen (Reihenfolge, Rechte) und erledigt Einträge. Quellen mit
 * eigener Logik liegen je Fachgebiet daneben: {@link MailBenachrichtigungen},
 * {@link FinanzBenachrichtigungen}, {@link LieferantenBenachrichtigungen},
 * {@link FreigabeBenachrichtigungen}, {@link ZeitenBenachrichtigungen},
 * {@link EhegattengehaltBenachrichtigungen}, {@link MeinUrlaubBenachrichtigungen},
 * {@link LangeKrankheitBenachrichtigungen}, {@link OrganigrammBenachrichtigungen},
 * {@link BankverbindungBenachrichtigungen}, {@link ZeugnisBenachrichtigungen},
 * {@link RechnungsAufteilungBenachrichtigungen}.
 */
@Service
@RequiredArgsConstructor
public class BenachrichtigungService {

    /** So viele Einträge gehen höchstens an die Glocke (Kurzfassung ohne {@code alle}). */
    private static final int MAX_EINTRAEGE = 60;
    /** Seite „Benachrichtigungen“: so viele Einträge je Kategorie; der Zähler nennt trotzdem alle. */
    static final int SEITE_EINTRAEGE_JE_KATEGORIE = 100;

    /** Alle Kategorien, die die Glocke kennt (für die Prüfung beim Erledigen ganzer Spalten). */
    public static final Set<String> KATEGORIEN = Set.of(
            "ANFRAGEN_WEBSEITE", "EMAILS", "EMAILS_SPAM_VERDACHT", "EMAILS_PROJECTS", "EMAILS_OFFERS", "EMAILS_SUPPLIERS",
            UrlaubsantraegeBenachrichtigungen.TYP, LangeKrankheitBenachrichtigungen.TYP, "BAUTAGEBUCH", "EINGANG_FAELLIG",
            "AUSGANG_UEBERFAELLIG", "RECHNUNGEN", "TERMINE", "LIEFERSCHEINE", "REKLAMATIONEN",
            "FREIGABEN_ANGENOMMEN", "ZEITEN_AUTO_BEENDET", "ZEITEN_UEBERSCHNEIDUNG", "MONATSABSCHLUSS", "SPRACHNACHRICHTEN",
            "VERPASSTE_ANRUFE", "SICHERUNG", "UPDATE", "EHEGATTENGEHALT_FEHLT", BankverbindungBenachrichtigungen.TYP, MeinUrlaubBenachrichtigungen.TYP,
            OrganigrammBenachrichtigungen.TYP, ZeugnisBenachrichtigungen.TYP, RechnungsAufteilungBenachrichtigungen.TYP);

    /** Art der Mail-Einträge; ihr Schlüssel ist {@code EMAIL:<id>}. */
    static final String EMAIL_ART = "EMAIL";

    private final UrlaubsantraegeBenachrichtigungen urlaubsantraegeBenachrichtigungen;
    private final LangeKrankheitBenachrichtigungen langeKrankheitBenachrichtigungen;
    private final OrganigrammBenachrichtigungen organigrammBenachrichtigungen;
    private final ProjektNotizRepository projektNotizRepository;
    private final KalenderEintragRepository kalenderEintragRepository;
    private final AnfrageRepository anfrageRepository;
    private final MonatsSaldoRepository monatsSaldoRepository;
    private final MonatsabschlussBerechtigungService monatsabschlussBerechtigungService;
    private final ZeiterfassungSichtbarkeitService zeiterfassungSichtbarkeitService;
    private final TelefonBerechtigungService telefonBerechtigungService;
    private final TelefonBenachrichtigungService telefonBenachrichtigungService;
    private final EmailRepository emailRepository;
    private final PostfachSichtbarkeitService postfachSichtbarkeitService;
    private final EmailGelesenService emailGelesenService;
    private final ZeiterfassungEinstellungService zeiterfassungEinstellungService;
    private final MailBenachrichtigungen mailBenachrichtigungen;
    private final FinanzBenachrichtigungen finanzBenachrichtigungen;
    private final LieferantenBenachrichtigungen lieferantenBenachrichtigungen;
    private final BankverbindungBenachrichtigungen bankverbindungBenachrichtigungen;
    private final ZeugnisBenachrichtigungen zeugnisBenachrichtigungen;
    private final RechnungsAufteilungBenachrichtigungen rechnungsAufteilungBenachrichtigungen;
    private final FreigabeBenachrichtigungen freigabeBenachrichtigungen;
    private final ZeitenBenachrichtigungen zeitenBenachrichtigungen;
    private final EhegattengehaltBenachrichtigungen ehegattengehaltBenachrichtigungen;
    private final MeinUrlaubBenachrichtigungen meinUrlaubBenachrichtigungen;
    private final FrontendUserProfileService frontendUserProfileService;
    private final BenachrichtigungErledigtService erledigtService;
    private final BetriebsstatusService betriebsstatusService;
    private final PlatformTransactionManager transactionManager;

    /** Der Benutzer ist nicht angemeldet bzw. hat kein Profil – erledigen geht dann nicht. */
    public static class NichtAngemeldetException extends RuntimeException {
        public NichtAngemeldetException() {
            super("Bitte erneut anmelden.");
        }
    }

    /**
     * Eine Kategorie der Glocke mit allen ihren Einträgen (schon sortiert, jüngste zuerst).
     *
     * @param gewicht   wie viel ein Eintrag zum Zähler beiträgt (Monatsabschluss: Mitarbeiter je Monat)
     * @param link      Link der Kategorie, abhängig von den noch offenen Einträgen
     * @param nichtGeladen gibt es zusätzlich zu {@code eintraege}, zählt nur im Zähler mit
     * @param mails     Einträge sind {@link Email}s – erledigen heißt dann: als gelesen markieren
     */
    record Quelle<T>(String typ, String label, String icon, Function<List<T>, String> link,
            List<T> eintraege, Function<T, String> schluessel, Function<T, BenachrichtigungEintragDto> anzeige,
            int anzeigeLimit, ToIntFunction<T> gewicht, boolean mails, long nichtGeladen) {

        Quelle(String typ, String label, String icon, Function<List<T>, String> link, List<T> eintraege,
                Function<T, String> schluessel, Function<T, BenachrichtigungEintragDto> anzeige, int anzeigeLimit,
                ToIntFunction<T> gewicht, boolean mails) {
            this(typ, label, icon, link, eintraege, schluessel, anzeige, anzeigeLimit, gewicht, mails, 0);
        }

        static <T> Quelle<T> von(String typ, String label, String icon, String link, List<T> eintraege,
                Function<T, String> schluessel, Function<T, BenachrichtigungEintragDto> anzeige, int anzeigeLimit) {
            return new Quelle<>(typ, label, icon, offen -> link, eintraege, schluessel, anzeige, anzeigeLimit,
                    e -> 1, false);
        }

        Quelle<T> mitNichtGeladenen(long anzahl) {
            return new Quelle<>(typ, label, icon, link, eintraege, schluessel, anzeige, anzeigeLimit, gewicht, mails, anzahl);
        }
    }

    /** Eine Quelle, die erst bei Bedarf (in ihrer eigenen Transaktion) geladen wird. */
    record QuellenAufruf(String typ, Supplier<Quelle<?>> laden) {
    }

    /** Ergebnis einer Quelle für die Glocke: Kategorie mit Zähler und die angezeigten Einträge. */
    record Teil(BenachrichtigungKategorieDto kategorie, List<BenachrichtigungEintragDto> eintraege) {
    }

    // ═══════════════════════════════════════════════════════════════
    // ZUSAMMENFASSUNG
    // ═══════════════════════════════════════════════════════════════

    /** Kurzfassung für die Glocke: je Kategorie nur die jüngsten Einträge. */
    public BenachrichtigungZusammenfassungDto zusammenfassung(Long mitarbeiterId, Authentication authentication) {
        return zusammenfassung(mitarbeiterId, authentication, false);
    }

    /**
     * @param alle {@code true} für die Seite „Benachrichtigungen“: je Kategorie bis zu
     *             {@value #SEITE_EINTRAEGE_JE_KATEGORIE} Einträge und keine Gesamtgrenze
     */
    public BenachrichtigungZusammenfassungDto zusammenfassung(Long mitarbeiterId, Authentication authentication,
            boolean alle) {
        Set<String> erledigt = erledigtService.erledigteSchluessel(benutzerId(authentication).orElse(null));
        List<BenachrichtigungKategorieDto> categories = new ArrayList<>();
        List<BenachrichtigungEintragDto> recentItems = new ArrayList<>();
        for (QuellenAufruf aufruf : quellen(mitarbeiterId, authentication)) {
            inEigenerTransaktion(true, () -> teil(aufruf.laden().get(), erledigt, alle)).ifPresent(teil -> {
                categories.add(teil.kategorie());
                recentItems.addAll(teil.eintraege());
            });
        }

        int totalCount = categories.stream().mapToInt(BenachrichtigungKategorieDto::count).sum();
        recentItems.sort(Comparator.comparing(BenachrichtigungEintragDto::timestamp,
                Comparator.nullsLast(Comparator.reverseOrder())));
        // Limit auf 60 – Items werden im Frontend pro Gruppe gerendert, ein zu kleines Limit
        // würde komplette Gruppen leerfegen (z.B. fielen FREIGABE_ANGENOMMEN-Items raus, wenn
        // 6 Mail-Ordner viele Treffer haben).
        List<BenachrichtigungEintragDto> begrenzt = !alle && recentItems.size() > MAX_EINTRAEGE
                ? new ArrayList<>(recentItems.subList(0, MAX_EINTRAEGE))
                : recentItems;
        return new BenachrichtigungZusammenfassungDto(totalCount, categories, begrenzt);
    }

    /** Nicht erledigte Einträge einer Quelle; {@code null}, wenn nichts offen ist. */
    private static <T> Teil teil(Quelle<T> quelle, Set<String> erledigt, boolean alle) {
        if (quelle == null) {
            return null;
        }
        List<T> offen = quelle.eintraege().stream()
                .filter(e -> !erledigt.contains(quelle.schluessel().apply(e)))
                .toList();
        int anzahl = offen.stream().mapToInt(quelle.gewicht()).sum() + Math.toIntExact(quelle.nichtGeladen());
        if (anzahl <= 0) {
            return null;
        }
        List<BenachrichtigungEintragDto> eintraege = new ArrayList<>();
        int limit = alle ? Math.max(quelle.anzeigeLimit(), SEITE_EINTRAEGE_JE_KATEGORIE) : quelle.anzeigeLimit();
        offen.stream().limit(limit).forEach(e -> {
            try {
                eintraege.add(quelle.anzeige().apply(e));
            } catch (RuntimeException ignored) {
                /* Ein kaputter Eintrag darf die Glocke nicht blockieren – die Kategorie bleibt klickbar */
            }
        });
        return new Teil(new BenachrichtigungKategorieDto(quelle.typ(), quelle.label(), anzahl, quelle.icon(),
                quelle.link().apply(offen)), eintraege);
    }

    /**
     * Führt die Arbeit einer Quelle in einer eigenen Transaktion aus. Fehler bleiben bei der Quelle:
     * Ergebnis leer, die übrigen Quellen laufen weiter.
     */
    private <R> Optional<R> inEigenerTransaktion(boolean nurLesen, Supplier<R> arbeit) {
        TransactionTemplate vorlage = schreibTransaktion();
        vorlage.setReadOnly(nurLesen);
        try {
            return Optional.ofNullable(vorlage.execute(status -> arbeit.get()));
        } catch (RuntimeException ignored) {
            /* Eine Quelle darf das Notification-Center nicht blockieren */
            return Optional.empty();
        }
    }

    /**
     * Neue, eigene Transaktion (REQUIRES_NEW). Wird {@code zusammenfassung} einmal aus einer
     * laufenden Transaktion aufgerufen, belegt jede Quelle kurz eine zweite DB-Verbindung.
     */
    private TransactionTemplate schreibTransaktion() {
        TransactionTemplate vorlage = new TransactionTemplate(transactionManager);
        vorlage.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return vorlage;
    }

    // ═══════════════════════════════════════════════════════════════
    // ERLEDIGEN
    // ═══════════════════════════════════════════════════════════════

    /**
     * Einzelne Einträge erledigen. Mails werden für den Benutzer als gelesen markiert (nur, wenn er
     * sie sieht), alles andere wird für ihn gemerkt. Bewusst ohne gemeinsame Transaktion:
     * Mails und Merker speichern je für sich, ein Konflikt beim Merken rollt das Lesen nicht zurück.
     */
    public void erledigen(Collection<String> schluessel, Authentication authentication) {
        Long benutzerId = benutzerId(authentication).orElseThrow(NichtAngemeldetException::new);
        Set<String> eindeutig = new LinkedHashSet<>(schluessel);
        Set<Long> mailIds = new HashSet<>();
        List<String> merken = new ArrayList<>();
        for (String s : eindeutig) {
            Long mailId = mailId(s);
            if (mailId != null) {
                mailIds.add(mailId);
            } else if (!s.startsWith(EMAIL_ART + ":")) {
                merken.add(s);
            }
        }
        if (!mailIds.isEmpty()) {
            // Laden, Sichtbarkeit prüfen (lädt die Postfach-Zuordnungen nach) und Lesen in einer
            // Transaktion – sonst sind die Mails losgelöst und das Speichern überschriebe parallele
            // Änderungen (IMAP-Abgleich, Spam-Erkennung) an derselben Zeile.
            PostfachSichtbarkeit sicht = postfachSichtbarkeitService.fuer(authentication);
            schreibTransaktion().executeWithoutResult(status -> emailGelesenService.alsGelesenMarkieren(
                    authentication,
                    emailRepository.findAllById(mailIds).stream().filter(sicht::siehtEmail).toList()));
        }
        erledigtService.merken(benutzerId, merken);
    }

    /**
     * Ganze Kategorien erledigen – alle ihre geladenen Einträge, nicht nur die angezeigten. Mail-Kategorien:
     * alle für den Benutzer ungelesenen Mails des Ordners werden für ihn gelesen.
     *
     * @return wie viele Einträge erledigt wurden
     */
    public int kategorienErledigen(Collection<String> kategorien, Authentication authentication) {
        Long benutzerId = benutzerId(authentication).orElseThrow(NichtAngemeldetException::new);
        Set<String> gewuenscht = new HashSet<>(kategorien);
        Set<String> erledigt = erledigtService.erledigteSchluessel(benutzerId);
        int anzahl = 0;
        List<String> merken = new ArrayList<>();
        // Ohne Mitarbeiter-Filter: die Termine aller Mitarbeiter sind eine Obermenge dessen,
        // was der Benutzer in der Glocke gesehen hat.
        for (QuellenAufruf aufruf : quellen(null, authentication)) {
            if (!gewuenscht.contains(aufruf.typ())) {
                continue;
            }
            // Mails werden in derselben Transaktion gelesen, in der sie geladen wurden.
            List<String> offen = inEigenerTransaktion(false, () -> {
                Quelle<?> quelle = aufruf.laden().get();
                if (quelle == null) {
                    return List.<String>of();
                }
                if (quelle.mails()) {
                    // Gezählt wird, was wirklich gelesen wurde – eine Mail in zwei Ordnern nur einmal.
                    return emailGelesenService.alsGelesenMarkieren(authentication,
                            quelle.eintraege().stream().map(Email.class::cast).toList())
                            .stream().map(e -> EMAIL_ART + ":" + e.getId()).toList();
                }
                return offeneSchluessel(quelle, erledigt);
            }).orElse(List.of());
            anzahl += offen.size();
            offen.stream().filter(s -> !s.startsWith(EMAIL_ART + ":")).forEach(merken::add);
        }
        erledigtService.merken(benutzerId, merken);
        return anzahl;
    }

    private static <T> List<String> offeneSchluessel(Quelle<T> quelle, Set<String> erledigt) {
        return quelle.eintraege().stream()
                .map(quelle.schluessel())
                .filter(s -> !erledigt.contains(s))
                .toList();
    }

    private static Long mailId(String schluessel) {
        if (!schluessel.startsWith(EMAIL_ART + ":")) {
            return null;
        }
        try {
            long id = Long.parseLong(schluessel.substring(EMAIL_ART.length() + 1));
            return id > 0 ? id : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Angemeldeter Benutzer – ausschließlich aus der Anmeldung, nie aus einem Parameter. */
    private Optional<Long> benutzerId(Authentication authentication) {
        if (authentication == null || authentication instanceof AnonymousAuthenticationToken
                || authentication.getName() == null || authentication.getName().isBlank()) {
            return Optional.empty();
        }
        return frontendUserProfileService.findByUsername(authentication.getName()).map(FrontendUserProfile::getId);
    }

    // ═══════════════════════════════════════════════════════════════
    // QUELLEN
    // ═══════════════════════════════════════════════════════════════

    /**
     * Alle Quellen in Anzeige-Reihenfolge – noch nicht geladen. Geladen wird jede einzeln in ihrer
     * eigenen Transaktion, damit eine fehlerhafte Quelle die Glocke nie blockiert.
     */
    List<QuellenAufruf> quellen(Long mitarbeiterId, Authentication authentication) {
        LocalDate heute = LocalDate.now();
        List<QuellenAufruf> quellen = new ArrayList<>();
        // Gescheiterte Sicherung / gescheitertes Update – betrifft den ganzen Betrieb, nur für Admins.
        if (betriebsstatusService.darfSehen(authentication)) {
            quellen.add(new QuellenAufruf("SICHERUNG", () -> betriebsmeldung("SICHERUNG", "Sicherung", "HardDrive",
                    betriebsstatusService.sicherung())));
            quellen.add(new QuellenAufruf("UPDATE", () -> betriebsmeldung("UPDATE", "Update", "RefreshCw",
                    betriebsstatusService.nachtupdate())));
        }
        quellen.add(new QuellenAufruf("ANFRAGEN_WEBSEITE", this::webseitenAnfragen));

        // Für diesen Benutzer ungelesene E-Mails – nur aus Postfächern, die er sieht (Admin: alle).
        quellen.addAll(mailBenachrichtigungen.quellen(authentication));

        // Nur der eigene Urlaub – deshalb ohne Zeiterfassungs-Recht.
        quellen.add(new QuellenAufruf(MeinUrlaubBenachrichtigungen.TYP, () -> meinUrlaubBenachrichtigungen.meinUrlaub(authentication)));

        // Nur wer entscheiden darf, bekommt die Anträge zu sehen – und dann jeder Admin.
        if (PostfachSichtbarkeitService.istAdmin(authentication)) {
            quellen.add(new QuellenAufruf(UrlaubsantraegeBenachrichtigungen.TYP, urlaubsantraegeBenachrichtigungen::urlaubsantraege));
            quellen.add(new QuellenAufruf(LangeKrankheitBenachrichtigungen.TYP, langeKrankheitBenachrichtigungen::langeKrankheiten));
            quellen.add(new QuellenAufruf(OrganigrammBenachrichtigungen.TYP, organigrammBenachrichtigungen::organigramm));
        }
        // Automatisch beendete Zeiten gehören zur Zeiterfassung – nur mit deren Recht.
        boolean zeiterfassung = zeiterfassungSichtbarkeitService.darfZeiterfassungSehen(authentication);
        quellen.add(new QuellenAufruf("BAUTAGEBUCH", this::bautagebuch));
        quellen.add(new QuellenAufruf("EINGANG_FAELLIG", () -> finanzBenachrichtigungen.eingangsrechnungenFaellig(heute)));
        quellen.add(new QuellenAufruf("AUSGANG_UEBERFAELLIG",
                () -> finanzBenachrichtigungen.ausgangsrechnungenUeberfaellig(heute)));
        quellen.add(new QuellenAufruf("RECHNUNGEN", () -> finanzBenachrichtigungen.neueLieferantenrechnungen(heute)));
        // Ehegattengehalt (Lohn des Ehepartners) – Sache des Inhabers, nur für Admins.
        if (betriebsstatusService.darfSehen(authentication)) {
            quellen.add(new QuellenAufruf("EHEGATTENGEHALT_FEHLT", ehegattengehaltBenachrichtigungen::faelligeMonate));
        }
        quellen.add(new QuellenAufruf("TERMINE", () -> termine(mitarbeiterId, heute)));
        quellen.add(new QuellenAufruf("LIEFERSCHEINE", lieferantenBenachrichtigungen::lieferscheine));
        quellen.add(new QuellenAufruf("REKLAMATIONEN", lieferantenBenachrichtigungen::reklamationen));
        if (bankverbindungBenachrichtigungen.darfSehen(authentication)) {
            quellen.add(new QuellenAufruf(BankverbindungBenachrichtigungen.TYP,
                    bankverbindungBenachrichtigungen::neueBankverbindungen));
        }
        if (zeugnisBenachrichtigungen.darfSehen(authentication)) {
            quellen.add(new QuellenAufruf(ZeugnisBenachrichtigungen.TYP, zeugnisBenachrichtigungen::zeugnisse));
        }
        if (rechnungsAufteilungBenachrichtigungen.darfSehen(authentication)) {
            quellen.add(new QuellenAufruf(RechnungsAufteilungBenachrichtigungen.TYP,
                    () -> rechnungsAufteilungBenachrichtigungen.rechnungen(authentication)));
        }
        quellen.add(new QuellenAufruf("FREIGABEN_ANGENOMMEN", freigabeBenachrichtigungen::freigaben));
        if (zeiterfassung) {
            quellen.add(new QuellenAufruf("ZEITEN_AUTO_BEENDET", zeitenBenachrichtigungen::automatischBeendet));
            quellen.add(new QuellenAufruf("ZEITEN_UEBERSCHNEIDUNG", zeitenBenachrichtigungen::ueberschneidungen));
        }

        // Only the authenticated session decides who receives closure reminders. Ohne Zeiterfassungs-Recht
        // ist die Monatsabschluss-Seite gesperrt – dann kein Hinweis, der ins Leere führt.
        if (zeiterfassung && monatsabschlussBerechtigungService.darfMonatAbschliessen(authentication)) {
            quellen.add(new QuellenAufruf("MONATSABSCHLUSS", () -> monatsabschluss(heute)));
        }
        // Telefon: nur für Benutzer mit dem Abteilungs-Recht "Anrufe & Anrufbeantworter".
        if (telefonBerechtigungService.darfTelefonSehen(authentication)) {
            quellen.add(new QuellenAufruf("SPRACHNACHRICHTEN", () -> telefon("SPRACHNACHRICHTEN",
                    "Neue Nachrichten auf dem Anrufbeantworter", "Voicemail", "/telefon/anrufbeantworter",
                    telefonBenachrichtigungService.neueSprachnachrichten())));
            quellen.add(new QuellenAufruf("VERPASSTE_ANRUFE", () -> telefon("VERPASSTE_ANRUFE", "Verpasste Anrufe",
                    "PhoneMissed", "/telefon/anrufe?offen=1", telefonBenachrichtigungService.offeneVerpassteAnrufe())));
        }
        return quellen;
    }

    /**
     * Meldung von Sicherung oder Nachtupdate. Ohne Link: Es gibt keine Seite, auf der man das Problem
     * beheben kann – der Text sagt, was zu tun ist.
     */
    private static Quelle<?> betriebsmeldung(String typ, String label, String icon,
            Optional<BetriebsstatusService.Meldung> meldung) {
        return Quelle.von(typ, label, icon, "", meldung.stream().toList(),
                BetriebsstatusService.Meldung::schluessel,
                m -> new BenachrichtigungEintragDto(m.schluessel(), typ, m.titel(), m.text(),
                        m.zeitpunkt().toString(), ""),
                1);
    }

    /** Webseiten-Anfragen (Funnel) – immer zuoberst. Nur solange wir dem Kunden noch nicht geantwortet haben. */
    private Quelle<?> webseitenAnfragen() {
        List<Anfrage> anfragen = anfrageRepository.findUnbeantworteteFunnelAnfragen(AnfrageFunnelService.SYSTEM_MITARBEITER_KENNUNG);
        return Quelle.von("ANFRAGEN_WEBSEITE", "Neue Anfragen über Webseite", "Globe", "/anfragen", anfragen,
                a -> "ANFRAGE_WEBSEITE:" + a.getId(),
                a -> {
                    String kundenName = a.getKunde() != null && a.getKunde().getName() != null
                            && !a.getKunde().getName().isBlank() ? a.getKunde().getName() : "Unbekannt";
                    String bauvorhaben = a.getBauvorhaben() == null || a.getBauvorhaben().isBlank()
                            ? "Webseiten-Anfrage" : a.getBauvorhaben();
                    String zeit = a.getCreatedAt() != null ? a.getCreatedAt().toString()
                            : a.getAnlegedatum() != null ? a.getAnlegedatum().atStartOfDay().toString() : "";
                    return new BenachrichtigungEintragDto("ANFRAGE_WEBSEITE:" + a.getId(), "ANFRAGE_WEBSEITE",
                            "Webseite: " + kundenName, bauvorhaben, zeit, "/anfragen?anfrageId=" + a.getId());
                }, 5);
    }

    /** Bautagebuch – ProjektNotizen der letzten 7 Tage. */
    private Quelle<?> bautagebuch() {
        List<ProjektNotiz> notizen = projektNotizRepository
                .findByErstelltAmAfterOrderByErstelltAmDesc(LocalDateTime.now().minusDays(7));
        return Quelle.von("BAUTAGEBUCH", "Neue Bautagebuch-Einträge", "FileText", "/projekte?tab=notizen", notizen,
                n -> "BAUTAGEBUCH:" + n.getId(),
                n -> {
                    String projektName = n.getProjekt() != null && n.getProjekt().getBauvorhaben() != null
                            ? n.getProjekt().getBauvorhaben() : "Projekt";
                    String name = n.getMitarbeiter() != null
                            ? n.getMitarbeiter().getVorname() + " " + n.getMitarbeiter().getNachname() : "";
                    Long projektId = n.getProjekt() != null ? n.getProjekt().getId() : null;
                    return new BenachrichtigungEintragDto("BAUTAGEBUCH:" + n.getId(), "BAUTAGEBUCH",
                            "Notiz: " + projektName, "Von: " + name,
                            n.getErstelltAm() != null ? n.getErstelltAm().toString() : "",
                            projektId != null ? "/projekte?projektId=" + projektId + "&tab=notizen"
                                    : "/projekte?tab=notizen");
                }, 3);
    }

    /** Bevorstehende Termine (heute + morgen), heute nur, wenn sie nicht länger als eine Stunde vorbei sind. */
    private Quelle<?> termine(Long mitarbeiterId, LocalDate heute) {
        LocalDate morgen = heute.plusDays(1);
        LocalTime jetzt = LocalTime.now();
        List<KalenderEintrag> anstehend = mitarbeiterId != null
                ? kalenderEintragRepository.findByMitarbeiterAndDatumBetween(mitarbeiterId, heute, morgen)
                : kalenderEintragRepository.findByDatumBetween(heute, morgen);
        List<KalenderEintrag> relevant = anstehend.stream()
                .filter(t -> t.isGanztaegig() || !t.getDatum().equals(heute) || t.getStartZeit() == null
                        || t.getStartZeit().isAfter(jetzt.minusHours(1)))
                .sorted(Comparator.comparing(KalenderEintrag::getDatum)
                        .thenComparing(t -> t.getStartZeit() != null ? t.getStartZeit() : LocalTime.of(0, 0)))
                .toList();
        return Quelle.von("TERMINE", "Bevorstehende Termine", "CalendarClock", "/kalender", relevant,
                t -> "TERMIN:" + t.getId(),
                t -> new BenachrichtigungEintragDto("TERMIN:" + t.getId(), "TERMIN", t.getTitel(),
                        terminZeit(t, heute, jetzt), t.getDatum().toString(), "/kalender?date=" + t.getDatum()),
                3);
    }

    private static String terminZeit(KalenderEintrag t, LocalDate heute, LocalTime jetzt) {
        if (t.isGanztaegig()) {
            return t.getDatum().equals(heute) ? "Heute (ganztägig)" : "Morgen (ganztägig)";
        }
        if (t.getDatum().equals(heute) && t.getStartZeit() != null) {
            long minutenBis = java.time.Duration.between(jetzt, t.getStartZeit()).toMinutes();
            return minutenBis <= 60 && minutenBis > 0
                    ? "In " + minutenBis + " Min. (" + t.getStartZeit() + ")"
                    : "Heute " + t.getStartZeit();
        }
        return "Morgen " + (t.getStartZeit() != null ? t.getStartZeit().toString() : "");
    }

    /** Offene Monatsabschlüsse; Monate vor dem Start der Zeiterfassung müssen nie abgeschlossen werden. */
    private Quelle<?> monatsabschluss(LocalDate heute) {
        List<MonatsSaldoRepository.OffenerMonat> offeneMonate = monatsSaldoRepository.findOffeneAbschlussMonate(
                heute.withDayOfMonth(1), zeiterfassungEinstellungService.ersterAbschlussMonat());
        return new Quelle<>("MONATSABSCHLUSS", "Monate abschließen", "CalendarCheck",
                offen -> monatsabschlussLink(offen.getFirst().getJahr(), offen.getFirst().getMonat()),
                offeneMonate,
                m -> String.format("MONATSABSCHLUSS:%d-%02d", m.getJahr(), m.getMonat()),
                m -> new BenachrichtigungEintragDto(String.format("MONATSABSCHLUSS:%d-%02d", m.getJahr(), m.getMonat()),
                        "MONATSABSCHLUSS", String.format("%02d/%d abschließen", m.getMonat(), m.getJahr()),
                        m.getAnzahl() + " Mitarbeiter noch zu prüfen",
                        LocalDate.of(m.getJahr(), m.getMonat(), 1).atStartOfDay().toString(),
                        monatsabschlussLink(m.getJahr(), m.getMonat())),
                5, m -> m.getAnzahl() != null ? m.getAnzahl() : 0, false);
    }

    private static String monatsabschlussLink(int jahr, int monat) {
        return "/monatsabschluss?jahr=" + jahr + "&monat=" + monat;
    }

    private static Quelle<?> telefon(String typ, String label, String icon, String link,
            List<TelefonBenachrichtigungService.Eintrag> eintraege) {
        return Quelle.von(typ, label, icon, link, eintraege,
                BenachrichtigungService::telefonSchluessel,
                t -> new BenachrichtigungEintragDto(telefonSchluessel(t), t.typ(), t.titel(), t.untertitel(),
                        t.zeitpunkt().toString(), t.link()),
                10);
    }

    /** Telefon-Einträge tragen ihre ID im Link ({@code …?nachricht=3}, {@code …?anruf=7}). */
    static String telefonSchluessel(TelefonBenachrichtigungService.Eintrag t) {
        String link = t.link() == null ? "" : t.link();
        String kennung = link.substring(link.lastIndexOf('=') + 1);
        if (kennung.isEmpty() || !kennung.chars().allMatch(Character::isDigit)) {
            kennung = Integer.toHexString(link.hashCode());
        }
        return t.typ() + ":" + kennung;
    }
}
