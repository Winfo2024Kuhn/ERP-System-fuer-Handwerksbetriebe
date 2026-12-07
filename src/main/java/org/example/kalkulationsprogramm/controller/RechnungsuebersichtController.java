package org.example.kalkulationsprogramm.controller;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.apache.pdfbox.io.RandomAccessReadBuffer;
import org.apache.pdfbox.multipdf.PDFMergerUtility;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.dto.Rechnungsuebersicht.AusgangsrechnungDto;
import org.example.kalkulationsprogramm.service.LieferantDokumentDateiService;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungLinks;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.example.kalkulationsprogramm.service.RechnungsuebersichtService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Controller für Rechnungsübersicht - Buchhaltungsansicht aller Rechnungen.
 * Ermöglicht Filterung nach Monat/Jahr und PDF-Export für Steuerberater.
 */
@RestController
@RequestMapping("/api/rechnungsuebersicht")
@RequiredArgsConstructor
@Slf4j
public class RechnungsuebersichtController {

    /**
     * Antwort-Header des Gesamt-PDFs: IDs der Eingangsrechnungen (kommagetrennt), die nicht
     * enthalten sind, weil es zu ihnen keine PDF-Datei gibt. Das Frontend nennt sie dem Nutzer.
     */
    static final String HEADER_NICHT_ENTHALTEN = "X-Nicht-Enthalten";

    private static final String MELDUNG_KEINE_PDF =
            "Zu den ausgewählten Rechnungen gibt es keine PDF-Datei. Das Gesamt-PDF kann nicht erstellt werden.";

    private final RechnungsuebersichtService rechnungsuebersichtService;
    private final LieferantGeschaeftsdokumentRepository lieferantGeschaeftsdokumentRepository;
    private final LieferantDokumentZugriffService zugriffService;
    private final LieferantDokumentDateiService dokumentDateiService;

    // ==================== Ausgangsrechnungen (AusgangsGeschaeftsDokument)
    // ====================

