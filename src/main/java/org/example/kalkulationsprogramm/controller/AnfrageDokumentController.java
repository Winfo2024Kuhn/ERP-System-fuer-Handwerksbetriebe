package org.example.kalkulationsprogramm.controller;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.config.MobilePrincipal;
import org.example.kalkulationsprogramm.domain.AnfrageDokument;
import org.example.kalkulationsprogramm.domain.AnfrageGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.DokumentGruppe;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageDokumentResponseDto;
import org.example.kalkulationsprogramm.dto.Zugferd.ZugferdDaten;
import org.example.kalkulationsprogramm.exception.FirmenstammdatenUnvollstaendigException;
import org.example.kalkulationsprogramm.mapper.AnfrageDokumentMapper;
import org.example.kalkulationsprogramm.service.AngemeldeterMitarbeiterService;
import org.example.kalkulationsprogramm.service.DateiSpeicherService;
import org.example.kalkulationsprogramm.service.MobileObjectAccessService;
import org.example.kalkulationsprogramm.service.PdfAiExtractorService;
import org.example.kalkulationsprogramm.service.ZugferdErstellService;
import org.example.kalkulationsprogramm.service.ZugferdExtractorService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.text.Collator;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** Dokumente einer Anfrage und E-Rechnung (ZUGFeRD) lesen und erzeugen, unter {@code /api/anfragen}. */
@RestController
@RequestMapping("/api/anfragen")
@Slf4j
@RequiredArgsConstructor
public class AnfrageDokumentController {
    private final DateiSpeicherService dateiSpeicherService;
    private final ZugferdErstellService zugferdErstellService;
    private final ZugferdExtractorService zugferdExtractorService;
    private final PdfAiExtractorService pdfAiExtractorService;
    private final AngemeldeterMitarbeiterService angemeldeterMitarbeiter;
    private final AnfrageDokumentMapper anfrageDokumentMapper;

    @PostMapping(value = "/zugferd/extract", consumes = { MediaType.MULTIPART_FORM_DATA_VALUE })
    public ResponseEntity<ZugferdDaten> extractZugferd(@RequestParam("datei") MultipartFile datei) {
        try {
            Path temp = Files.createTempFile("zugferd-", ".pdf.html");
            Files.copy(datei.getInputStream(), temp, StandardCopyOption.REPLACE_EXISTING);
            ZugferdDaten daten = zugferdExtractorService.extract(temp.toString(), datei.getOriginalFilename());
            Files.deleteIfExists(temp);
            return ResponseEntity.ok(daten);
        } catch (IOException e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
        }
    }

    /**
     * KI-gestützte PDF-Analyse für Anfragen/Auftragsbestätigungen.
     * Verwendet die gleiche KI wie bei Projekten.
     */
    @PostMapping(value = "/zugferd/extract-ai", consumes = { MediaType.MULTIPART_FORM_DATA_VALUE })
    public ResponseEntity<ZugferdDaten> extractZugferdWithAi(@RequestParam("datei") MultipartFile datei,
            @RequestParam(value = "dokumentTyp", required = false) String dokumentTyp) {
        try {
            Path temp = Files.createTempFile("zugferd-anfrage-ai-", ".pdf");
            Files.copy(datei.getInputStream(), temp, StandardCopyOption.REPLACE_EXISTING);

            // KI-Analyse mit explizitem Dokumenttyp (Default: Angebot für diesen
            // Controller)
            String typeToUse = (dokumentTyp != null && !dokumentTyp.isBlank()) ? dokumentTyp : "Angebot";
            Optional<ZugferdDaten> aiResult = pdfAiExtractorService.analyze(temp.toString(), typeToUse);

            ZugferdDaten daten;
            if (aiResult.isPresent()) {
                daten = aiResult.get();
                // Falls Dokumenttyp leer, setze basierend auf Dateiname oder Default
                if (daten.getGeschaeftsdokumentart() == null || daten.getGeschaeftsdokumentart().isBlank()) {
                    daten.setGeschaeftsdokumentart(detectDocTypeFromFilename(datei.getOriginalFilename()));
                }
            } else {
                // Fallback auf Standard-Extraktion
                daten = zugferdExtractorService.extract(temp.toString(), datei.getOriginalFilename());
            }

            Files.deleteIfExists(temp);
            return ResponseEntity.ok(daten);
        } catch (IOException e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
        }
    }

