package org.example.kalkulationsprogramm.service;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.repository.LieferantAnsprechpartnerAdresse;
import org.example.kalkulationsprogramm.repository.LieferantAnsprechpartnerRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.util.EmailAdressen;
import org.example.kalkulationsprogramm.util.FreemailDomains;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Einzige Stelle, die entscheidet, welcher Lieferant hinter einer E-Mail-Adresse steckt – für die
 * Zuordnung eingehender und ausgehender Mails (und damit für das Einlesen ihrer Rechnungen und
 * Dokumente), den Spam-Schutz, die Anfrage-Erkennung und die Abmelde-Kopfzeile beim Import.
 *
 * <p><b>Quellen:</b> die Adressen der Lieferanten ({@code Lieferanten.kundenEmails}) und die
 * Adressen ihrer Ansprechpartner ({@code lieferant_ansprechpartner.email}). Jede Adresse zählt
 * genau, ihre Domain zusätzlich für alle anderen Adressen dahinter – außer bei Freemail-Domains
 * ({@link FreemailDomains}): dort zählt nur die genaue Adresse. Ebenso nur genau zählen die Adressen
 * von Handelsvertretern ({@link org.example.kalkulationsprogramm.util.Handelsvertreter}, schreiben für
 * mehrere Lieferanten von der Domain ihrer Agentur) und Adressen auf einer eigenen Firmen-Domain
 * ({@link EigeneMailDomains}, Domains der eigenen Absender-Postfächer).</p>
 *
 * <p><b>Eindeutigkeit:</b> {@link #resolve} ordnet nur zu, wenn Adresse bzw. Domain zu genau einem
 * Lieferanten gehört; gehört sie zu mehreren, gibt es keine Zuordnung (die genauen Adressen bleiben
 * eindeutig). {@link #istLieferantenAdresse} fragt nur „ist das irgendein Lieferant?“ und sagt auch
 * bei mehrdeutigen Adressen und Domains ja.</p>
 *
 * <p><b>Rückwirkung:</b> {@link #reichweite} entscheidet für den Lieferanten-Backfill
 * ({@code EmailBackfillEventListener}), ob eine neue Adresse alle Mails ihrer Domain oder nur die
 * der genauen Adresse mitnimmt – nach denselben Regeln.</p>
 *
 * <p><b>Aktualität:</b> Alles liegt im Speicher (eine Abfrage für die Lieferanten samt Adressen,
 * eine für alle Ansprechpartner-Adressen). Neu geladen wird beim Start, nach dem Speichern eines
 * Lieferanten, nach jedem Anlegen/Ändern/Löschen eines Ansprechpartners (nach dem Commit,
 * {@link #neuLadenNachCommit}), vor jedem Lieferanten-Backfill und zur Sicherheit alle fünf Minuten –
 * für Änderungen, die an diesen Wegen vorbei in die Datenbank kommen. Neuladen läuft nacheinander
 * (Sperre), damit ein älterer Lauf nie einen neueren Stand überschreibt; Lesen bleibt sperrfrei.</p>
 */
@Component
@RequiredArgsConstructor
public class LieferantEmailResolver {

    private final LieferantenRepository lieferantenRepository;
    private final LieferantAnsprechpartnerRepository ansprechpartnerRepository;
    private final EigeneMailDomains eigeneMailDomains;
    private final AtomicReference<Cache> cache = new AtomicReference<>(Cache.empty());
    /** Laden und Setzen eines Stands geschehen am Stück; siehe {@link #refresh()}. */
    private final Object neuLadenSperre = new Object();

    /**
     * @param addresses     genaue Adresse → Lieferant (nur eindeutige)
     * @param domains       Firmen-Domain → Lieferant (nur eindeutige, nie Freemail)
     * @param alleAdressen  jede bekannte Adresse, auch mehrdeutige
     * @param alleDomains   jede bekannte Firmen-Domain, auch mehrdeutige
     * @param nurGenau      Adressen, die nur als Handelsvertreter bekannt sind (Rückwirkung höchstens genau)
     */
    private record Cache(Map<String, Long> addresses,
                         Map<String, Long> domains,
                         Set<String> alleAdressen,
                         Set<String> alleDomains,
                         Set<String> nurGenau,
                         List<String> searchTerms) {
        private static Cache empty() {
            return new Cache(Map.of(), Map.of(), Set.of(), Set.of(), Set.of(), List.of());
        }
    }

    /** Sammelt Adressen und Domains beim Neuladen; mehrdeutige fliegen aus der Zuordnung. */
    private static final class Sammlung {
        private final Map<String, Long> adressen = new HashMap<>();
        private final Map<String, Long> domains = new HashMap<>();
        private final Set<String> mehrdeutigeAdressen = new HashSet<>();
        private final Set<String> mehrdeutigeDomains = new HashSet<>();
        private final Set<String> alleDomains = new HashSet<>();
        private final LinkedHashSet<String> alleAdressen = new LinkedHashSet<>();
        private final Set<String> vertreterAdressen = new HashSet<>();
        private final Set<String> volleAdressen = new HashSet<>();
        private final Set<String> eigeneDomains;

        Sammlung(Set<String> eigeneDomains) {
            this.eigeneDomains = eigeneDomains;
        }

        /** @param nurGenau Handelsvertreter: nur die genaue Adresse, nie die Domain */
        void nimm(Long lieferantId, String raw, boolean nurGenau) {
            String adresse = normalize(raw);
            if (adresse == null || lieferantId == null) {
                return;
            }
            alleAdressen.add(adresse);
            eindeutig(adressen, mehrdeutigeAdressen, adresse, lieferantId);
            (nurGenau ? vertreterAdressen : volleAdressen).add(adresse);
            String domain = domain(adresse);
            if (nurGenau || domain == null || FreemailDomains.istFreemailDomain(domain)
                    || eigeneDomains.contains(domain)) {
                // Vertreter, Freemail, eigene Firmen-Domain: nur die genaue Adresse zählt, nie die Domain
                return;
            }
            alleDomains.add(domain);
            eindeutig(domains, mehrdeutigeDomains, domain, lieferantId);
        }

        private static void eindeutig(Map<String, Long> zuordnung, Set<String> mehrdeutig, String schluessel,
                                      Long lieferantId) {
            if (mehrdeutig.contains(schluessel)) {
                return;
            }
            Long vorhanden = zuordnung.putIfAbsent(schluessel, lieferantId);
            if (vorhanden != null && !vorhanden.equals(lieferantId)) {
                mehrdeutig.add(schluessel);
                zuordnung.remove(schluessel);
            }
        }

        Cache alsCache() {
            Set<String> nurGenau = new HashSet<>(vertreterAdressen);
            nurGenau.removeAll(volleAdressen);
            return new Cache(Map.copyOf(adressen), Map.copyOf(domains), Set.copyOf(alleAdressen),
                    Set.copyOf(alleDomains), Set.copyOf(nurGenau), List.copyOf(alleAdressen));
        }
    }

    @PostConstruct
    public void init() {
        refresh();
    }

    /**
     * Lädt alle Lieferanten- und Ansprechpartner-Adressen neu (drei Abfragen: Lieferanten samt Adressen,
     * Ansprechpartner-Adressen, eigene Postfächer). Ohne eigene Transaktion: Jede Abfrage ist für sich
     * vollständig (die Lieferanten-Adressen kommen per Entity-Graph mit), und Aufrufe aus der eigenen
     * Klasse ({@code @PostConstruct}, Zeitplan) liefen an einem {@code @Transactional} ohnehin vorbei.
     *
     * <p>Nacheinander (Sperre): Sonst könnte ein älterer, langsamer Lauf (Zeitplan, nach dem Commit,
     * Backfill) seinen veralteten Stand nach einem neueren setzen.</p>
     */
    public void refresh() {
        synchronized (neuLadenSperre) {
            Sammlung sammlung = new Sammlung(eigeneMailDomains.alle());
            for (Lieferanten lieferant : lieferantenRepository.findAllWithEmails()) {
                if (lieferant.getKundenEmails() != null) {
                    lieferant.getKundenEmails().forEach(adresse -> sammlung.nimm(lieferant.getId(), adresse, false));
                }
            }
            for (LieferantAnsprechpartnerAdresse person : ansprechpartnerRepository.findeAlleAdressen()) {
                sammlung.nimm(person.lieferantId(), person.email(), person.nurGenaueAdresse());
            }
            cache.set(sammlung.alsCache());
        }
    }

    /** Sicherheitsnetz für Änderungen an den bekannten Wegen vorbei (z. B. SQL-Import). */
    @Scheduled(initialDelay = 300_000, fixedDelay = 300_000)
    public void regelmaessigNeuLaden() {
        refresh();
    }

    /**
     * Lädt nach dem Commit der laufenden Transaktion neu (bei Rollback nicht), ohne Transaktion
     * sofort. So sieht der Mail-Import neue Ansprechpartner-Adressen, sobald sie gespeichert sind.
     */
    public void neuLadenNachCommit() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    refresh();
                }
            });
        } else {
            refresh();
        }
    }

    public List<String> getSearchTerms() {
        return cache.get().searchTerms();
    }

    /**
     * Sucht den Lieferanten hinter einer der Adressen: erst über die genau hinterlegte
     * Adresse, sonst über die Firmen-Domain. Freemail-Domains werden dabei nie
     * ausgewertet, mehrdeutige Adressen und Domains ergeben keinen Treffer.
     */
    public Optional<Long> resolve(Collection<String> addresses) {
        if (addresses == null || addresses.isEmpty()) {
            return Optional.empty();
        }
        Cache data = cache.get();
        for (String raw : addresses) {
            Optional<Long> treffer = resolve(data, raw);
            if (treffer.isPresent()) {
                return treffer;
            }
        }
        return Optional.empty();
    }

    /** Wie {@link #resolve(Collection)} für eine Adresse, auch im Format {@code "Name <a@b.de>"}. */
    public Optional<Long> resolve(String adresse) {
        return resolve(cache.get(), adresse);
    }

    /** Der Lieferant hinter der Adresse (eindeutig über Adresse oder Domain), aus der Datenbank geladen. */
    public Optional<Lieferanten> findeLieferant(String adresse) {
        return resolve(adresse).flatMap(lieferantenRepository::findById);
    }

    /** Wie weit eine neue Adresse eines Lieferanten alte Mails mitnimmt ({@link #reichweite}). */
    public enum Reichweite {
        /** Alle Mails der Firmen-Domain – sie gehört nur diesem Lieferanten. */
        DOMAIN,
        /** Nur Mails genau dieser Adresse (Freemail oder Domain teilen sich mehrere Lieferanten). */
        ADRESSE,
        /** Keine – Adresse ungültig, mehrdeutig oder gehört einem anderen Lieferanten. */
        KEINE
    }

    /**
     * Für die rückwirkende Zuordnung alter Mails: Gehört die Firmen-Domain der Adresse eindeutig diesem
     * Lieferanten, zählen alle Mails der Domain; sonst nur die genaue Adresse, wenn sie eindeutig ihm
     * gehört. Dieselben Regeln wie beim Import ({@link #resolve}); der Aufrufer lädt vorher neu.
     * Adressen, die nur als Handelsvertreter bekannt sind, reichen höchstens bis zur genauen Adresse.
     */
    public Reichweite reichweite(String adresse, Long lieferantId) {
        String normalized = normalize(adresse);
        if (normalized == null || lieferantId == null) {
            return Reichweite.KEINE;
        }
        Cache data = cache.get();
        String domain = domain(normalized);
        if (domain != null && !data.nurGenau().contains(normalized)
                && lieferantId.equals(data.domains().get(domain))) {
            return Reichweite.DOMAIN;
        }
        return lieferantId.equals(data.addresses().get(normalized)) ? Reichweite.ADRESSE : Reichweite.KEINE;
    }

    /**
     * Gehört die Adresse zu irgendeinem Lieferanten – genau hinterlegt oder aus einer seiner
     * Firmen-Domains? Auch bei mehrdeutigen Adressen und Domains {@code true}; Freemail-Domains
     * zählen nur mit der genauen Adresse.
     */
    public boolean istLieferantenAdresse(String adresse) {
        String normalized = normalize(adresse);
        if (normalized == null) {
            return false;
        }
        Cache data = cache.get();
        if (data.alleAdressen().contains(normalized)) {
            return true;
        }
        String domain = domain(normalized);
        return domain != null && data.alleDomains().contains(domain);
    }

    private static Optional<Long> resolve(Cache data, String raw) {
        String normalized = normalize(raw);
        if (normalized == null) {
            return Optional.empty();
        }
        Long supplierId = data.addresses().get(normalized);
        if (supplierId != null) {
            return Optional.of(supplierId);
        }
        String domain = domain(normalized);
        return domain == null ? Optional.empty() : Optional.ofNullable(data.domains().get(domain));
    }

    /** Kleingeschriebene Adresse; aus {@code "Name <a@b.de>"} wird {@code a@b.de}. */
    private static String normalize(String email) {
        if (email == null) {
            return null;
        }
        String trimmed = email.trim().toLowerCase(Locale.ROOT);
        if (trimmed.indexOf('<') >= 0) {
            String gefunden = EmailAdressen.ersteAdresse(trimmed);
            trimmed = gefunden == null ? "" : gefunden;
        }
        if (trimmed.isEmpty() || !trimmed.contains("@")) {
            return null;
        }
        return trimmed;
    }

    private static String domain(String email) {
        int at = email.lastIndexOf('@');
        if (at < 0 || at == email.length() - 1) {
            return null;
        }
        return email.substring(at + 1);
    }
}
