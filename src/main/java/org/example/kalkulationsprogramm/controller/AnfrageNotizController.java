package org.example.kalkulationsprogramm.controller;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.config.MobilePrincipal;
import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.AnfrageNotiz;
import org.example.kalkulationsprogramm.domain.AnfrageNotizBild;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageNotizBildDto;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageNotizDto;
import org.example.kalkulationsprogramm.repository.AnfrageNotizBildRepository;
import org.example.kalkulationsprogramm.repository.AnfrageNotizRepository;
import org.example.kalkulationsprogramm.service.AnfrageService;
import org.example.kalkulationsprogramm.service.AngemeldeterMitarbeiterService;
import org.example.kalkulationsprogramm.service.DateiSpeicherService;
import org.example.kalkulationsprogramm.service.MobileObjectAccessService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/** Tagebuch einer Anfrage: Notizen und ihre Bilder unter {@code /api/anfragen/{anfrageId}/notizen}. */
@RestController
@RequestMapping("/api/anfragen")
@RequiredArgsConstructor
public class AnfrageNotizController {
    private final AnfrageService anfrageService;
    private final AnfrageNotizRepository anfrageNotizRepository;
    private final AnfrageNotizBildRepository anfrageNotizBildRepository;
    private final DateiSpeicherService dateiSpeicherService;
    private final AngemeldeterMitarbeiterService angemeldeterMitarbeiter;

    /** Wer gerade handelt (PC: zugeordneter Mitarbeiter, Handy: Token) – nie ein Request-Wert. */
    private Mitarbeiter handelnderMitarbeiter(Authentication authentication) {
        return angemeldeterMitarbeiter.handelnderMitarbeiter(authentication).orElse(null);
    }

