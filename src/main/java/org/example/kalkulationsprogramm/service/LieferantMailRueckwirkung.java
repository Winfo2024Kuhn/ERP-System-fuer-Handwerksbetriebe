package org.example.kalkulationsprogramm.service;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.LongConsumer;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.service.LieferantEmailResolver.Reichweite;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Ordnet ältere, noch unzugeordnete Mails rückwirkend einem Lieferanten zu und liest ihre Anhänge ein –
 * der eine Weg für den Backfill nach einer neuen Adresse ({@code EmailBackfillEventListener}) und den
 * einmaligen Nachlauf für bestehende Ansprechpartner ({@code AnsprechpartnerMailNachlauf}).
 *
 * <p>Wie weit eine Adresse reicht, entscheidet {@link LieferantEmailResolver#reichweite} (Firmen-Domain,
 * nur genaue Adresse oder nichts); der Aufrufer lädt den Resolver vorher neu.</p>
 *
 * <p><b>Keine verlorenen Änderungen:</b> Zugeordnet wird je Mail mit einem gezielten UPDATE
 * ({@link EmailRepository#ordneLieferantZuWennFrei}), das nur greift, wenn die Mail in diesem Moment noch
 * frei ist. Zwischen Laden und Zuordnen laufen KI-Analysen von Sekunden; was der Nutzer in der Zeit tut
 * (gelesen, Stern, Papierkorb, andere Zuordnung), bleibt erhalten. Nur wer das UPDATE gewinnt, liest die
 * Anhänge ein – zwei parallele Läufe lesen eine Mail so nicht doppelt ein.</p>
 *
 * <p><b>Budget:</b> Nur Mails mit offenem PDF/XML-Anhang (dabei fragt die Dokument-Analyse ggf. die KI)
 * fragen vorher das {@link Budget}; reine Zuordnungen kosten nichts. Ist es erschöpft, bleibt die Mail
 * mit offenem Anhang liegen und ein späterer Lauf macht dort weiter.</p>
 *
 * <p>Logs enthalten nur Zähler, IDs und Firmen-Domains, keine persönlichen Adressen (DSGVO).</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class LieferantMailRueckwirkung {

    /** Darf noch eine Mail samt Anhängen eingelesen werden? */
    @FunctionalInterface
    public interface Budget {
        Budget UNBEGRENZT = () -> true;

        boolean nimm();
    }

    /**
     * @param zugeordnet       neu zugeordnete Mails
     * @param dokumente        aus offenen Anhängen schon zugeordneter Mails erzeugte Dokumente
     * @param anhangFehler     Mails, deren Anhänge nicht eingelesen werden konnten
     * @param budgetErschoepft {@code true}, wenn wegen des Budgets Mails liegen geblieben sind
     */
    public record Lauf(int zugeordnet, int dokumente, int anhangFehler, boolean budgetErschoepft) {
        public static final Lauf LEER = new Lauf(0, 0, 0, false);

        public Lauf plus(Lauf anderer) {
            return new Lauf(zugeordnet + anderer.zugeordnet, dokumente + anderer.dokumente,
                    anhangFehler + anderer.anhangFehler, budgetErschoepft || anderer.budgetErschoepft);
        }
    }

    private final EmailRepository emailRepository;
    private final EmailAttachmentProcessingService anhaenge;
    private final LieferantEmailResolver resolver;

    /**
     * Ordnet die unzugeordneten eingehenden Mails der Adresse (bzw. ihrer Firmen-Domain) dem Lieferanten
     * zu und nimmt ihnen den Anfrage-Verdacht; Mails mit Anfrage-Verdacht im selben Umfang verlieren den
     * Verdacht. Mehrdeutige oder fremde Adressen: nichts.
     *
     * @param anhaengeEinlesen {@code true}: Anhänge jeder hier zugeordneten Mail sofort einlesen (ohne
     *                         Budget); {@code false}: nur zuordnen, Einlesen später über
     *                         {@link #liesOffeneAnhaengeEin(Long, Budget, long, LongConsumer)}
     */
    public Lauf ordneAdresseZu(Lieferanten lieferant, String adresse, boolean anhaengeEinlesen) {
        Reichweite reichweite = resolver.reichweite(adresse, lieferant.getId());
        if (reichweite == Reichweite.KEINE) {
            log.info("[EmailBackfill] Lieferant ID={}: Adresse nicht eindeutig, keine rückwirkende Zuordnung",
                    lieferant.getId());
            return Lauf.LEER;
        }
        boolean ganzeDomain = reichweite == Reichweite.DOMAIN;
        String domain = domainVon(adresse);
        if (ganzeDomain) {
            log.info("[EmailBackfill] Lieferant ID={}: Prüfe Domain '{}'", lieferant.getId(), domain);
        } else {
            // Freemail, Vertreter oder geteilte Domain: nur genau diese Adresse (Issue #266), nicht ins Log
            log.info("[EmailBackfill] Lieferant ID={}: Prüfe nur die genaue Adresse", lieferant.getId());
        }
        List<Email> mails = ganzeDomain
                ? emailRepository.findUnassignedByDomain(domain)
                : emailRepository.findUnassignedEingangVonAdresse(adresse);
        log.info("[EmailBackfill] Gefunden: {} unzugeordnete Emails", mails.size());
        Lauf lauf = ordneZu(lieferant, mails, anhaengeEinlesen);
        entferneAnfrageVerdacht(lieferant, ganzeDomain
                ? emailRepository.findInquiriesByDomain(domain)
                : emailRepository.findInquiriesVonAdresse(adresse));
        return lauf;
    }

    /** Wie {@link #liesOffeneAnhaengeEin(Long, Budget, long, LongConsumer)} ohne Budget und Fortschritt. */
    public Lauf liesOffeneAnhaengeEin(Long lieferantId) {
        return liesOffeneAnhaengeEin(lieferantId, Budget.UNBEGRENZT, 0L, mailId -> { });
    }

    /**
     * Liest bei schon zugeordneten Mails des Lieferanten noch nicht eingelesene PDF/XML-Anhänge ein, z. B.
     * bei Mails, die zugeordnet wurden, bevor die Adresse bekannt war. Lädt die Anhänge gleich mit, gegen
     * LazyInitializationException im Hintergrund.
     *
     * <p>Die Mails laufen aufsteigend nach ID; Mails bis einschließlich {@code nachMailId} sind schon versucht
     * und werden übersprungen. Nach jedem Versuch – auch einem gescheiterten – meldet {@code versucht} die
     * Mail-ID, damit ein Anhang, der immer scheitert (z. B. Datei fehlt), nicht jeden Tag erneut Budget
     * kostet und den Lauf festhält.</p>
     */
    public Lauf liesOffeneAnhaengeEin(Long lieferantId, Budget budget, long nachMailId, LongConsumer versucht) {
        List<Email> offene = emailRepository.findByLieferantIdWithAttachments(lieferantId).stream()
                .filter(email -> email.getId() != null && email.getId() > nachMailId)
                .filter(LieferantMailRueckwirkung::hatOffenenBeleg)
                .sorted(Comparator.comparing(Email::getId))
                .toList();
        int dokumente = 0;
        int fehler = 0;
        for (Email email : offene) {
            if (!budget.nimm()) {
                return new Lauf(0, dokumente, fehler, true);
            }
            try {
                int erzeugt = anhaenge.processLieferantAttachments(email);
                if (erzeugt > 0) {
                    dokumente += erzeugt;
                    log.info("[EmailBackfill] Email {}: {} Dokumente aus Anhängen erstellt", email.getId(), erzeugt);
                }
            } catch (Exception e) {
                log.error("[EmailBackfill] Fehler bei Anhang-Verarbeitung für bereits zugeordnete Email {}: {}",
                        email.getId(), e.getClass().getSimpleName());
                fehler++;
            }
            versucht.accept(email.getId());
        }
        return new Lauf(0, dokumente, fehler, false);
    }

    private Lauf ordneZu(Lieferanten lieferant, List<Email> mails, boolean anhaengeEinlesen) {
        int zugeordnet = 0;
        int fehler = 0;
        for (Email email : mails) {
            if (emailRepository.ordneLieferantZuWennFrei(email.getId(), lieferant) != 1) {
                log.info("[EmailBackfill] Email {} inzwischen nicht mehr frei, bleibt unverändert", email.getId());
                continue;
            }
            zugeordnet++;
            log.info("[EmailBackfill] Email {} dem Lieferant {} zugeordnet", email.getId(), lieferant.getId());
            if (!anhaengeEinlesen) {
                continue;
            }
            try {
                int erzeugt = anhaenge.processLieferantAttachments(email);
                log.info("[EmailBackfill] Anhänge für Email {} verarbeitet: {} Dokumente erstellt",
                        email.getId(), erzeugt);
            } catch (Exception e) {
                log.error("[EmailBackfill] Fehler bei Anhang-Verarbeitung für Email {}: {}", email.getId(),
                        e.getClass().getSimpleName());
                fehler++;
            }
        }
        return new Lauf(zugeordnet, 0, fehler, false);
    }

    private void entferneAnfrageVerdacht(Lieferanten lieferant, List<Email> anfragen) {
        List<Long> ids = anfragen.stream().map(Email::getId).toList();
        if (ids.isEmpty()) {
            return;
        }
        int entfernt = emailRepository.entferneAnfrageVerdacht(ids);
        log.info("[EmailBackfill] Anfrage-Verdacht bei {} Emails entfernt (Lieferant {})", entfernt,
                lieferant.getId());
    }

    private static boolean hatOffenenBeleg(Email email) {
        return email.getAttachments() != null && email.getAttachments().stream()
                .anyMatch(att -> !Boolean.TRUE.equals(att.getAiProcessed())
                        && EmailAttachmentProcessingService.isProcessableAttachment(att));
    }

    private static String domainVon(String adresse) {
        if (adresse == null || !adresse.contains("@")) {
            return null;
        }
        return adresse.substring(adresse.lastIndexOf('@') + 1).trim().toLowerCase(Locale.ROOT);
    }
}
