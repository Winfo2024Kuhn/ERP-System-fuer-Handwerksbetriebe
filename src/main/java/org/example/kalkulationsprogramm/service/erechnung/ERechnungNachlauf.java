package org.example.kalkulationsprogramm.service.erechnung;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;

import org.example.kalkulationsprogramm.domain.EmailAttachment;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.repository.EmailAttachmentRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.LieferantDokumentDateiService;
import org.example.kalkulationsprogramm.service.erechnung.AnhangPaarung.Anhang;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import lombok.extern.slf4j.Slf4j;

/**
 * Nachlauf über den Altbestand der Lieferanten-Belege mit E-Rechnung. Idempotent, in Blöcken von
 * {@value #BLOCK} und mit einer kurzen Transaktion je Beleg – nie alle Zeilen auf einmal.
 *
 * <ol>
 * <li><b>Anzeige-Datei ist noch die XML:</b> Liegt in derselben Mail die passende PDF
 * ({@link AnhangPaarung}), wird sie die Anzeige. Sonst entsteht die Lesefassung
 * ({@link ERechnungBelegDateien#stelleAufLesefassungUm}). Scheitert die Umwandlung, bleibt der
 * Beleg, wie er ist – nur die XML wird vermerkt.</li>
 * <li><b>Alte PDF+XML-Paare:</b> Die XML hängt als Mail-Anhang am Beleg, ist aber noch nicht als
 * Original-XML vermerkt. Sie wird nachgetragen, wenn die Datei auf der Platte liegt – erst dann
 * bietet die Oberfläche den XML-Download an.</li>
 * <li><b>Alte Nummern:</b> Früher wurde bei CII-XML die Profilkennung ({@code urn:…}) als
 * Dokumentnummer gespeichert. Sie wird durch die Rechnungsnummer aus der Original-XML ersetzt –
 * auch bei bezahlten und genehmigten Rechnungen, denn die Profilkennung war nie eine
 * Rechnungsnummer. Ohne lesbare XML bleibt der Beleg, wie er ist.</li>
 * </ol>
 * An den Geschäftsdaten ändert sich nur diese Nummer; Beträge, Freigabe und Zahlstatus bleiben.
 * Kein KI-Aufruf.
 */
@Service
@Slf4j
public class ERechnungNachlauf {

    static final int BLOCK = 50;

    /** Spaltenlänge von {@code lieferant_geschaeftsdokument.dokument_nummer}. */
    private static final int MAX_NUMMER_ZEICHEN = 50;

    private final LieferantDokumentRepository dokumentRepository;
    private final LieferantGeschaeftsdokumentRepository geschaeftsdokumentRepository;
    private final EmailAttachmentRepository anhangRepository;
    private final LieferantDokumentDateiService dokumentDateiService;
    private final ERechnungBelegDateien belegDateien;
    private final TransactionTemplate transaktion;

    public ERechnungNachlauf(LieferantDokumentRepository dokumentRepository,
            LieferantGeschaeftsdokumentRepository geschaeftsdokumentRepository,
            EmailAttachmentRepository anhangRepository, LieferantDokumentDateiService dokumentDateiService,
            ERechnungBelegDateien belegDateien, PlatformTransactionManager transactionManager) {
        this.dokumentRepository = dokumentRepository;
        this.geschaeftsdokumentRepository = geschaeftsdokumentRepository;
        this.anhangRepository = anhangRepository;
        this.dokumentDateiService = dokumentDateiService;
        this.belegDateien = belegDateien;
        this.transaktion = new TransactionTemplate(transactionManager);
    }