    /**
     * Verfasser für Notiz-Aktionen. Ohne zugeordneten Mitarbeiter 403 mit Hinweis – bewusst
     * nicht 401, das würde im PC-Frontend als abgelaufene Sitzung gelten und abmelden.
     */
    private Mitarbeiter verfasserOderAblehnen(Authentication authentication) {
        Mitarbeiter mitarbeiter = handelnderMitarbeiter(authentication);
        if (mitarbeiter == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, AngemeldeterMitarbeiterService.KEIN_MITARBEITER);
        }
        return mitarbeiter;
    }

    /**
     * Wer eine Notiz (samt Bildern) bearbeiten oder löschen darf: in der Handy-App nur
     * der Verfasser, am PC jeder – außer bei privaten Notizen („Nur für mich sichtbar“),
     * die bleiben auch am PC allein beim Verfasser.
     */
    private boolean hasEditPermission(AnfrageNotiz notiz, Mitarbeiter requester, boolean isMobile) {
        var mobile = MobilePrincipal.current();
        if (mobile != null && !MobileObjectAccessService.canReadAnfrageNotiz(notiz, mobile.mitarbeiterId())) return false;
        if (requester == null)
            return false;
        boolean eigene = notiz.getMitarbeiter() != null && notiz.getMitarbeiter().getId().equals(requester.getId());
        if (isMobile || notiz.isNurFuerErsteller())
            return eigene;
        return true;
    }

    private AnfrageNotizDto mapNotizToDto(AnfrageNotiz notiz, Mitarbeiter currentMitarbeiter, boolean isMobile) {
        AnfrageNotizDto dto = new AnfrageNotizDto();
        dto.setId(notiz.getId());
        dto.setNotiz(notiz.getNotiz());
        dto.setErstelltAm(
                notiz.getErstelltAm().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        dto.setMitarbeiterId(notiz.getMitarbeiter().getId());
        dto.setMitarbeiterVorname(notiz.getMitarbeiter().getVorname());
        dto.setMitarbeiterNachname(notiz.getMitarbeiter().getNachname());
        dto.setMobileSichtbar(notiz.isMobileSichtbar());
        dto.setNurFuerErsteller(notiz.isNurFuerErsteller());

        dto.setCanEdit(hasEditPermission(notiz, currentMitarbeiter, isMobile));

        if (notiz.getBilder() != null) {
            dto.setBilder(notiz.getBilder().stream().map(this::mapBildToDto).collect(Collectors.toList()));
        } else {
            dto.setBilder(Collections.emptyList());
        }

        return dto;
    }

    private AnfrageNotizBildDto mapBildToDto(AnfrageNotizBild bild) {
        AnfrageNotizBildDto dto = new AnfrageNotizBildDto();
        dto.setId(bild.getId());
        dto.setOriginalDateiname(bild.getOriginalDateiname());
        dto.setErstelltAm(
                bild.getErstelltAm().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        dto.setUrl("/api/images/" + bild.getGespeicherterDateiname()); // Korrekte URL für DateiController
        // Der Thumbnail-Endpoint hängt unter /api/dokumente und fällt intern auf den
        // Bilder-Speicher zurück, deckt also auch Notiz-Bilder aus /api/images ab.
        dto.setThumbnailUrl("/api/dokumente/" + bild.getGespeicherterDateiname() + "/thumbnail");
        return dto;
    }

    @GetMapping("/{anfrageId}/notizen")
    public ResponseEntity<List<AnfrageNotizDto>> getNotizen(@PathVariable Long anfrageId,
            Authentication authentication) {

        List<AnfrageNotiz> notizen = anfrageNotizRepository.findByAnfrageIdOrderByErstelltAmDesc(anfrageId);

        // Darf null sein: ohne zugeordneten Mitarbeiter keine privaten Notizen und kein Bearbeiten
        final Mitarbeiter finalUser = handelnderMitarbeiter(authentication);
        boolean isMobile = MobilePrincipal.current() != null;

        List<AnfrageNotizDto> dtos = notizen.stream()
                .filter(n -> {
                    if (MobilePrincipal.current() != null && !MobileObjectAccessService.canReadAnfrageNotiz(n, MobilePrincipal.current().mitarbeiterId())) return false;
                    // Privacy Check (nurFuerErsteller)
                    if (n.isNurFuerErsteller()) {
                        if (finalUser == null)
                            return false;
                        return n.getMitarbeiter() != null && n.getMitarbeiter().getId().equals(finalUser.getId());
                    }
                    return true;
                })
                .map(n -> mapNotizToDto(n, finalUser, isMobile))
                .collect(Collectors.toList());
        return ResponseEntity.ok(dtos);
    }

    @PostMapping("/{anfrageId}/notizen")
    public ResponseEntity<AnfrageNotizDto> addNotiz(@PathVariable Long anfrageId, @RequestBody AnfrageNotizDto dto,
            Authentication authentication) {

        Anfrage anfrage = anfrageService.finde(anfrageId);
        if (anfrage == null)
            return ResponseEntity.notFound().build();

        Mitarbeiter mitarbeiter = verfasserOderAblehnen(authentication);

        AnfrageNotiz notiz = new AnfrageNotiz();
        notiz.setAnfrage(anfrage);
        notiz.setMitarbeiter(mitarbeiter);
        notiz.setNotiz(dto.getNotiz());
        notiz.setMobileSichtbar(dto.isMobileSichtbar());
        notiz.setNurFuerErsteller(dto.isNurFuerErsteller());
        AnfrageNotiz saved = anfrageNotizRepository.save(notiz);

        boolean isMobile = MobilePrincipal.current() != null;
        return ResponseEntity.ok(mapNotizToDto(saved, mitarbeiter, isMobile));
    }

    @PatchMapping("/{anfrageId}/notizen/{notizId}")
    public ResponseEntity<AnfrageNotizDto> updateNotiz(@PathVariable Long anfrageId, @PathVariable Long notizId,
            @RequestBody AnfrageNotizDto dto,
            Authentication authentication) {

        AnfrageNotiz notiz = anfrageNotizRepository.findById(notizId)
                .orElseThrow(() -> new RuntimeException("Notiz nicht gefunden"));
        if (notiz.getAnfrage() == null || !Objects.equals(notiz.getAnfrage().getId(), anfrageId)) {
            return ResponseEntity.notFound().build();
        }

        Mitarbeiter mitarbeiter = verfasserOderAblehnen(authentication);
        boolean isMobile = MobilePrincipal.current() != null;

        if (!hasEditPermission(notiz, mitarbeiter, isMobile)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        if (dto.getNotiz() != null)
            notiz.setNotiz(dto.getNotiz());
        notiz.setMobileSichtbar(dto.isMobileSichtbar());
        notiz.setNurFuerErsteller(dto.isNurFuerErsteller());
        AnfrageNotiz saved = anfrageNotizRepository.save(notiz);
        return ResponseEntity.ok(mapNotizToDto(saved, mitarbeiter, isMobile));
    }

    @DeleteMapping("/{anfrageId}/notizen/{notizId}")
    public ResponseEntity<Void> deleteNotiz(@PathVariable Long anfrageId, @PathVariable Long notizId,
            Authentication authentication) {

        AnfrageNotiz notiz = anfrageNotizRepository.findById(notizId)
                .orElseThrow(() -> new RuntimeException("Notiz nicht gefunden"));
        if (notiz.getAnfrage() == null || !Objects.equals(notiz.getAnfrage().getId(), anfrageId)) {
            return ResponseEntity.notFound().build();
        }

        Mitarbeiter mitarbeiter = verfasserOderAblehnen(authentication);
        boolean isMobile = MobilePrincipal.current() != null;

        if (!hasEditPermission(notiz, mitarbeiter, isMobile)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        for (AnfrageNotizBild b : notiz.getBilder()) {
            try {
                // Lösche physische Datei über Service
                dateiSpeicherService.loescheBild("/api/images/" + b.getGespeicherterDateiname());
            } catch (Exception ignored) {
            }
        }

        anfrageNotizRepository.delete(notiz);
        return ResponseEntity.ok().build();
    }

    @PostMapping(value = "/{anfrageId}/notizen/{notizId}/bilder", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<AnfrageNotizBildDto> uploadNotizBild(@PathVariable Long anfrageId, @PathVariable Long notizId,
            @RequestParam("datei") MultipartFile file,
            Authentication authentication) {

        AnfrageNotiz notiz = anfrageNotizRepository.findById(notizId)
                .orElseThrow(() -> new RuntimeException("Notiz nicht gefunden"));
        if (notiz.getAnfrage() == null || !Objects.equals(notiz.getAnfrage().getId(), anfrageId)) {
            return ResponseEntity.notFound().build();
        }

        Mitarbeiter mitarbeiter = verfasserOderAblehnen(authentication);
        boolean isMobile = MobilePrincipal.current() != null;

        if (!hasEditPermission(notiz, mitarbeiter, isMobile)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        try {
            // Nutze DateiSpeicherService für Konsistenz mit DateiController
            String url = dateiSpeicherService.speichereBild(file);
            // URL ist z.B. "/api/images/uuid.jpg" -> Dateiname extrahieren
            String gespeicherterName = url.substring(url.lastIndexOf("/") + 1);

            AnfrageNotizBild bild = new AnfrageNotizBild();
            bild.setNotiz(notiz);
            bild.setGespeicherterDateiname(gespeicherterName);
            bild.setOriginalDateiname(file.getOriginalFilename());
            bild.setDateityp(file.getContentType());
            AnfrageNotizBild saved = anfrageNotizBildRepository.save(bild);

            return ResponseEntity.ok(mapBildToDto(saved));
        } catch (Exception e) {
            throw new RuntimeException("Fehler beim Hochladen des Bildes", e);
        }
    }

    @DeleteMapping("/{anfrageId}/notizen/{notizId}/bilder/{bildId}")
    public ResponseEntity<Void> deleteNotizBild(@PathVariable Long anfrageId, @PathVariable Long notizId,
            @PathVariable Long bildId,
            Authentication authentication) {

        AnfrageNotizBild bild = anfrageNotizBildRepository.findById(bildId)
                .orElseThrow(() -> new RuntimeException("Bild nicht gefunden"));

        if (!bild.getNotiz().getId().equals(notizId)) {
            return ResponseEntity.badRequest().build();
        }

        AnfrageNotiz notiz = bild.getNotiz();
        if (notiz.getAnfrage() == null || !Objects.equals(notiz.getAnfrage().getId(), anfrageId)) return ResponseEntity.notFound().build();
        Mitarbeiter mitarbeiter = verfasserOderAblehnen(authentication);
        boolean isMobile = MobilePrincipal.current() != null;

        if (!hasEditPermission(notiz, mitarbeiter, isMobile)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        try {
            dateiSpeicherService.loescheBild("/api/images/" + bild.getGespeicherterDateiname());
        } catch (Exception e) {
            e.printStackTrace();
        }

        anfrageNotizBildRepository.delete(bild);
        return ResponseEntity.ok().build();
    }
}
