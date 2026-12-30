package org.example.kalkulationsprogramm.controller;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.*;
import org.example.kalkulationsprogramm.dto.CreateReklamationRequest;
import org.example.kalkulationsprogramm.dto.LieferantReklamationDto;
import org.example.kalkulationsprogramm.repository.*;
import org.example.kalkulationsprogramm.service.AngemeldeterMitarbeiterService;
import org.example.kalkulationsprogramm.dto.Lieferant.LieferantBildDto;
import org.example.kalkulationsprogramm.mapper.LieferantBildMapper;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes;
import org.example.kalkulationsprogramm.service.reklamation.ReklamationErfassung;
import org.example.kalkulationsprogramm.service.wareneingang.ReklamationAenderung;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/reklamationen")
@RequiredArgsConstructor
public class LieferantReklamationController {

    private final LieferantReklamationRepository reklamationRepository;
    private final LieferantenRepository lieferantenRepository;
    private final LieferantDokumentRepository dokumentRepository;
    private final AnmeldeCodes anmeldeCodes;
    private final ReklamationErfassung erfassung;
    private final AngemeldeterMitarbeiterService angemeldeterMitarbeiter;
    private final ReklamationAenderung aenderung;

    @GetMapping("/lieferant/{lieferantId}")
    public ResponseEntity<List<LieferantReklamationDto>> getByLieferant(@PathVariable Long lieferantId) {
        if (!lieferantenRepository.existsById(lieferantId)) {
            return ResponseEntity.notFound().build();
        }
        var list = reklamationRepository.findByLieferantIdOrderByStatusAscErstelltAmDesc(lieferantId);
        return ResponseEntity.ok(list.stream().map(this::mapToDto).collect(Collectors.toList()));
    }

