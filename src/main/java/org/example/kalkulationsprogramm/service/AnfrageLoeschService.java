package org.example.kalkulationsprogramm.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.AnfrageDokument;
import org.example.kalkulationsprogramm.domain.AnfrageGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.repository.AnfrageDokumentRepository;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.repository.KundeRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.example.kalkulationsprogramm.service.terminkalender.AnfrageKalenderBereinigung;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Löscht eine Anfrage – nur, solange noch nichts Geschäftsrelevantes an ihr hängt – und auf Wunsch den
 * danach verwaisten Kunden ({@code DELETE /api/anfragen/{id}}).
 *
 * <p>Transaktionen: Die Prüfung und das Löschen der Anfrage samt Kalender-Bereinigung laufen in
 * <b>einer</b> Transaktion ({@link TransactionTemplate}); {@link AnfrageKalenderBereinigung} tritt ihr bei
 * ({@code REQUIRED}), Rückmelde-Termine verschwinden also nur, wenn die Anfrage wirklich gelöscht wird.
 * Der verwaiste Kunde folgt danach in einer eigenen Transaktion ({@code REQUIRES_NEW}). Deshalb hat
 * {@link #loescheMitPruefung} bewusst kein {@code @Transactional}: Die Prüfung „hat der Kunde noch
 * Anfragen?“ muss das Löschen der Anfrage schon committet sehen, und ein Datenbankfehler beim Kunden darf
 * das Löschen der Anfrage nicht zurückrollen (PostgreSQL bricht eine Transaktion nach einem Fehler ab).
 */
@Service
public class AnfrageLoeschService {
    private static final Logger log = LoggerFactory.getLogger(AnfrageLoeschService.class);
    private static final String NICHT_GEFUNDEN_HINWEIS = "Anfrage existiert nicht (mehr).";

    private final AnfrageRepository anfrageRepository;
    private final DateiSpeicherService dateiSpeicherService;
    private final AnfrageDokumentRepository anfrageDokumentRepository;
    private final KundeRepository kundeRepository;
    private final EmailRepository emailRepository;
    private final ProjektRepository projektRepository;
    private final AusgangsGeschaeftsDokumentRepository ausgangsGeschaeftsDokumentRepository;
    private final Path mailAttachmentBaseDir;
    private final TransactionTemplate transaktion;
    private final AnfrageKalenderBereinigung kalenderBereinigung;

    public AnfrageLoeschService(AnfrageRepository anfrageRepository,
            DateiSpeicherService dateiSpeicherService,
            AnfrageDokumentRepository anfrageDokumentRepository,
            KundeRepository kundeRepository,
            EmailRepository emailRepository,
            ProjektRepository projektRepository,
            AusgangsGeschaeftsDokumentRepository ausgangsGeschaeftsDokumentRepository,
            @Value("${file.mail-attachment-dir}") String mailAttachmentDir,
            TransactionTemplate transaktion,
            AnfrageKalenderBereinigung kalenderBereinigung) {
        this.anfrageRepository = anfrageRepository;
        this.dateiSpeicherService = dateiSpeicherService;
        this.anfrageDokumentRepository = anfrageDokumentRepository;
        this.kundeRepository = kundeRepository;
        this.emailRepository = emailRepository;
        this.projektRepository = projektRepository;
        this.ausgangsGeschaeftsDokumentRepository = ausgangsGeschaeftsDokumentRepository;
        this.mailAttachmentBaseDir = (mailAttachmentDir == null || mailAttachmentDir.isBlank()) ? null
                : Path.of(mailAttachmentDir).toAbsolutePath().normalize().resolve("email");
        this.transaktion = transaktion;
        this.kalenderBereinigung = kalenderBereinigung;
    }

    /** Ergebnis des Löschens; der Name geht als {@code grund} in die Antwort. */
    public enum LoeschGrund {
        OK,
        NICHT_GEFUNDEN,
        EMAIL_VORHANDEN,
        DATEI_VORHANDEN,
        GESCHAEFTSDOKUMENT_VORHANDEN,
        EMAIL_VERSENDET,
        BENUTZER_NOTIZ_VORHANDEN,
        IN_PROJEKT_UMGEWANDELT
    }

    public record LoeschResult(LoeschGrund grund, boolean kundeMitgeloescht, String hinweis) {
        public boolean ok() { return grund == LoeschGrund.OK; }
    }

    private record AnfrageGeloescht(LoeschResult ergebnis, Long kundeId) {
        static AnfrageGeloescht gesperrt(LoeschGrund grund, String hinweis) {
            return new AnfrageGeloescht(new LoeschResult(grund, false, hinweis), null);
        }
    }

    /**
     * Löscht eine Anfrage nur, wenn noch nichts Geschäftsrelevantes dranhängt
     * (keine Postfach-Mails, keine Geschäftsdokumente, kein E-Mail-Versand,
     * keine Notiz von einem echten Mitarbeiter, nicht in ein Projekt
     * umgewandelt). Bilder/Notizen vom Funnel-System dürfen vorhanden sein.
     *
     * <p>Wenn {@code cascadeKunde} gesetzt ist und der Kunde nach dem Löschen
     * keine weitere Anfrage und kein Projekt mehr hätte, wird er ebenfalls
     * gelöscht (typisch für Spaß-Funnel-Anfragen mit frischem Phantom-Kunden).
     *
     * <p>Bewusst zwei Transaktionen (siehe Klassenkommentar): erst die Anfrage, dann der Kunde. Hängt der
     * Kunde noch an anderen Daten (Lieferantenrechnung, Kalender ...), scheitert nur dessen Löschen – die
     * Anfrage bleibt gelöscht.
     */
    public LoeschResult loescheMitPruefung(Long id, boolean cascadeKunde) {
        AnfrageGeloescht geloescht = transaktion.execute(status -> loescheAnfrage(id));
        if (geloescht == null) {
            return new LoeschResult(LoeschGrund.NICHT_GEFUNDEN, false, NICHT_GEFUNDEN_HINWEIS);
        }
        if (!geloescht.ergebnis().ok() || !cascadeKunde || geloescht.kundeId() == null) {
            return geloescht.ergebnis();
        }
        boolean kundeWeg = loescheKundeFallsVerwaist(geloescht.kundeId());
        return new LoeschResult(LoeschGrund.OK, kundeWeg,
                kundeWeg ? "Anfrage und verwaister Kunde gelöscht." : "Anfrage gelöscht.");
    }

    /** Prüft und löscht die Anfrage (läuft in der Transaktion von {@link #loescheMitPruefung}). */
    private AnfrageGeloescht loescheAnfrage(Long id) {
        Anfrage anfrage = anfrageRepository.findById(id).orElse(null);
        if (anfrage == null) {
            return AnfrageGeloescht.gesperrt(LoeschGrund.NICHT_GEFUNDEN, NICHT_GEFUNDEN_HINWEIS);
        }
        if (anfrage.getProjekt() != null) {
            return AnfrageGeloescht.gesperrt(LoeschGrund.IN_PROJEKT_UMGEWANDELT,
                    "Anfrage ist bereits in ein Projekt umgewandelt – Löschen nicht möglich.");
        }
        if (anfrage.getEmailVersandDatum() != null) {
            return AnfrageGeloescht.gesperrt(LoeschGrund.EMAIL_VERSENDET,
                    "Es wurde bereits eine E-Mail zu dieser Anfrage versendet.");
        }
        // Die automatische Eingangsbestätigung einer Webseiten-Anfrage ist keine Korrespondenz:
        // Sie sperrt das Löschen nicht und bleibt danach unter „Gesendet“ stehen (Issue #272).
        List<Email> emails = emailRepository.findByAnfrageOrderBySentAtDesc(anfrage);
        if (emails.stream().anyMatch(e -> !e.isAutomatischeBestaetigung())) {
            return AnfrageGeloescht.gesperrt(LoeschGrund.EMAIL_VORHANDEN,
                    "An dieser Anfrage hängen bereits E-Mails – nicht löschbar.");
        }
        List<AnfrageDokument> docs = anfrageDokumentRepository.findByAnfrageId(anfrage.getId());
        AnfrageGeloescht gesperrt = pruefeDokumenteUndNotizen(anfrage, docs);
        if (gesperrt != null) {
            return gesperrt;
        }

        Kunde kunde = anfrage.getKunde();
        loescheDateien(anfrage, docs);
        for (Email bestaetigung : emails) {
            bestaetigung.clearAssignment();
            emailRepository.save(bestaetigung);
        }
        deleteEmailAttachmentsDirectory(anfrage.getId());
        kalenderBereinigung.vorDemLoeschen(anfrage.getId());
        anfrageRepository.delete(anfrage);
        anfrageRepository.flush();

        return new AnfrageGeloescht(new LoeschResult(LoeschGrund.OK, false, "Anfrage gelöscht."),
                kunde != null ? kunde.getId() : null);
    }

    /** Dateien, Geschäftsdokumente und Notizen echter Mitarbeiter sperren das Löschen; sonst {@code null}. */
    private AnfrageGeloescht pruefeDokumenteUndNotizen(Anfrage anfrage, List<AnfrageDokument> docs) {
        if (docs.stream().anyMatch(AnfrageGeschaeftsdokument.class::isInstance)) {
            return AnfrageGeloescht.gesperrt(LoeschGrund.GESCHAEFTSDOKUMENT_VORHANDEN,
                    "An dieser Anfrage hängen Angebote/Auftragsbestätigungen.");
        }
        if (!docs.isEmpty()) {
            return AnfrageGeloescht.gesperrt(LoeschGrund.DATEI_VORHANDEN,
                    "An dieser Anfrage hängen Dateien – bitte zuerst entfernen.");
        }
        if (!ausgangsGeschaeftsDokumentRepository.findByAnfrageIdOrderByDatumDesc(anfrage.getId()).isEmpty()) {
            return AnfrageGeloescht.gesperrt(LoeschGrund.GESCHAEFTSDOKUMENT_VORHANDEN,
                    "An dieser Anfrage hängen ausgehende Geschäftsdokumente.");
        }
        boolean nurFunnelNotizen = anfrage.getNotizen() == null || anfrage.getNotizen().stream()
                .allMatch(n -> n.getMitarbeiter() != null
                        && AnfrageFunnelService.SYSTEM_MITARBEITER_KENNUNG.equals(n.getMitarbeiter().getSystemKennung()));
        if (!nurFunnelNotizen) {
            return AnfrageGeloescht.gesperrt(LoeschGrund.BENUTZER_NOTIZ_VORHANDEN,
                    "Es wurden bereits Bautagebuch-Notizen erfasst.");
        }
        return null;
    }

    private void loescheDateien(Anfrage anfrage, List<AnfrageDokument> docs) {
        for (AnfrageDokument d : docs) {
            try {
                dateiSpeicherService.loescheAnfrageDatei(d.getId());
            } catch (Exception ignored) {
            }
        }
        // Funnel-Bautagebuch: Notizen werden per Cascade entfernt, die physischen
        // Bild-Dateien hängen aber im uploads-Verzeichnis und müssen separat weg.
        if (anfrage.getNotizen() != null) {
            anfrage.getNotizen().stream()
                    .filter(n -> n.getBilder() != null)
                    .flatMap(n -> n.getBilder().stream())
                    .forEach(bild -> {
                        try {
                            dateiSpeicherService.loescheBild("/api/images/" + bild.getGespeicherterDateiname());
                        } catch (Exception ignored) {
                        }
                    });
        }
    }

    /**
     * Löscht den Kunden in einer eigenen Transaktion, wenn er weder Anfragen noch
     * Projekte mehr hat. Hängt er noch an anderen Daten, wirft die Datenbank -
     * dann bleibt er einfach bestehen.
     */
    private boolean loescheKundeFallsVerwaist(Long kundeId) {
        // Immer eine eigene Transaktion - auch falls jemand die Methode spaeter in
        // eine aeussere Transaktion einbettet
        TransactionTemplate eigeneTransaktion = new TransactionTemplate(transaktion.getTransactionManager());
        eigeneTransaktion.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        try {
            return Boolean.TRUE.equals(eigeneTransaktion.execute(status -> {
                if (!anfrageRepository.findByKundeId(kundeId).isEmpty()
                        || !projektRepository.findByKundenId_Id(kundeId).isEmpty()) {
                    return false;
                }
                Kunde kunde = kundeRepository.findById(kundeId).orElse(null);
                if (kunde == null) {
                    return false;
                }
                kundeRepository.delete(kunde);
                // Fremdschluessel-Fehler hier ausloesen, nicht erst beim Commit
                kundeRepository.flush();
                return true;
            }));
        } catch (DataIntegrityViolationException e) {
            log.info("Kunde {} bleibt bestehen - er wird noch von anderen Daten verwendet.", kundeId);
            return false;
        }
    }

    private void deleteEmailAttachmentsDirectory(Long anfrageId) {
        if (anfrageId == null || mailAttachmentBaseDir == null) {
            return;
        }
        Path directory = mailAttachmentBaseDir.resolve(String.valueOf(anfrageId));
        if (!Files.exists(directory)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(directory)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                }
            });
        } catch (IOException ignored) {
        }
    }
}