    private String detectDocTypeFromFilename(String filename) {
        if (filename == null)
            return "Angebot";
        String lower = filename.toLowerCase();
        if (lower.contains("auftragsbestätigung") || lower.contains("auftragsbestaetigung") || lower.contains("ab_")
                || lower.contains("ab-"))
            return "Auftragsbestätigung";
        return "Angebot";
    }

    @PostMapping(value = "/{anfrageID}/dokumente", consumes = { MediaType.MULTIPART_FORM_DATA_VALUE })
    public ResponseEntity<List<AnfrageDokumentResponseDto>> uploadDokument(@PathVariable Long anfrageID,
            @RequestParam("datei") List<MultipartFile> dateien,
            @RequestParam(value = "gruppe", required = false) DokumentGruppe gruppe,
            Authentication authentication) {
        try {
            if (MobilePrincipal.current() != null && gruppe != DokumentGruppe.BILDER) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
            }
            if (MobilePrincipal.current() != null
                    && !dateien.stream().allMatch(MobileObjectAccessService::istErlaubtesMobilBild)) {
                return ResponseEntity.badRequest().build();
            }
            DokumentGruppe verwendeteGruppe = gruppe != null ? gruppe : DokumentGruppe.DIVERSE_DOKUMENTE;
            // Ohne zugeordneten Mitarbeiter bleibt der Hochlader leer.
            Mitarbeiter uploadedBy = angemeldeterMitarbeiter.handelnderMitarbeiter(authentication).orElse(null);
            List<AnfrageDokumentResponseDto> dtos = dateien.stream().map(datei -> {
                AnfrageDokument dokument = dateiSpeicherService.speichereAnfragesDatei(datei, anfrageID,
                        verwendeteGruppe, uploadedBy);
                return anfrageDokumentMapper.toDto(dokument);
            }).toList();
            return ResponseEntity.ok(dtos);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(null);
        }
    }

    @PostMapping(value = "/{anfrageID}/zugferd", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> erzeugeZugferd(@PathVariable Long anfrageID,
            @RequestPart("datei") MultipartFile pdf,
            @RequestPart("zugferdDaten") ZugferdDaten daten) {
        Path original = null;
        Path zugferdPfad = null;
        try {
            original = Files.createTempFile("zugferd-original-", ".pdf.html");
            Files.copy(pdf.getInputStream(), original, StandardCopyOption.REPLACE_EXISTING);

            // Das hochgeladene PDF zeigt nur einen Betrag: eine Sammelposition daraus. Positionen,
            // Abzüge und Verweise aus der Anfrage würden das XML vom PDF lösen.
            daten.setArtikelPositionen(new ArrayList<>());
            daten.setAbzuege(new ArrayList<>());
            daten.setVorrechnungen(new ArrayList<>());
            zugferdPfad = zugferdErstellService.erzeuge(original.toString(), daten);

            AnfrageGeschaeftsdokument dokument = dateiSpeicherService
                    .speichereAnfragesZugferdDatei(zugferdPfad, pdf.getOriginalFilename(), anfrageID, daten);
            AnfrageDokumentResponseDto dto = anfrageDokumentMapper.toDto(dokument);

            return ResponseEntity.status(HttpStatus.CREATED).body(dto);
        } catch (FirmenstammdatenUnvollstaendigException | ResponseStatusException e) {
            // Fehlende Firmendaten, 0 % ohne Grund oder § 13b ohne USt-IdNr.:
            // sprechende Antwort über den RestExceptionHandler
            throw e;
        } catch (Exception e) {
            log.error("ZUGFeRD-Erstellung für Anfrage {} fehlgeschlagen", anfrageID, e);
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("message", "Die E-Rechnung konnte nicht erstellt werden."));
        } finally {
            loescheTempDatei(original);
            loescheTempDatei(zugferdPfad);
        }
    }

    private static void loescheTempDatei(Path datei) {
        if (datei == null) {
            return;
        }
        try {
            Files.deleteIfExists(datei);
        } catch (IOException ignored) {
            // Temp-Aufräumen darf die Antwort nicht kippen
        }
    }

    @GetMapping("/{anfrageID}/dokumente")
    public ResponseEntity<List<AnfrageDokumentResponseDto>> listeDokumente(@PathVariable Long anfrageID,
            @RequestParam(value = "gruppe", required = false) DokumentGruppe gruppe) {
        List<AnfrageDokument> dokumente = dateiSpeicherService.holeDokumenteZuAnfrage(anfrageID);
        if (MobilePrincipal.current() != null) {
            dokumente = dokumente.stream().filter(MobileObjectAccessService::canReadAnfrageDokument).toList();
        }
        // Filter by DokumentGruppe if specified
        if (gruppe != null) {
            dokumente = dokumente.stream()
                    .filter(d -> d.getDokumentGruppe() == gruppe)
                    .toList();
        }
        List<AnfrageDokumentResponseDto> dtos = dokumente.stream().map(anfrageDokumentMapper::toDto).toList();
        return ResponseEntity.ok(dtos);
    }

    /**
     * Sendbare Dokumente (Anfrage/Auftragsbestätigung) für E-Mail-Versand-Dropdown.
     * Analog zu ProjektController.emailDokumente().
     */
    @GetMapping("/{anfrageID}/email-dokumente")
    public ResponseEntity<List<AnfrageDokumentResponseDto>> emailDokumente(@PathVariable Long anfrageID) {
        List<AnfrageDokument> dokumente = dateiSpeicherService.holeDokumenteZuAnfrage(anfrageID);
        if (MobilePrincipal.current() != null) {
            dokumente = dokumente.stream().filter(MobileObjectAccessService::canReadAnfrageDokument).toList();
        }
        List<AnfrageDokumentResponseDto> dtos = dokumente.stream()
                .filter(d -> {
                    boolean isBusiness = d instanceof AnfrageGeschaeftsdokument;
                    String name = d.getOriginalDateiname() != null ? d.getOriginalDateiname().toLowerCase() : "";
                    boolean isPdf = (d.getDateityp() != null && d.getDateityp().toLowerCase().contains("pdf"))
                            || name.endsWith(".pdf") || name.endsWith(".pdf.html");
                    boolean isDrawing = name.contains("zeichnung") || name.contains("entwurf");
                    return isBusiness || (isPdf && isDrawing);
                })
                .map(anfrageDokumentMapper::toDto)
                .toList();

        // Sortieren: neueste zuerst, dann alphabetisch
        Comparator<LocalDate> dateDesc = Comparator
                .nullsLast(Comparator.naturalOrder());
        Collator collator = Collator.getInstance(Locale.GERMANY);
        collator.setStrength(Collator.PRIMARY);

        dtos = dtos.stream()
                .sorted(Comparator
                        .comparing(AnfrageDokumentResponseDto::getUploadDatum, dateDesc.reversed())
                        .thenComparing(AnfrageDokumentResponseDto::getOriginalDateiname,
                                Comparator.nullsLast(collator)))
                .toList();
        return ResponseEntity.ok(dtos);
    }

    @DeleteMapping("/{anfrageID}/dokumente/{dokumentID}")
    public ResponseEntity<Void> loescheDokument(@PathVariable Long anfrageID, @PathVariable Long dokumentID) {
        try {
            dateiSpeicherService.loescheAnfrageDatei(dokumentID);
            return ResponseEntity.noContent().build();
        } catch (Exception e) {
            return ResponseEntity.notFound().build();
        }
    }
}