    /** Eine Reklamation mit Bildern – Detailseite der Handy-App (nach dem Anlegen und aus der Liste). */
    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    public ResponseEntity<LieferantReklamationDto> getById(@PathVariable Long id) {
        return reklamationRepository.findById(id)
                .map(reklamation -> ResponseEntity.ok(mapToDto(reklamation)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /** Hängt die Reklamation an einer Wareneingangskontrolle, steht die Änderung danach auch in deren Verlauf. */
    @PatchMapping("/{id}/status")
    public ResponseEntity<Void> updateStatus(@PathVariable Long id, @RequestParam ReklamationStatus status,
            Authentication authentication) {
        return aenderung.aendereStatus(id, status, authentication) ? ResponseEntity.ok().build()
                : ResponseEntity.notFound().build();
    }

    /** Nur von Hand angelegte; aus einer Wareneingangskontrolle: 409. */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        return aenderung.loesche(id) ? ResponseEntity.noContent().build()
                : ResponseEntity.notFound().build();
    }

    @PostMapping("/lieferant/{lieferantId}")
    @Transactional
    public ResponseEntity<LieferantReklamationDto> create(
            @PathVariable Long lieferantId,
            @RequestBody CreateReklamationRequest request,
            @RequestParam(required = false) String token,
            Authentication authentication) {

        var lieferant = lieferantenRepository.findById(lieferantId).orElse(null);
        if (lieferant == null) {
            return ResponseEntity.notFound().build();
        }

        // Handy-App: Token; PC: angemeldeter Benutzer (sonst bliebe "Erstellt von" leer).
        var mitarbeiter = StringUtils.hasText(token)
                ? mitarbeiterByToken(token)
                : angemeldeterMitarbeiter.handelnderMitarbeiter(authentication).orElse(null);

        LieferantDokument lieferschein = request.getLieferscheinId() == null ? null
                : dokumentRepository.findById(request.getLieferscheinId())
                        .filter(dokument -> dokument.getLieferant().getId().equals(lieferantId)).orElse(null);
        LieferantReklamation reklamation = erfassung.legeAn(lieferant, lieferschein, mitarbeiter,
                request.getBeschreibung(),
                request.getStatus() != null ? request.getStatus() : ReklamationStatus.OFFEN);
        return ResponseEntity.status(HttpStatus.CREATED).body(mapToDto(reklamation));
    }

    @PostMapping(value = "/{id}/bilder", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Transactional
    public ResponseEntity<LieferantBildDto> uploadBild(
            @PathVariable Long id,
            @RequestPart("datei") MultipartFile datei,
            @RequestParam(required = false) String token) {

        var reklamation = reklamationRepository.findById(id).orElse(null);
        if (reklamation == null) {
            return ResponseEntity.notFound().build();
        }

        // Nur Fotos: Eine SVG- oder HTML-Datei würde später im Browser des Büros ausgeführt.
        if (!org.example.kalkulationsprogramm.service.MobileObjectAccessService.istErlaubtesMobilBild(datei)) {
            return ResponseEntity.badRequest().build();
        }

        var mitarbeiter = mitarbeiterByToken(token);

        try {
            LieferantBild bild = erfassung.speichereFoto(reklamation.getLieferant(), reklamation, mitarbeiter, datei);
            return ResponseEntity.status(HttpStatus.CREATED).body(LieferantBildMapper.zuDto(bild));

        } catch (IOException e) {
            return ResponseEntity.internalServerError().build();
        }
    }

    @GetMapping("/lieferscheine/search")
    public ResponseEntity<List<LieferscheinSearchDto>> searchLieferscheine(
            @RequestParam Long lieferantId,
            @RequestParam String query) {

        var results = dokumentRepository.searchLieferscheine(lieferantId, query);
        var dtos = results.stream().map(doc -> {
            LieferscheinSearchDto dto = new LieferscheinSearchDto();
            dto.setId(doc.getId());
            dto.setOriginalDateiname(doc.getEffektiverDateiname());
            if (doc.getGeschaeftsdaten() != null) {
                dto.setDokumentNummer(doc.getGeschaeftsdaten().getDokumentNummer());
                dto.setDatum(doc.getGeschaeftsdaten().getDokumentDatum());
            } else {
                dto.setDatum(doc.getUploadDatum().toLocalDate());
            }
            return dto;
        }).collect(Collectors.toList());

        return ResponseEntity.ok(dtos);
    }

    private LieferantReklamationDto mapToDto(LieferantReklamation entity) {
        LieferantReklamationDto dto = new LieferantReklamationDto();
        dto.setId(entity.getId());
        dto.setLieferantId(entity.getLieferant().getId());
        dto.setLieferantName(entity.getLieferant().getLieferantenname());

        if (entity.getLieferschein() != null) {
            dto.setLieferscheinId(entity.getLieferschein().getId());
            dto.setLieferscheinDateiname(entity.getLieferschein().getEffektiverDateiname());
            if (entity.getLieferschein().getGeschaeftsdaten() != null) {
                dto.setLieferscheinNummer(entity.getLieferschein().getGeschaeftsdaten().getDokumentNummer());
            }
        }

        if (entity.getErstelltVon() != null) {
            dto.setErstellerName(entity.getErstelltVon().getVorname() + " " + entity.getErstelltVon().getNachname());
        }

        dto.setErstelltAm(entity.getErstelltAm());
        dto.setBeschreibung(entity.getBeschreibung());
        dto.setStatus(entity.getStatus());
        dto.setAusWareneingang(entity.stammtAusKontrolle());

        dto.setBilder(entity.getBilder().stream().map(LieferantBildMapper::zuDto).collect(Collectors.toList()));

        return dto;
    }

    private Mitarbeiter mitarbeiterByToken(String token) {
        if (!StringUtils.hasText(token)) {
            return null;
        }
        // Nur aktive Mitarbeiter: deaktivierte verlieren mit altem Token sofort den Zugriff
        // (wie BelegZugriff.mitarbeiterZumCode und die Zeiterfassung).
        return anmeldeCodes.findeAktiven(token).orElse(null);
    }

    @lombok.Data
    public static class LieferscheinSearchDto {
        private Long id;
        private String dokumentNummer;
        private String originalDateiname;
        private java.time.LocalDate datum;
    }
}
