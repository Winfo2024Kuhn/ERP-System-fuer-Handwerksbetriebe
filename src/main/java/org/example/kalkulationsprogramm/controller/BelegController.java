package org.example.kalkulationsprogramm.controller;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegAufteilungsModus;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.mapper.BelegMapper;
import org.example.kalkulationsprogramm.service.beleg.BelegAbfrage;
import org.example.kalkulationsprogramm.service.beleg.BelegBearbeitung;
import org.example.kalkulationsprogramm.service.beleg.BelegUpload;
import org.example.kalkulationsprogramm.service.beleg.BelegZugriff;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Einzelne Belege: hochladen (Handy und PC), ansehen, Datei laden, prüfen/ändern, Positionsauswahl Firma/Privat und
 * verwerfen. Kassenbuch, Steuerberater-Export, MwSt-Rechner und Umbuchung liegen in
 * {@link BelegBuchhaltungController}, die Seitenliste in {@link BelegListeController}.
 *
 * <p>Anmeldung: Handy über den Anmelde-Code (Pfade unter {@code /mobile/}, die mobile Filterkette prüft ihn), PC über
 * die Sitzung. Rechte prüft {@link BelegZugriff}: fehlt eins, kommt 403 mit Meldung. Fehlerbodys:
 * {@link BelegFehlerAntworten}.</p>
 */
@Slf4j
@RestController
@RequestMapping("/api/buchhaltung")
@RequiredArgsConstructor
public class BelegController {

    /** Meldung, wenn das Hochladen unerwartet scheitert (am PC und am Handy). */
    static final String UPLOAD_FEHLER = "Der Beleg konnte nicht hochgeladen werden. Bitte noch einmal versuchen.";
    /** Meldung, wenn beim Hochladen niemand angemeldet ist (401). */
    static final String NICHT_ANGEMELDET = "Nicht angemeldet";
    /** Meldung, wenn das Scan-Recht fürs Hochladen fehlt (403). */
    static final String KEIN_SCANRECHT = "Keine Berechtigung zum Scannen von Belegen";

    /** Inline nur für sichere Formate; SVG fehlt bewusst (kann Skripte enthalten → Stored XSS). */
    private static final Set<String> INLINE_SICHER = Set.of(
            "image/jpeg", "image/jpg", "image/png", "image/webp", "image/heic", "image/heif", "application/pdf");

    private final BelegZugriff zugriff;
    private final BelegUpload upload;
    private final BelegAbfrage abfrage;
    private final BelegBearbeitung bearbeitung;
    private final BelegMapper mapper;

    // ===================== Rechte =====================

    @GetMapping("/me/permissions")
    public ResponseEntity<BelegDto.PermissionResponse> myPermissions(
            @RequestParam(value = "token", required = false) String token,
            Authentication auth) {
        Mitarbeiter m = zugriff.aufrufer(token, auth);
        return ResponseEntity.ok(zugriff.rechte(m));
    }

    // Handy-Spiegel unter /mobile/: Die mobile Filterkette prüft den Anmelde-Code (MobileApiPolicy), /api/buchhaltung/**
    // braucht eine Sitzung, die die Handy-App nicht hat.

    @GetMapping("/mobile/me/permissions")
    public ResponseEntity<BelegDto.PermissionResponse> myPermissionsMobile(
            @RequestParam(value = "token", required = false) String token) {
        return myPermissions(token, null);
    }

    // ===================== Hochladen (Handy + PC) =====================

