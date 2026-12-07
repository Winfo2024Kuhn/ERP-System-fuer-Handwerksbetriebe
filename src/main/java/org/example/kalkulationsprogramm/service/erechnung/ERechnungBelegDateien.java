package org.example.kalkulationsprogramm.service.erechnung;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.LieferantDateiablage;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungLesefassung.NichtUmwandelbar;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Legt fest, welche Dateien zu einem Lieferanten-Beleg mit E-Rechnung gehören: die Anzeige-Datei
 * (nach Möglichkeit ein PDF) und die Original-XML daneben.
 *
 * <ul>
 * <li><b>PDF + XML:</b> Anzeige ist das PDF des Lieferanten, die XML wird vermerkt.</li>
 * <li><b>Nur XML:</b> Aus der XML entsteht die Lesefassung ({@link ERechnungLesefassung}); sie
 * liegt im Lieferanten-Ordner ({@link LieferantDateiablage}) und ist die Anzeige. Scheitert die
 * Umwandlung, entsteht der Beleg trotzdem – dann bleibt die XML die Anzeige.</li>
 * <li><b>PDF kommt später:</b> Das PDF ersetzt die Lesefassung eines vorhandenen Belegs mit
 * derselben Nummer; XML und Geschäftsdaten bleiben. Nur dabei wird eine Datei gelöscht: die vom
 * Programm erzeugte Lesefassung.</li>
 * <li><b>XML kommt später:</b> Hat der Beleg mit derselben Nummer noch keine Original-XML, wird
 * sie dort vermerkt. Anzeige-Datei und Geschäftsdaten bleiben, wie sie sind.</li>
 * </ul>
 * Die XML selbst wird nie verändert und nie automatisch gelöscht – nur wenn ein Admin den Beleg
 * selbst löscht ({@code LieferantDokumentService.loescheDokument}). Geloggt wird nur die Fehlerart, nie ein
 * Dateiname oder Inhalt der Rechnung (DSGVO).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ERechnungBelegDateien {

    /** Die PDF-Kennung {@code %PDF-} darf irgendwo in den ersten 1024 Bytes stehen. */
    private static final int PDF_KENNUNG_SUCHBEREICH = 1024;

    private final ERechnungLesefassung lesefassung;
    private final LieferantDateiablage dateiablage;
    private final LieferantGeschaeftsdokumentRepository geschaeftsdokumentRepository;

    /** Eine schon gespeicherte Datei: Name auf der Platte, Name für die Anzeige, Ort. */
    public record Datei(String gespeicherterName, String anzeigeName, Path pfad) {
    }

    /**
     * Was ein Hand-Upload ergeben hat. {@code analysePfad}/{@code analyseName} zeigen bei einer
     * XML immer auf die XML – ausgelesen wird nie die Lesefassung.
     */
    public record Upload(String originalDateiname, String gespeicherterDateiname, String originalXmlDateiname,
            boolean lesefassung, Path analysePfad, String analyseName) {

        public boolean istXml() {
            return originalXmlDateiname != null;
        }

        /** Alle dabei angelegten Dateien (zum Aufräumen, falls das Speichern des Belegs scheitert). */
        public List<String> gespeicherteNamen() {
            List<String> namen = new ArrayList<>(List.of(gespeicherterDateiname));
            if (originalXmlDateiname != null && !originalXmlDateiname.equals(gespeicherterDateiname)) {
                namen.add(originalXmlDateiname);
            }
            return namen;
        }

        public void uebertrageAuf(LieferantDokument dokument) {
            dokument.setOriginalDateiname(originalDateiname);
            dokument.setGespeicherterDateiname(gespeicherterDateiname);
            dokument.setOriginalXmlDateiname(originalXmlDateiname);
            dokument.setLesefassung(lesefassung);
        }
    }

    /**
     * Setzt die Dateien eines Belegs aus Mail-Anhängen.
     *
     * @param anzeige die Datei, die bisher angezeigt würde (PDF, oder die XML selbst)
     * @param xml     die E-Rechnungs-XML – {@code null} bei einem Beleg ohne XML; dieselbe Datei
     *                wie {@code anzeige}, wenn der Lieferant nur die XML geschickt hat
     */
    public void setzeDateien(LieferantDokument dokument, Long lieferantId, Datei anzeige, Datei xml) {
        dokument.setOriginalDateiname(anzeige.anzeigeName());
        dokument.setGespeicherterDateiname(anzeige.gespeicherterName());
        dokument.setLesefassung(false);
        if (xml == null) {
            return;
        }
        dokument.setOriginalXmlDateiname(xml.gespeicherterName());
        if (xml.gespeicherterName().equals(anzeige.gespeicherterName())) {
            haengeLesefassungAn(dokument, lieferantId, xml);
        }
    }

    /**
     * Altbestand: Stellt einen Beleg, dessen Anzeige-Datei die XML ist, auf die Lesefassung um.
     * Die XML wird in jedem Fall vermerkt, damit sie herunterladbar ist.
     *
     * @return {@code true}, wenn jetzt eine Lesefassung angezeigt wird
     */
    public boolean stelleAufLesefassungUm(LieferantDokument dokument, Path xmlPfad) {
        if (dokument.isLesefassung() || dokument.getLieferant() == null) {
            return false;
        }
        Datei xml = new Datei(dokument.getGespeicherterDateiname(), dokument.getOriginalDateiname(), xmlPfad);
        dokument.setOriginalXmlDateiname(xml.gespeicherterName());
        return haengeLesefassungAn(dokument, dokument.getLieferant().getId(), xml);
    }

    /**
     * Speichert einen Hand-Upload im Lieferanten-Ordner. Bei einer {@code .xml} bleibt sie als
     * Original liegen und die Lesefassung wird daneben gelegt.
     */
    public Upload speichereUpload(Long lieferantId, MultipartFile datei) throws IOException {
        var gespeichert = dateiablage.speichereDokument(lieferantId, datei);
        loescheBeiRollback(lieferantId, gespeichert.gespeicherterDateiname());
        if (!endetAuf(gespeichert.originalDateiname(), ".xml")) {
            return new Upload(gespeichert.originalDateiname(), gespeichert.gespeicherterDateiname(), null, false,
                    gespeichert.pfad(), gespeichert.originalDateiname());
        }
        Optional<LieferantDateiablage.GespeicherteDatei> pdf = erzeugeLesefassung(lieferantId,
                gespeichert.pfad(), gespeichert.originalDateiname());
        return new Upload(
                pdf.map(LieferantDateiablage.GespeicherteDatei::originalDateiname)
                        .orElse(gespeichert.originalDateiname()),
                pdf.map(LieferantDateiablage.GespeicherteDatei::gespeicherterDateiname)
                        .orElse(gespeichert.gespeicherterDateiname()),
                gespeichert.gespeicherterDateiname(), pdf.isPresent(),
                gespeichert.pfad(), gespeichert.originalDateiname());
    }

    /**
     * Import-Fenster, die Dokumentnummer gibt es beim Lieferanten schon: Gehört der Upload zu dem
     * vorhandenen Beleg? Ein PDF ersetzt dessen Lesefassung ({@link #ersetzeLesefassungDurchUpload}),
     * eine XML wird als Original vermerkt ({@link #vermerkeSpaetereXmlAusUpload}).
     *
     * <p>Nur am PC: Ein Mobil-Scan darf Typen hochladen, die sein Nutzer nicht sehen darf – er
     * bekäme sonst den vorhandenen Beleg zurück. Für ihn bleibt jede vorhandene Nummer ein Doppel.
     *
     * <p>Der Beleg ist in der laufenden Transaktion geladen; die Änderung wird mit ihr
     * festgeschrieben. Lässt sich die Datei nicht ablegen, rollt die Ausnahme sie zurück.
     *
     * @return der ergänzte Beleg – leer, wenn der Upload ein Doppel ist
     */
    public Optional<LieferantDokument> ordneUploadVorhandenemBelegZu(Long lieferantId, String dokumentNummer,
            LieferantDokumentTyp typ, MultipartFile datei, boolean mobil) {
        if (mobil) {
            return Optional.empty();
        }
        try {
            Optional<LieferantDokument> beleg = ersetzeLesefassungDurchUpload(lieferantId, dokumentNummer, typ, datei);
            return beleg.isPresent() ? beleg
                    : vermerkeSpaetereXmlAusUpload(lieferantId, dokumentNummer, typ, datei);
        } catch (IOException e) {
            // Nur die Fehlerart: Die Meldung kann Pfad und Originalnamen tragen (DSGVO).
            throw new UncheckedIOException("Datei zum vorhandenen Beleg nicht gespeichert: "
                    + e.getClass().getSimpleName(), new IOException(e.getClass().getSimpleName()));
        }
    }

    /**
     * PDF kommt später (Mail): Hat der Lieferant schon einen Beleg mit dieser Nummer, der nur
     * eine Lesefassung zeigt, wird das PDF dessen Anzeige-Datei.
     *
     * @param typ erkannter Dokumenttyp des PDFs, {@code null} = unbekannt; ein anderer Typ als
     *            der des Belegs (z. B. Lieferschein mit gleicher Nummer) ersetzt nichts
     * @return der umgestellte Beleg – leer, wenn es keinen passenden gibt
     */
    public Optional<LieferantDokument> ersetzeLesefassung(Long lieferantId, String dokumentNummer,
            LieferantDokumentTyp typ, String pdfGespeicherterName, String pdfAnzeigeName) {
        Optional<LieferantDokument> beleg = findeBelegMitLesefassung(lieferantId, dokumentNummer, typ);
        beleg.ifPresent(dokument -> stelleAufPdfUm(dokument, lieferantId, pdfGespeicherterName, pdfAnzeigeName));
        return beleg;
    }

    /**
     * PDF kommt später (Hand-Upload): wie {@link #ersetzeLesefassung}, speichert das PDF aber
     * erst, wenn es einen passenden Beleg gibt. Nur echte PDFs (Endung und Inhalt).
     */
    public Optional<LieferantDokument> ersetzeLesefassungDurchUpload(Long lieferantId, String dokumentNummer,
            LieferantDokumentTyp typ, MultipartFile datei) throws IOException {
        if (!endetAuf(datei.getOriginalFilename(), ".pdf") || !istPdf(datei)) {
            return Optional.empty();
        }
        Optional<LieferantDokument> beleg = findeBelegMitLesefassung(lieferantId, dokumentNummer, typ);
        if (beleg.isEmpty()) {
            return beleg;
        }
        var gespeichert = dateiablage.speichereDokument(lieferantId, datei);
        loescheBeiRollback(lieferantId, gespeichert.gespeicherterDateiname());
        stelleAufPdfUm(beleg.get(), lieferantId, gespeichert.gespeicherterDateiname(),
                gespeichert.originalDateiname());
        return beleg;
    }

    /**
     * XML kommt später (Mail): Hat der Lieferant schon einen Beleg mit dieser Nummer ohne
     * Original-XML, wird die XML dort als Original vermerkt. Anzeige-Datei, {@code lesefassung}
     * und Geschäftsdaten bleiben unverändert – der Nutzer kann sie schon bearbeitet haben.
     *
     * @return der ergänzte Beleg – leer, wenn es keinen passenden gibt (dann bleibt es ein Doppel)
     */
    public Optional<LieferantDokument> vermerkeSpaetereXml(Long lieferantId, String dokumentNummer,
            LieferantDokumentTyp typ, String xmlGespeicherterName) {
        if (xmlGespeicherterName == null || xmlGespeicherterName.isBlank()) {
            return Optional.empty();
        }
        Optional<LieferantDokument> beleg = findeBelegOhneXml(lieferantId, dokumentNummer, typ);
        beleg.ifPresent(dokument -> {
            dokument.setOriginalXmlDateiname(xmlGespeicherterName);
            log.info("Später eingetroffene E-Rechnungs-XML an Dokument {} vermerkt", dokument.getId());
        });
        return beleg;
    }

    /**
     * XML kommt später (Hand-Upload): wie {@link #vermerkeSpaetereXml}, speichert die XML aber
     * erst, wenn es einen passenden Beleg gibt – und behält sie nur, wenn sie wirklich die
     * E-Rechnung mit dieser Nummer ist (die Nummer im Formular kommt vom Browser).
     */
    public Optional<LieferantDokument> vermerkeSpaetereXmlAusUpload(Long lieferantId, String dokumentNummer,
            LieferantDokumentTyp typ, MultipartFile datei) throws IOException {
        if (!endetAuf(datei.getOriginalFilename(), ".xml") || datei.getSize() > ERechnungLesefassung.MAX_BYTES) {
            return Optional.empty();
        }
        Optional<LieferantDokument> beleg = findeBelegOhneXml(lieferantId, dokumentNummer, typ);
        if (beleg.isEmpty()) {
            return beleg;
        }
        var gespeichert = dateiablage.speichereDokument(lieferantId, datei);
        String nummerInXml = AnhangPaarung.rechnungsnummer(gespeichert.pfad());
        if (nummerInXml == null || !nummerInXml.strip().equalsIgnoreCase(dokumentNummer.strip())) {
            dateiablage.loescheDokument(lieferantId, gespeichert.gespeicherterDateiname());
            return Optional.empty();
        }
        loescheBeiRollback(lieferantId, gespeichert.gespeicherterDateiname());
        beleg.get().setOriginalXmlDateiname(gespeichert.gespeicherterDateiname());
        log.info("Später hochgeladene E-Rechnungs-XML an Dokument {} vermerkt", beleg.get().getId());
        return beleg;
    }

    /** Beleg mit dieser Nummer, der ein PDF (oder Bild) zeigt und noch keine Original-XML hat. */
    private Optional<LieferantDokument> findeBelegOhneXml(Long lieferantId, String dokumentNummer,
            LieferantDokumentTyp typ) {
        return belegeMitNummer(lieferantId, dokumentNummer, typ)
                .filter(dokument -> dokument.getOriginalXmlDateiname() == null && !dokument.isLesefassung()
                        && !endetAuf(dokument.getGespeicherterDateiname(), ".xml"))
                .findFirst();
    }

    private Optional<LieferantDokument> findeBelegMitLesefassung(Long lieferantId, String dokumentNummer,
            LieferantDokumentTyp typ) {
        return belegeMitNummer(lieferantId, dokumentNummer, typ).filter(LieferantDokument::isLesefassung).findFirst();
    }

    private Stream<LieferantDokument> belegeMitNummer(Long lieferantId, String dokumentNummer,
            LieferantDokumentTyp typ) {
        if (lieferantId == null || dokumentNummer == null || dokumentNummer.isBlank()) {
            return Stream.empty();
        }
        return geschaeftsdokumentRepository.findByLieferantIdAndDokumentNummer(lieferantId, dokumentNummer).stream()
                .map(LieferantGeschaeftsdokument::getDokument)
                .filter(Objects::nonNull)
                .filter(dokument -> typ == null || typ == dokument.getTyp());
    }

    private void stelleAufPdfUm(LieferantDokument dokument, Long lieferantId, String pdfGespeicherterName,
            String pdfAnzeigeName) {
        String alteLesefassung = dokument.getGespeicherterDateiname();
        dokument.setGespeicherterDateiname(pdfGespeicherterName);
        dokument.setOriginalDateiname(pdfAnzeigeName);
        dokument.setLesefassung(false);
        loescheNachCommit(lieferantId, alteLesefassung);
        log.info("Lesefassung von Dokument {} durch das PDF des Lieferanten ersetzt", dokument.getId());
    }

    private boolean haengeLesefassungAn(LieferantDokument dokument, Long lieferantId, Datei xml) {
        Optional<LieferantDateiablage.GespeicherteDatei> pdf = erzeugeLesefassung(lieferantId, xml.pfad(),
                xml.anzeigeName());
        pdf.ifPresent(datei -> {
            dokument.setGespeicherterDateiname(datei.gespeicherterDateiname());
            dokument.setOriginalDateiname(datei.originalDateiname());
            dokument.setLesefassung(true);
            loescheWennBelegNichtGespeichert(lieferantId, datei.gespeicherterDateiname(), dokument);
        });
        return pdf.isPresent();
    }

    /** Erzeugt die Lesefassung und legt sie im Lieferanten-Ordner ab – leer, wenn es nicht geht. */
    private Optional<LieferantDateiablage.GespeicherteDatei> erzeugeLesefassung(Long lieferantId, Path xmlPfad,
            String xmlAnzeigeName) {
        try {
            byte[] pdf = lesefassung.erzeuge(xmlPfad);
            var gespeichert = dateiablage.speichereInhalt(lieferantId, pdf, pdfName(xmlAnzeigeName));
            loescheBeiRollback(lieferantId, gespeichert.gespeicherterDateiname());
            return Optional.of(gespeichert);
        } catch (NichtUmwandelbar e) {
            log.error("Lesefassung der E-Rechnung für Lieferant {} nicht erzeugt: {}", lieferantId, e.grund());
        } catch (IOException | RuntimeException e) {
            log.error("Lesefassung der E-Rechnung für Lieferant {} nicht gespeichert: {}", lieferantId,
                    e.getClass().getSimpleName());
        }
        return Optional.empty();
    }

    /** {@code rechnung.xml} → {@code rechnung.pdf}. */
    private static String pdfName(String xmlName) {
        String name = xmlName == null || xmlName.isBlank() ? "e-rechnung.xml" : xmlName;
        String ohneEndung = endetAuf(name, ".xml") ? name.substring(0, name.length() - 4) : name;
        return ohneEndung + ".pdf";
    }

    private static boolean endetAuf(String name, String endung) {
        return name != null && name.toLowerCase(Locale.ROOT).endsWith(endung);
    }

    private static boolean istPdf(MultipartFile datei) throws IOException {
        try (InputStream in = datei.getInputStream()) {
            return new String(in.readNBytes(PDF_KENNUNG_SUCHBEREICH), StandardCharsets.ISO_8859_1).contains("%PDF-");
        }
    }

    /** Rollt die laufende Transaktion zurück, soll die gerade angelegte Datei nicht verwaist liegen bleiben. */
    private void loescheBeiRollback(Long lieferantId, String gespeicherterName) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    dateiablage.loescheDokument(lieferantId, gespeicherterName);
                }
            }
        });
    }

    /**
     * Die Transaktion wird festgeschrieben, der Beleg wurde aber nie gespeichert (ein Fehler
     * danach wurde abgefangen, z. B. je Mail-Anhang): Dann gehört die Lesefassung zu nichts und
     * verschwindet wieder. Den Rollback deckt {@link #loescheBeiRollback} ab.
     */
    private void loescheWennBelegNichtGespeichert(Long lieferantId, String gespeicherterName,
            LieferantDokument dokument) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_COMMITTED && dokument.getId() == null) {
                    dateiablage.loescheDokument(lieferantId, gespeicherterName);
                }
            }
        });
    }

    /** Löscht erst, wenn die Umstellung festgeschrieben ist – ohne Transaktion sofort. */
    private void loescheNachCommit(Long lieferantId, String gespeicherterName) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            dateiablage.loescheDokument(lieferantId, gespeicherterName);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                dateiablage.loescheDokument(lieferantId, gespeicherterName);
            }
        });
    }
}
