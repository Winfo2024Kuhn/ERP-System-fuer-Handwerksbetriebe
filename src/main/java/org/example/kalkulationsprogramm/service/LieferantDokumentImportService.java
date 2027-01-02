package org.example.kalkulationsprogramm.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.BankkontoDto;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.dokumentanalyse.DokumentVorschau;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungBelegDateien;
import org.example.kalkulationsprogramm.service.fassung.FassungsVergleich;
import org.example.kalkulationsprogramm.service.fassung.NummernPruefung;
import org.example.kalkulationsprogramm.service.lieferantbankverbindung.BankverbindungNachBelegSpeichern;
import org.example.kalkulationsprogramm.util.MwstSatz;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Manueller Dokument-Import beim Lieferanten: Schritt 1 liest eine Datei aus, ohne sie zu
 * speichern ({@link #analysiere}), Schritt 2 legt Datei, Dokument und die geprüften
 * Geschäftsdaten an ({@link #importiere}). Rechte und Existenz des Lieferanten prüft der Controller.
 */
@Service
@RequiredArgsConstructor
public class LieferantDokumentImportService {

    private static final Logger log = LoggerFactory.getLogger(LieferantDokumentImportService.class);

    private final DokumentVorschau dokumentVorschau;
    private final ERechnungBelegDateien belegDateien;
    private final LieferantDokumentRepository lieferantDokumentRepository;
    private final LieferantGeschaeftsdokumentRepository geschaeftsdokumentRepository;
    private final BelegZuordnungService belegZuordnungService;
    private final LieferantStandardKostenstelleAutoAssigner standardKostenstelleAutoAssigner;
    private final BankverbindungNachBelegSpeichern bankverbindung;
    private final ZugferdExtractorService zugferdExtractor;
    private final NummernPruefung nummernPruefung;

    /**
     * Analysiert die Datei in einer temporären Kopie (wird danach gelöscht). Bei Sammel-PDFs
     * (z. B. Amazon) kommt je erkannter Rechnung ein Eintrag; erkennt die Analyse nichts,
     * ein leerer Eintrag ({@code analyseQuelle = "KEINE"}), den der Benutzer von Hand ausfüllt.
     * {@code analyzeResponse} ist nie {@code null}, und Nicht-Erkanntes bleibt leer.
     *
     * @throws org.example.kalkulationsprogramm.exception.UngueltigeEingabeException bei leerer oder falscher Datei
     */
    public List<LieferantDokumentDto.MultiInvoiceAnalyzeResponse> analysiere(MultipartFile datei)
            throws IOException {
        String name = DokumentDateiPruefung.pruefe(datei);
        // Der Name vom Gerät kommt nie in den Pfad, nur die geprüfte Endung.
        Path tempPath = Path.of(System.getProperty("java.io.tmpdir"))
                .resolve(UUID.randomUUID() + DokumentDateiPruefung.endung(name));
        datei.transferTo(tempPath);
        try {
            var ergebnisse = dokumentVorschau.analyzeFileForMultipleInvoices(tempPath, name);
            if (ergebnisse.isEmpty()) {
                ergebnisse.add(LieferantDokumentDto.MultiInvoiceAnalyzeResponse.builder()
                        .pageRange("alle")
                        .analyzeResponse(nichtsErkannt())
                        .build());
            }
            ergebnisse.stream().filter(e -> e.getAnalyzeResponse() == null)
                    .forEach(e -> e.setAnalyzeResponse(nichtsErkannt()));
            return ergebnisse;
        } finally {
            Files.deleteIfExists(tempPath);
        }
    }

    private static LieferantDokumentDto.AnalyzeResponse nichtsErkannt() {
        return LieferantDokumentDto.AnalyzeResponse.builder()
                .dokumentTyp(LieferantDokumentTyp.RECHNUNG)
                .aiConfidence(0.0)
                .analyseQuelle("KEINE")
                .build();
    }

    /**
     * Hat der Lieferant dieses Dokument schon ({@link NummernPruefung})? Dieselbe Nummer auf einem Dokument anderer Art
     * stört nicht, ein geändertes Angebot und eine geänderte Auftragsbestätigung auch nicht. Artikel kennt die Eingabe
     * nicht, es zählen Datum, Beträge und Liefertermin.
     */
    public boolean nummerVergeben(Long lieferantId, LieferantDokumentTyp typ,
            LieferantDokumentDto.ImportRequest request) {
        return nummernPruefung.istVergeben(lieferantId, request.getDokumentNummer(), new FassungsVergleich.Stand(typ,
                request.getDokumentDatum(), request.getBetragNetto(), request.getBetragBrutto(),
                request.getLiefertermin(), null));
    }

    /**
     * PDF oder XML kommt später: Gehört die Datei zum vorhandenen Beleg mit derselben Nummer,
     * wird sie dort ergänzt (siehe {@link ERechnungBelegDateien#ordneUploadVorhandenemBelegZu}).
     *
     * @return der ergänzte Beleg; leer, wenn die Datei ein echtes Doppel ist
     */
    @Transactional
    public Optional<LieferantDokument> ergaenzeVorhandenenBeleg(Long lieferantId, String dokumentNummer,
            LieferantDokumentTyp typ, MultipartFile datei) {
        try {
            var beleg = belegDateien.ordneUploadVorhandenemBelegZu(lieferantId, dokumentNummer, typ, datei);
            // Nach dem Ergänzen neu einordnen: Ein neues PDF nennt vielleicht die Auftragsnummer
            beleg.ifPresent(belegZuordnungService::ordneEin);
            return beleg;
        } catch (UncheckedIOException e) {
            log.warn("Datei zum vorhandenen Beleg konnte nicht gespeichert werden: {}", e.getClass().getSimpleName());
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    /**
     * Speichert Datei, Dokument und die vom Benutzer geprüften Geschäftsdaten, sucht die passende
     * Bestellung und setzt die Standard-Kostenstelle des Lieferanten. Das gelesene Bankkonto wird nach dem
     * Speichern abgeglichen ({@link BankverbindungNachBelegSpeichern}). Die Angaben gelten danach als von Hand
     * geprüft, kein späteres Auslesen überschreibt sie. Bezahlt ist das Dokument nur mit {@code bereitsGezahlt = true}.
     *
     * @param request        schon geprüft ({@link ImportAngabenPruefung})
     * @param hochgeladenVon wer hochlädt, darf fehlen
     * @throws ResponseStatusException 500, wenn etwas scheitert – die Transaktion rollt zurück,
     *                                 die abgelegten Dateien räumt {@link ERechnungBelegDateien} weg
     */
    @Transactional
    public LieferantDokument importiere(Lieferanten lieferant, LieferantDokumentTyp typ, MultipartFile datei,
            LieferantDokumentDto.ImportRequest request, Mitarbeiter hochgeladenVon) {
        try {
            // Bei einer XML-E-Rechnung zusätzlich die Lesefassung als Anzeige
            var gespeichert = belegDateien.speichereUpload(lieferant.getId(), datei);

            var dokument = new LieferantDokument();
            dokument.setLieferant(lieferant);
            dokument.setTyp(typ);
            gespeichert.uebertrageAuf(dokument);
            dokument.setUploadDatum(LocalDateTime.now());
            dokument.setUploadedBy(hochgeladenVon);
            dokument = lieferantDokumentRepository.save(dokument);

            // Mit @MapsId muss zuerst das Child gespeichert werden
            var geschaeftsdaten = geschaeftsdokumentRepository.saveAndFlush(
                    geschaeftsdaten(dokument, request, eRechnungsQuelle(gespeichert)));
            dokument.setGeschaeftsdaten(geschaeftsdaten);
            dokument = lieferantDokumentRepository.save(dokument);

            // Das Konto kommt vom Browser: nur ein Vorschlag, der Abgleich prüft es und legt es unbestätigt an.
            bankverbindung.meldeAn(dokument, BankkontoDto.alsGelesen(request.getBankkonto()));

            // Beleg ist da -> passende Bestellung suchen (Fehler werden dort nur protokolliert)
            belegZuordnungService.ordneEin(dokument);
            try {
                standardKostenstelleAutoAssigner.applyIfApplicable(dokument);
            } catch (Exception e) {
                // Kostenstelle ist ein Vorschlag; der Import bleibt gültig.
            }
            return dokument;
        } catch (Exception e) {
            // Nur die Fehlerart: Die Meldung kann Pfad und Originalnamen vom Gerät enthalten (DSGVO).
            log.warn("Import des Lieferanten-Dokuments fehlgeschlagen: {}", e.getClass().getSimpleName());
            // Ausnahme statt fertiger Antwort: Nur so rollt die Transaktion zurück.
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    /**
     * „XML“, „ZUGFERD“ oder {@code null}. Entschieden wird an der abgelegten Datei, nicht an einer Angabe
     * des Browsers.
     */
    private String eRechnungsQuelle(ERechnungBelegDateien.Upload datei) {
        if (datei.istXml()) {
            return datei.lesefassung() ? "XML" : null;
        }
        boolean pdf = datei.analysePfad() != null
                && datei.analysePfad().toString().toLowerCase(Locale.ROOT).endsWith(".pdf");
        return pdf && zugferdExtractor.enthaeltRechnungsdaten(datei.analysePfad()) ? "ZUGFERD" : null;
    }

    private static LieferantGeschaeftsdokument geschaeftsdaten(LieferantDokument dokument,
            LieferantDokumentDto.ImportRequest request, String eRechnungsQuelle) {
        var daten = new LieferantGeschaeftsdokument();
        daten.setDokument(dokument);
        daten.setDokumentNummer(request.getDokumentNummer());
        daten.setDokumentDatum(request.getDokumentDatum());
        daten.setBetragNetto(request.getBetragNetto());
        daten.setBetragBrutto(request.getBetragBrutto());
        daten.setMwstSatz(MwstSatz.alsAnteil(request.getMwstSatz()));
        daten.setLiefertermin(request.getLiefertermin());
        daten.setZahlungsziel(request.getZahlungsziel());
        daten.setBestellnummer(request.getBestellnummer());
        daten.setReferenzNummer(request.getReferenzNummer());
        daten.setSkontoTage(request.getSkontoTage());
        daten.setSkontoProzent(request.getSkontoProzent());
        daten.setNettoTage(request.getNettoTage());
        daten.markiereAutomatischBezahltWenn(request.getBereitsGezahlt(), LocalDate.now());
        daten.setZahlungsart(request.getZahlungsart());
        daten.setAiConfidence(1.0); // Benutzer-verifiziert = 100%
        daten.setAnalysiertAm(LocalDateTime.now());
        if (eRechnungsQuelle != null) {
            // Die Werte stammen aus der XML (strukturiert), nicht aus einer KI-Auswertung.
            daten.setDatenquelle(eRechnungsQuelle);
            daten.setVerifiziert(true);
        }
        // Auf dem Papier steht eine Gutschrift meist mit Plus; hier zählt sie immer als Minderung.
        DokumentBetragsvorzeichen.normalisiereGutschrift(daten, dokument.getTyp());
        daten.alsVonHandGeprueftMarkieren();
        return daten;
    }
}