    @PostMapping(value = "/mobile/belege", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<BelegDto.Response> uploadBelegMobile(
            @RequestPart("datei") MultipartFile datei,
            @RequestParam(value = "lieferantId", required = false) Long lieferantId,
            @RequestParam(value = "aufteilungsModus", required = false) String aufteilungsModus,
            @RequestParam(value = "token", required = false) String token) {
        return uploadBeleg(datei, lieferantId, aufteilungsModus, token, null);
    }

    /**
     * Speichert die Datei, legt den Beleg im Status NEU an und startet die KI-Auswertung nach dem Speichern.
     * 401 ohne Anmeldung, 403 ohne Scan-Recht, 400 bei ungültiger Datei, 500 bei unerwartetem Fehler.
     */
    @PostMapping(value = "/belege", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<BelegDto.Response> uploadBeleg(
            @RequestPart("datei") MultipartFile datei,
            @RequestParam(value = "lieferantId", required = false) Long lieferantId,
            @RequestParam(value = "aufteilungsModus", required = false) String aufteilungsModus,
            @RequestParam(value = "token", required = false) String token,
            Authentication auth) {
        Mitarbeiter caller = zugriff.aufrufer(token, auth);
        if (caller == null) {
            throw new BelegFehlerAntworten.Fehler(HttpStatus.UNAUTHORIZED, NICHT_ANGEMELDET);
        }
        if (!zugriff.darfScannen(caller)) {
            throw new BelegFehlerAntworten.Fehler(HttpStatus.FORBIDDEN, KEIN_SCANRECHT);
        }
        BelegAufteilungsModus modus = aufteilungsModus(aufteilungsModus);
        try {
            Beleg b = upload.hochladen(datei, lieferantId, modus, caller);
            return ResponseEntity.ok(mapper.toDto(b));
        } catch (IllegalArgumentException e) {
            throw BelegFehlerAntworten.ungueltig(e.getMessage()); // 400 mit der Meldung zur Datei
        } catch (IOException | RuntimeException e) {
            log.error("Beleg-Upload fehlgeschlagen", e);
            throw new BelegFehlerAntworten.Fehler(HttpStatus.INTERNAL_SERVER_ERROR, UPLOAD_FEHLER);
        }
    }

    // ===================== Positionsauswahl Firma/Privat =====================

    /**
     * Speichert die Auswahl vom Handy. Die Liste ist die vollständige Ist-Auswahl: Was fehlt, zählt als privat; die
     * Firmen-Summen werden neu gerechnet.
     */
    @PutMapping("/belege/{id}/positionen")
    public ResponseEntity<BelegDto.Response> setzePositionsAuswahl(
            @PathVariable Long id,
            @RequestBody BelegDto.PositionAuswahlRequest req,
            @RequestParam(value = "token", required = false) String token,
            Authentication auth) {
        zugriff.mitSchreibrecht(token, auth);
        return ResponseEntity.ok(BelegFehlerAntworten.alsEingabefehler(
                () -> bearbeitung.setzePositionsAuswahl(id, req.getFirmaPositionIds())));
    }

    @PutMapping("/mobile/belege/{id}/positionen")
    public ResponseEntity<BelegDto.Response> setzePositionsAuswahlMobile(
            @PathVariable Long id,
            @RequestBody BelegDto.PositionAuswahlRequest req,
            @RequestParam(value = "token", required = false) String token) {
        return setzePositionsAuswahl(id, req, token, null);
    }

    // ===================== Liste (Handy) / Detail =====================

    /** Detail am Handy, z. B. beim Warten auf die KI-Auswertung; nur eigene Belege. */
    @GetMapping("/mobile/belege/{id}")
    public ResponseEntity<BelegDto.Response> getBelegMobile(
            @PathVariable Long id,
            @RequestParam(value = "token", required = false) String token) {
        return getBeleg(id, token, null);
    }

    /**
     * Die letzten eigenen Uploads am Handy („ist mein Scan angekommen?“). Bewusst nur eigene – die Firmen-Liste gibt
     * es nur am PC über {@link BelegListeController#belege}.
     */
    @GetMapping("/mobile/belege")
    public ResponseEntity<List<BelegDto.Response>> listBelegeMobile(
            @RequestParam(value = "token", required = false) String token) {
        Mitarbeiter caller = zugriff.mitLeserecht(token, null);
        return ResponseEntity.ok(abfrage.letzteEigeneUploads(caller));
    }

    @GetMapping("/belege/{id}")
    public ResponseEntity<BelegDto.Response> getBeleg(
            @PathVariable Long id,
            @RequestParam(value = "token", required = false) String token,
            Authentication auth) {
        zugriff.mitLeserecht(token, auth);
        BelegDto.Response r = abfrage.beleg(id);
        return r == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(r);
    }

    /**
     * Die Originaldatei. Bilder und PDF inline, alles andere als Download mit {@code nosniff}; der Dateiname wird
     * nach RFC 5987 kodiert (kein CR/LF-Einschleusen).
     */
    @GetMapping("/belege/{id}/datei")
    public ResponseEntity<Resource> downloadDatei(
            @PathVariable Long id,
            @RequestParam(value = "token", required = false) String token,
            Authentication auth) {
        zugriff.mitLeserecht(token, auth);
        Beleg beleg = abfrage.sichtbarerBeleg(id);
        if (beleg == null) return ResponseEntity.notFound().build();
        try {
            Path p = upload.dateiPfad(beleg);
            if (!Files.exists(p)) return ResponseEntity.notFound().build();
            UrlResource res = new UrlResource(p.toUri());

            String storedMime = beleg.getMimeType() != null ? beleg.getMimeType().toLowerCase(Locale.ROOT) : null;
            boolean inlineSicher = storedMime != null && INLINE_SICHER.contains(storedMime);
            String contentType = inlineSicher ? storedMime : "application/octet-stream";
            String filename = beleg.getOriginalDateiname() != null ? beleg.getOriginalDateiname() : ("beleg-" + id);
            ContentDisposition cd = (inlineSicher ? ContentDisposition.inline() : ContentDisposition.attachment())
                    .filename(filename, StandardCharsets.UTF_8)
                    .build();

            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_TYPE, contentType)
                    .header(HttpHeaders.CONTENT_DISPOSITION, cd.toString())
                    .header("X-Content-Type-Options", "nosniff")
                    .body(res);
        } catch (Exception e) {
            log.error("Beleg-Download fehlgeschlagen", e);
            return ResponseEntity.internalServerError().build();
        }
    }

    // ===================== Prüfen / Verwerfen =====================

    /**
     * Prüfen und Ändern am PC. Prüfen setzt „geprüft von“ – eine GoBD-relevante Änderung, deshalb wie Verwerfen nur
     * mit Scan-Recht (Lese-Konten wie der Steuerberater bleiben draußen). 409 bei festgeschriebenem Beleg,
     * abgeschlossenem Monat oder Kasse unter Mindestbestand.
     */
    @PutMapping("/belege/{id}")
    public ResponseEntity<BelegDto.Response> updateBeleg(
            @PathVariable Long id,
            @RequestBody BelegDto.UpdateRequest req,
            @RequestParam(value = "token", required = false) String token,
            Authentication auth) {
        Mitarbeiter caller = zugriff.mitSchreibrecht(token, auth);
        BelegDto.Response r = BelegFehlerAntworten.alsEingabefehler(() -> bearbeitung.aendern(id, req, caller));
        return r == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(r);
    }

    /**
     * Verwirft einen Beleg, solange er nicht festgeschrieben ist (sonst 409: stornieren über
     * {@code POST /kassenbuch/belege/{id}/storno}). Der Grund kommt als Parameter, weil manche Proxys Bodys bei
     * DELETE verwerfen.
     */
    @DeleteMapping("/belege/{id}")
    public ResponseEntity<Void> deleteBeleg(
            @PathVariable Long id,
            @RequestParam(value = "grund", required = false) String grund,
            @RequestParam(value = "token", required = false) String token,
            Authentication auth) {
        Mitarbeiter caller = zugriff.mitSchreibrecht(token, auth);
        return BelegFehlerAntworten.alsEingabefehler(() -> bearbeitung.verwerfen(id, grund, caller))
                ? ResponseEntity.noContent().build()
                : ResponseEntity.notFound().build();
    }

    /** Unbekannte oder fehlende Aufteilung = vollständig für die Firma. */
    private static BelegAufteilungsModus aufteilungsModus(String value) {
        if (value == null || value.isBlank()) return BelegAufteilungsModus.VOLLSTAENDIG;
        try {
            return BelegAufteilungsModus.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return BelegAufteilungsModus.VOLLSTAENDIG;
        }
    }
}
