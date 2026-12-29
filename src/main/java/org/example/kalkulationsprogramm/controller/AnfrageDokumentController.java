package org.example.kalkulationsprogramm.controller;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.config.MobilePrincipal;
import org.example.kalkulationsprogramm.domain.AnfrageDokument;
import org.example.kalkulationsprogramm.domain.AnfrageGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.DokumentGruppe;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageDokumentResponseDto;
import org.example.kalkulationsprogramm.mapper.AnfrageDokumentMapper;
import org.example.kalkulationsprogramm.service.AngemeldeterMitarbeiterService;
import org.example.kalkulationsprogramm.service.DateiSpeicherService;
import org.example.kalkulationsprogramm.service.MobileObjectAccessService;
import org.example.kalkulationsprogramm.service.dateistaende.DokumentStaende;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.text.Collator;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Dokumente einer Anfrage hochladen, auflisten und löschen, unter {@code /api/anfragen}. */
@RestController
@RequestMapping("/api/anfragen")
@RequiredArgsConstructor
public class AnfrageDokumentController {
    private final DateiSpeicherService dateiSpeicherService;
    private final AngemeldeterMitarbeiterService angemeldeterMitarbeiter;
    private final AnfrageDokumentMapper anfrageDokumentMapper;
    private final DokumentStaende dokumentStaende;

    @PostMapping(value = "/{anfrageID}/dokumente", consumes = { MediaType.MULTIPART_FORM_DATA_VALUE })
    public ResponseEntity<List<AnfrageDokumentResponseDto>> uploadDokument(@PathVariable Long anfrageID,
            @RequestParam("datei") List<MultipartFile> dateien,
            @RequestParam(value = "gruppe", required = false) DokumentGruppe gruppe,
            @RequestParam(value = "staende", defaultValue = "false") boolean staende,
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
            dokumentStaende.nachHochladen(staende, dtos);
            return ResponseEntity.ok(dtos);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(null);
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
        dokumentStaende.ergaenze(dtos);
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
        } catch (ResponseStatusException e) {
            throw e; // z. B. 409, wenn gerade ein früherer Stand gesichert wird
        } catch (Exception e) {
            return ResponseEntity.notFound().build();
        }
    }
}