    /**
     * @param anhangPfad Ort der Datei eines Mail-Anhangs (kennt auch die alten Ordner-Strukturen)
     * @return Anzahl der Belege, die jetzt ein PDF anzeigen (PDF aus der Mail oder Lesefassung)
     */
    public int stelleAltbestandUm(Function<EmailAttachment, Path> anhangPfad) {
        int aufPdf = inBloecken(nachId -> dokumentRepository.findIdsMitXmlAnzeigedatei(nachId, PageRequest.of(0, BLOCK)),
                id -> stelleDokumentUm(id, anhangPfad));
        int vermerkt = inBloecken(nachId -> anhangRepository.findIdsXmlAnhaengeOhneVermerk(nachId, PageRequest.of(0, BLOCK)),
                this::vermerkeXml);
        // Zuletzt, damit auch Belege dabei sind, deren XML gerade erst vermerkt wurde
        int berichtigt = inBloecken(
                nachId -> dokumentRepository.findIdsMitProfilkennungAlsNummer(nachId, PageRequest.of(0, BLOCK)),
                this::berichtigeNummer);
        log.info("Nachlauf E-Rechnung: {} Belege zeigen jetzt ein PDF, bei {} wurde die XML vermerkt, "
                + "bei {} die Dokumentnummer berichtigt", aufPdf, vermerkt, berichtigt);
        return aufPdf;
    }

    /** Läuft blockweise über aufsteigende IDs; jeder Eintrag in eigener Transaktion. */
    private int inBloecken(Function<Long, List<Long>> naechsterBlock, Predicate<Long> schritt) {
        int erledigt = 0;
        long nachId = 0L;
        while (true) {
            List<Long> ids = naechsterBlock.apply(nachId);
            if (ids.isEmpty()) {
                return erledigt;
            }
            for (Long id : ids) {
                try {
                    if (Boolean.TRUE.equals(transaktion.execute(status -> schritt.test(id)))) {
                        erledigt++;
                    }
                } catch (RuntimeException e) {
                    // Nur ID und Fehlerart: Meldungen können Dateinamen aus der Rechnung nennen (DSGVO).
                    log.error("Nachlauf E-Rechnung fehlgeschlagen für ID {}: {}", id, e.getClass().getSimpleName());
                }
            }
            nachId = ids.get(ids.size() - 1);
        }
    }

    private boolean stelleDokumentUm(Long dokumentId, Function<EmailAttachment, Path> anhangPfad) {
        LieferantDokument dokument = dokumentRepository.findById(dokumentId).orElse(null);
        if (dokument == null || dokument.isLesefassung() || !istXml(dokument.getGespeicherterDateiname())) {
            return false;
        }
        EmailAttachment xmlAnhang = anhangRepository.findByLieferantDokumentId(dokumentId).stream()
                .filter(anhang -> istXml(anhang.getOriginalFilename()))
                .findFirst().orElse(null);
        EmailAttachment pdf = xmlAnhang == null ? null : findePdfInDerselbenMail(xmlAnhang, dokument, anhangPfad);
        boolean umgestellt;
        if (pdf != null) {
            dokument.setOriginalXmlDateiname(dokument.getGespeicherterDateiname());
            dokument.setGespeicherterDateiname(pdf.getStoredFilename());
            dokument.setOriginalDateiname(pdf.getOriginalFilename());
            if (pdf.getLieferantDokument() == null) {
                pdf.setAiProcessed(true);
                pdf.setAiProcessedAt(LocalDateTime.now());
                pdf.setLieferantDokument(dokument);
                anhangRepository.save(pdf);
            }
            umgestellt = true;
        } else {
            Path xmlPfad = dokumentDateiService.findeDatei(dokument).orElse(null);
            if (xmlPfad == null && xmlAnhang != null) {
                xmlPfad = anhangPfad.apply(xmlAnhang);
            }
            if (xmlPfad == null || !Files.isRegularFile(xmlPfad)) {
                return false;
            }
            umgestellt = belegDateien.stelleAufLesefassungUm(dokument, xmlPfad);
        }
        dokumentRepository.save(dokument);
        return umgestellt;
    }