    /**
     * Gibt alle Ausgangsrechnungen zurück, optional gefiltert nach Jahr/Monat.
     * Filterung basiert auf rechnungsdatum.
     */
    @GetMapping("/ausgang")
    public ResponseEntity<List<AusgangsrechnungDto>> getAusgangsrechnungen(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) String search) {

        return ResponseEntity.ok(rechnungsuebersichtService.getAusgangsrechnungen(year, month, search));
    }

    // ==================== Eingangsrechnungen (LieferantGeschaeftsdokument)
    // ====================

    /**
     * Gibt alle Eingangsrechnungen zurück, optional gefiltert nach Jahr/Monat.
     * Filterung basiert auf dokumentDatum.
     */
    @GetMapping("/eingang")
    public ResponseEntity<List<EingangsrechnungDto>> getEingangsrechnungen(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) String search,
            Authentication authentication) {

        // Nur Dokumenttypen, die der Angemeldete laut Abteilungsrechten sehen darf (Admin: alle).
        var sichtbareTypen = zugriffService.sichtbareTypen(null, authentication);
        if (sichtbareTypen.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        List<LieferantGeschaeftsdokument> rechnungen;

        if (year != null && month != null) {
            // Filter by year and month
            YearMonth ym = YearMonth.of(year, month);
            LocalDate start = ym.atDay(1);
            LocalDate end = ym.atEndOfMonth();
            rechnungen = lieferantGeschaeftsdokumentRepository.findRechnungenByDatumBetween(start, end);
        } else if (year != null) {
            // Filter by year only
            LocalDate start = LocalDate.of(year, 1, 1);
            LocalDate end = LocalDate.of(year, 12, 31);
            rechnungen = lieferantGeschaeftsdokumentRepository.findRechnungenByDatumBetween(start, end);
        } else {
            // All invoices
            rechnungen = lieferantGeschaeftsdokumentRepository.findAllEingangsrechnungen();
        }

        rechnungen = rechnungen.stream()
                .filter(r -> r.getDokument() != null && sichtbareTypen.get().contains(r.getDokument().getTyp()))
                .collect(Collectors.toList());

        // Apply search filter if present
        if (search != null && !search.isBlank()) {
            String lowerSearch = search.toLowerCase();
            rechnungen = rechnungen.stream()
                    .filter(r -> matchesEingangSearch(r, lowerSearch))
                    .collect(Collectors.toList());
        }

        // Sort by dokumentDatum descending
        rechnungen.sort(Comparator.comparing(
                LieferantGeschaeftsdokument::getDokumentDatum,
                Comparator.nullsLast(Comparator.reverseOrder())));

        List<EingangsrechnungDto> dtos = rechnungen.stream()
                .map(this::toEingangsrechnungDto)
                .collect(Collectors.toList());

        return ResponseEntity.ok(dtos);
    }

    private boolean matchesEingangSearch(LieferantGeschaeftsdokument r, String search) {
        if (r.getDokumentNummer() != null && r.getDokumentNummer().toLowerCase().contains(search))
            return true;
        if (r.getDokumentDatum() != null && r.getDokumentDatum().toString().contains(search))
            return true;
        if (r.getBetragNetto() != null && String.valueOf(r.getBetragNetto()).contains(search))
            return true;
        if (r.getBetragBrutto() != null && String.valueOf(r.getBetragBrutto()).contains(search))
            return true;

        if (r.getDokument() != null && r.getDokument().getLieferant() != null) {
            if (r.getDokument().getLieferant().getLieferantenname() != null &&
                    r.getDokument().getLieferant().getLieferantenname().toLowerCase().contains(search))
                return true;
        }
        return false;
    }

    // ==================== PDF-Merge Endpoint ====================

    /**
     * Führt mehrere PDF-Rechnungen zu einer Datei zusammen.
     * Akzeptiert separate Listen für Ausgangs- und Eingangsrechnungen.
     */
    @PostMapping("/merge-pdf")
    public ResponseEntity<?> mergePdfs(@Valid @RequestBody MergePdfRequest request, Authentication authentication) {
        var sichtbareTypen = zugriffService.sichtbareTypen(null, authentication);
        if (sichtbareTypen.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        log.info("[merge-pdf] Request received: ausgangIds={}, eingangIds={}",
                request.getAusgangIds(), request.getEingangIds());
        List<RandomAccessReadBuffer> buffers = new ArrayList<>();
        try {
            PDFMergerUtility merger = new PDFMergerUtility();

            // Die Auswahl enthält IDs aus AusgangsGeschaeftsDokument.
            if (request.getAusgangIds() != null) {
                for (Long id : request.getAusgangIds()) {
                    byte[] pdfBytes = rechnungsuebersichtService.readAusgangsPdf(id);
                    RandomAccessReadBuffer buffer = new RandomAccessReadBuffer(pdfBytes);
                    buffers.add(buffer);
                    merger.addSource(buffer);
                }
            }

            // Eingangsrechnungen hinzufügen. Eine sichtbare Rechnung ohne PDF-Datei (Datei fehlt,
            // Foto, XML-E-Rechnung) bleibt draußen und wird dem Browser per Header gemeldet – ein
            // Foto im Merger würde sonst das ganze Gesamt-PDF scheitern lassen. Unbekannte und
            // gesperrte IDs bleiben gleichermaßen stumm, damit der Header nichts über sie verrät.
            List<Long> nichtEnthalten = new ArrayList<>();
            if (request.getEingangIds() != null) {
                for (Long id : request.getEingangIds()) {
                    log.info("[merge-pdf] Looking up Eingangsrechnung ID={}", id);
                    var gdOpt = lieferantGeschaeftsdokumentRepository.findById(id);
                    if (gdOpt.isPresent()) {
                        var gd = gdOpt.get();
                        if (gd.getDokument() != null && !sichtbareTypen.get().contains(gd.getDokument().getTyp())) {
                            // Nicht sichtbarer Typ: wie "nicht gefunden" behandeln, nichts preisgeben.
                            log.warn("[merge-pdf] Eingangsrechnung ID={} nicht sichtbar", id);
                        } else if (gd.getDokument() != null) {
                            Path pdfPath = dokumentDateiService.findePdf(gd.getDokument()).orElse(null);
                            if (pdfPath != null) {
                                byte[] pdfBytes = Files.readAllBytes(pdfPath);
                                RandomAccessReadBuffer buffer = new RandomAccessReadBuffer(pdfBytes);
                                buffers.add(buffer);
                                merger.addSource(buffer);
                            } else {
                                // Nur die ID: der Dateiname kann Namen aus der Rechnung enthalten (DSGVO).
                                log.warn("[merge-pdf] Eingangsrechnung ID={} liegt nicht als PDF vor", id);
                                nichtEnthalten.add(id);
                            }
                        } else {
                            log.warn("[merge-pdf] Eingangsrechnung ID={} has no associated dokument", id);
                        }
                    } else {
                        log.warn("[merge-pdf] Eingangsrechnung ID={} not found", id);
                    }
                }
            }

            log.info("[merge-pdf] Total buffers collected: {}", buffers.size());
            if (buffers.isEmpty()) {
                log.warn("[merge-pdf] No valid PDFs found, returning 400");
                return ResponseEntity.badRequest().body(Map.of("message", MELDUNG_KEINE_PDF));
            }

            // Merge to byte array
            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            merger.setDestinationStream(outputStream);
            merger.mergeDocuments(null);

            // Generate filename
            String filename = "Rechnungen_" + LocalDate.now() + ".pdf";

            var antwort = ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                    .contentType(MediaType.APPLICATION_PDF);
            if (!nichtEnthalten.isEmpty()) {
                antwort.header(HEADER_NICHT_ENTHALTEN,
                        nichtEnthalten.stream().map(String::valueOf).collect(Collectors.joining(",")));
            }
            return antwort.body(outputStream.toByteArray());

        } catch (ResponseStatusException e) {
            return ResponseEntity.status(e.getStatusCode()).body(Map.of("message",
                    e.getReason() == null ? "Die ausgewählte Rechnung ist nicht verfügbar." : e.getReason()));
        } catch (Exception e) {
            log.error("Fehler beim Zusammenführen der PDFs", e);
            return ResponseEntity.internalServerError().build();
        } finally {
            for (var buffer : buffers) {
                try { buffer.close(); } catch (IOException ignored) { }
            }
        }
    }

    // ==================== Hilfsmethoden ====================

    private EingangsrechnungDto toEingangsrechnungDto(LieferantGeschaeftsdokument gd) {
        EingangsrechnungDto dto = new EingangsrechnungDto();
        dto.id = gd.getId();
        dto.dokumentNummer = gd.getDokumentNummer();
        dto.dokumentDatum = gd.getDokumentDatum();
        dto.betragNetto = gd.getBetragNetto() != null ? gd.getBetragNetto().doubleValue() : null;
        dto.betragBrutto = gd.getBetragBrutto() != null ? gd.getBetragBrutto().doubleValue() : null;
        dto.bezahlt = Boolean.TRUE.equals(gd.getBezahlt());
        dto.zahlungsart = gd.getZahlungsart();

        if (gd.getDokument() != null) {
            dto.dokumentId = gd.getDokument().getId();
            dto.originalDateiname = gd.getDokument().getEffektiverDateiname();
            dto.originalXmlUrl = ERechnungLinks.originalXmlUrl(gd.getDokument());
            dto.lesefassung = gd.getDokument().isLesefassung();

            if (gd.getDokument().getLieferant() != null) {
                dto.lieferantId = gd.getDokument().getLieferant().getId();
                dto.lieferantName = gd.getDokument().getLieferant().getLieferantenname();
            }

            // PDF-URL - use the correct endpoint without lieferant prefix.
            // Reihenfolge:
            //  1. Auto-erzeugt aus Mobile-Beleg-Scan (beleg-FK gesetzt) -> Beleg-Endpoint
            //     bedient die Vorschau direkt und respektiert die Buchhaltungs-Permissions.
            //  2. E-Mail-Anhang -> Mail-Attachment-Endpoint
            //  3. Manuell hochgeladen -> Lieferanten-Dokument-Endpoint
            if (gd.getDokument().getBeleg() != null) {
                dto.pdfUrl = "/api/buchhaltung/belege/" + gd.getDokument().getBeleg().getId() + "/datei";
            } else if (gd.getDokument().getAttachment() != null) {
                var att = gd.getDokument().getAttachment();
                if (att.getEmail() != null) {
                    dto.pdfUrl = "/api/emails/" + att.getEmail().getId() +
                            "/attachments/" + att.getId();
                }
            } else if (gd.getDokument().getGespeicherterDateiname() != null) {
                dto.pdfUrl = "/api/lieferanten/" + dto.lieferantId +
                        "/dokumente/" + gd.getDokument().getId() + "/download";
            }
        }

        return dto;
    }

    // ==================== DTOs ====================

    public static class EingangsrechnungDto {
        public Long id;
        public Long dokumentId;
        public Long lieferantId;
        public String lieferantName;
        public String dokumentNummer;
        public LocalDate dokumentDatum;
        public Double betragNetto;
        public Double betragBrutto;
        public boolean bezahlt;
        public String zahlungsart;
        public String originalDateiname;
        public String pdfUrl;
        /** Download der Original-XML einer E-Rechnung; {@code null}, wenn der Beleg keine hat. */
        public String originalXmlUrl;
        /** {@code true}: die Anzeige-Datei ist die aus der XML erzeugte Lesefassung. */
        public boolean lesefassung;
    }

    @lombok.Data
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class MergePdfRequest {
        @Size(max = 500)
        private List<@NotNull @Positive Long> ausgangIds;
        @Size(max = 500)
        private List<@NotNull @Positive Long> eingangIds;
    }
}
