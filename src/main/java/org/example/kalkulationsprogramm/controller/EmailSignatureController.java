package org.example.kalkulationsprogramm.controller;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.EmailSignature;
import org.example.kalkulationsprogramm.domain.EmailSignatureImage;
import org.example.kalkulationsprogramm.dto.Email.EmailSignaturDto;
import org.example.kalkulationsprogramm.service.EmailSignatureService;
import org.example.kalkulationsprogramm.service.EmailSignaturVerwaltungService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.file.Files;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Gespeicherte E-Mail-Signaturen lesen: Vorbelegung beim Schreiben und Bilder alter Signaturen. Benutzer sehen
 * nur ihre eigenen, Admins alle (siehe {@link EmailSignaturVerwaltungService}); fremde beantwortet jeder Endpoint mit 404.
 * Anlegen und Ändern: {@link SignaturVerwaltungController} (Admin) und {@link MeineSignaturController} (jeder für sich).
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/email/signatures")
public class EmailSignatureController {

    /** Bildtypen, die als Bild ausgeliefert werden (kein SVG – das kann Skripte enthalten). */
    private static final Set<String> ERLAUBTE_BILDTYPEN = Set.of("image/png", "image/jpeg", "image/gif", "image/webp");

    private final EmailSignatureService service;
    private final EmailSignaturVerwaltungService verwaltung;

    /**
     * Standard-Signatur zum Vorbelegen beim Schreiben einer Mail. Benutzer bekommen immer ihre
     * eigene; nur Admins dürfen per Parameter nach der eines anderen Benutzers fragen.
     */
    @GetMapping("/default")
    public ResponseEntity<EmailSignaturDto> getDefault(@RequestParam(name = "frontendUserId", required = false) Long frontendUserId,
                                                       @RequestParam(name = "frontendUserName", required = false) String frontendUserName,
                                                       Authentication authentication) {
        return verwaltung.standardSignatur(verwaltung.benutzer(authentication), frontendUserId, frontendUserName)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.noContent().build());
    }

    /**
     * Bild einer alten Signatur (Datei-Upload aus der Zeit vor den Formular-Signaturen). Nur echte
     * Bildtypen werden als Bild ausgeliefert, alles andere als Download – und nie als Seite, die
     * im ERP Skripte ausführen könnte.
     */
    @GetMapping("/{id}/images/{imageId}")
    public ResponseEntity<byte[]> image(@PathVariable Long id, @PathVariable Long imageId, Authentication authentication) {
        Optional<EmailSignature> sig = verwaltung.sichtbare(id, verwaltung.benutzer(authentication));
        if (sig.isEmpty()) return ResponseEntity.notFound().build();
        Optional<EmailSignatureImage> img = service.findImage(id, imageId);
        if (img.isEmpty()) return ResponseEntity.notFound().build();
        var pathOpt = service.resolveImagePath(img.get());
        if (pathOpt.isEmpty()) return ResponseEntity.notFound().build();
        try {
            byte[] bytes = Files.readAllBytes(pathOpt.get());
            String typ = Optional.ofNullable(img.get().getContentType()).orElse("").trim().toLowerCase(Locale.ROOT);
            boolean bild = ERLAUBTE_BILDTYPEN.contains(typ);
            ResponseEntity.BodyBuilder antwort = ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_TYPE, bild ? typ : MediaType.APPLICATION_OCTET_STREAM_VALUE)
                    .header("X-Content-Type-Options", "nosniff")
                    .header("Content-Security-Policy", "sandbox; default-src 'none'");
            if (!bild) {
                antwort.header(HttpHeaders.CONTENT_DISPOSITION, "attachment");
            }
            return antwort.body(bytes);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }
}