    /**
     * Die PDF zur XML in derselben Mail. Nur PDFs, die noch zu keinem anderen Dokument gehören
     * und deren Datei auf der Platte liegt – sonst zeigte der Beleg danach ins Leere.
     */
    private static EmailAttachment findePdfInDerselbenMail(EmailAttachment xmlAnhang, LieferantDokument dokument,
            Function<EmailAttachment, Path> anhangPfad) {
        if (xmlAnhang.getEmail() == null || xmlAnhang.getEmail().getAttachments() == null) {
            return null;
        }
        List<EmailAttachment> pdfs = new ArrayList<>();
        List<Anhang> kandidaten = new ArrayList<>();
        long xmlAnzahl = 0;
        for (EmailAttachment anhang : xmlAnhang.getEmail().getAttachments()) {
            if (Boolean.TRUE.equals(anhang.getInlineAttachment())) {
                continue;
            }
            if (istXml(anhang.getOriginalFilename())) {
                xmlAnzahl++;
            } else if (istPdf(anhang.getOriginalFilename())) {
                LieferantDokument vorhanden = anhang.getLieferantDokument();
                boolean freiOderEigen = vorhanden == null || Objects.equals(vorhanden.getId(), dokument.getId());
                Path pfad = anhangPfad.apply(anhang);
                if (freiOderEigen && pfad != null && Files.isRegularFile(pfad)) {
                    pdfs.add(anhang);
                    kandidaten.add(new Anhang(anhang.getId(), anhang.getOriginalFilename(), pfad));
                }
            }
        }
        String nummer = dokument.getGeschaeftsdaten() != null ? dokument.getGeschaeftsdaten().getDokumentNummer()
                : null;
        if (nummer == null || nummer.isBlank() || AnhangPaarung.istProfilkennung(nummer)) {
            nummer = AnhangPaarung.rechnungsnummer(anhangPfad.apply(xmlAnhang));
        }
        Anhang treffer = AnhangPaarung.findePdfZurNummer(nummer, kandidaten, kandidaten.size() == 1 && xmlAnzahl == 1);
        return treffer == null ? null : pdfs.get(kandidaten.indexOf(treffer));
    }

    /** Trägt bei einem alten PDF+XML-Paar die XML als Original nach, wenn ihre Datei da ist. */
    private boolean vermerkeXml(Long anhangId) {
        EmailAttachment anhang = anhangRepository.findById(anhangId).orElse(null);
        LieferantDokument dokument = anhang == null ? null : anhang.getLieferantDokument();
        if (dokument == null || dokument.getOriginalXmlDateiname() != null || anhang.getStoredFilename() == null) {
            return false;
        }
        dokument.setOriginalXmlDateiname(anhang.getStoredFilename());
        if (dokumentDateiService.findeOriginalXml(dokument).isEmpty()) {
            dokument.setOriginalXmlDateiname(null);
            return false;
        }
        dokumentRepository.save(dokument);
        return true;
    }

    /** Ersetzt die Profilkennung durch die Rechnungsnummer aus der Original-XML. */
    private boolean berichtigeNummer(Long dokumentId) {
        LieferantDokument dokument = dokumentRepository.findById(dokumentId).orElse(null);
        if (dokument == null || dokument.getGeschaeftsdaten() == null) {
            return false;
        }
        String alt = dokument.getGeschaeftsdaten().getDokumentNummer();
        String neu = dokumentDateiService.findeOriginalXml(dokument).map(AnhangPaarung::rechnungsnummer).orElse(null);
        if (!AnhangPaarung.istProfilkennung(alt) || neu == null || AnhangPaarung.istProfilkennung(neu)
                || neu.length() > MAX_NUMMER_ZEICHEN) {
            return false;
        }
        if (geschaeftsdokumentRepository.ersetzeDokumentNummer(dokumentId, alt, neu) == 0) {
            return false;
        }
        // Je Beleg nachvollziehbar, aber ohne die Nummer (DSGVO)
        log.info("Nachlauf E-Rechnung: Dokumentnummer von Dokument {} berichtigt", dokumentId);
        return true;
    }

    private static boolean istXml(String name) {
        return new Anhang(null, name, null).istXml();
    }

    private static boolean istPdf(String name) {
        return new Anhang(null, name, null).istPdf();
    }
}
