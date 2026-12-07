package org.example.kalkulationsprogramm.controller;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import org.example.kalkulationsprogramm.config.MobilePrincipal;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.service.LieferantDateiablage;
import org.example.kalkulationsprogramm.service.LieferantDokumentDateiService;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungLesefassung;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungLesefassung.Grund;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungLesefassung.NichtUmwandelbar;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungLinks;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * E-Rechnung am Lieferanten-Beleg: Download der Original-XML und Vorschau der Lesefassung.
 * Eigener Controller neben {@link LieferantenController}, damit dieser nicht weiter wächst.
 * Beide Wege sind nur für den PC gedacht und stehen nicht in der {@code MobileApiPolicy}.
 */
@RestController
@RequestMapping("/api/lieferanten")
@RequiredArgsConstructor
@Slf4j
public class LieferantERechnungController {

    private static final String MELDUNG_KEINE_XML = "Bitte eine XML-Datei auswählen.";
    private static final String MELDUNG_ZU_GROSS = "Die Datei ist zu groß (höchstens 10 MB).";
    private static final String MELDUNG_KEINE_E_RECHNUNG = "Die Datei ist keine lesbare E-Rechnung.";

    private final LieferantenRepository lieferantenRepository;
    private final LieferantDokumentZugriffService zugriffService;
    private final LieferantDokumentDateiService dokumentDateiService;
    private final ERechnungLesefassung lesefassung;

    /**
     * Die Original-XML einer E-Rechnung, unverändert und immer als Download (nie inline: eine XML
     * könnte im Browser Skripte ausführen). Rechte wie beim Download des Belegs: nur wer den
     * Dokumenttyp sehen darf; alles andere antwortet 404, damit nichts verraten wird.
     */
    @GetMapping("/{lieferantId}/dokumente/{dokumentId}/original-xml")
    public ResponseEntity<byte[]> originalXml(@PathVariable Long lieferantId, @PathVariable Long dokumentId,
            Authentication authentication) {
        var sichtbareTypen = zugriffService.sichtbareTypen(null, authentication);
        if (sichtbareTypen.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        LieferantDokument dokument = zugriffService
                .sichtbaresDokument(lieferantId, dokumentId, sichtbareTypen.get()).orElse(null);
        if (dokument == null) {
            return ResponseEntity.notFound().build();
        }
        Path datei = dokumentDateiService.findeOriginalXml(dokument).orElse(null);
        if (datei == null) {
            return ResponseEntity.notFound().build();
        }
        try {
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_XML)
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            alsDownload(ERechnungLinks.originalXmlDateiname(dokument)).toString())
                    .header("X-Content-Type-Options", "nosniff")
                    .cacheControl(CacheControl.noCache().cachePrivate())
                    .body(Files.readAllBytes(datei));
        } catch (IOException e) {
            // Nur die Fehlerart: der Pfad trägt den Dateinamen aus der Rechnung (DSGVO).
            log.warn("Original-XML von Dokument {} nicht lesbar: {}", dokumentId, e.getClass().getSimpleName());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Vorschau: macht aus einer hochgeladenen XML-E-Rechnung die Lesefassung und gibt sie als PDF
     * zurück. Gespeichert wird nichts. Rechte wie beim Auslesen ({@code /dokumente/analyze}).
     */
    @PostMapping(value = "/{id}/dokumente/lesefassung", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<byte[]> lesefassung(@PathVariable Long id, @RequestPart("datei") MultipartFile datei) {
        if (MobilePrincipal.current() != null) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        if (!lieferantenRepository.existsById(id)) {
            return ResponseEntity.notFound().build();
        }
        // Der Name vom Browser entscheidet nur über „XML oder nicht“ – er wird nirgends als Pfad benutzt.
        String name = LieferantDateiablage.bereinigterDateiname(datei.getOriginalFilename(), "");
        if (datei.isEmpty() || !name.toLowerCase(Locale.ROOT).endsWith(".xml")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, MELDUNG_KEINE_XML);
        }
        if (datei.getSize() > ERechnungLesefassung.MAX_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, MELDUNG_ZU_GROSS);
        }
        try {
            byte[] pdf = lesefassung.erzeuge(datei.getBytes());
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_PDF)
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            ContentDisposition.inline().filename("Lesefassung.pdf").build().toString())
                    .header("X-Content-Type-Options", "nosniff")
                    .cacheControl(CacheControl.noStore())
                    .body(pdf);
        } catch (NichtUmwandelbar e) {
            log.info("Vorschau der Lesefassung nicht möglich: {}", e.grund());
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    e.grund() == Grund.ZU_GROSS ? MELDUNG_ZU_GROSS : MELDUNG_KEINE_E_RECHNUNG);
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, MELDUNG_KEINE_E_RECHNUNG);
        }
    }

    /** {@code attachment; filename="…"}; bei Umlauten zusätzlich RFC-5987-kodiert. */
    private static ContentDisposition alsDownload(String dateiname) {
        boolean nurAscii = dateiname.chars().allMatch(zeichen -> zeichen >= 0x20 && zeichen < 0x7F);
        return nurAscii
                ? ContentDisposition.attachment().filename(dateiname).build()
                : ContentDisposition.attachment().filename(dateiname, StandardCharsets.UTF_8).build();
    }
}
