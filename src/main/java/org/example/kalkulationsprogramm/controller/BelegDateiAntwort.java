package org.example.kalkulationsprogramm.controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;

/**
 * Liefert eine Belegdatei oder einen Anhang aus: Bilder und PDF inline, alles andere als Download mit {@code nosniff};
 * der Dateiname wird nach RFC 5987 kodiert (kein CR/LF-Einschleusen).
 */
@Slf4j
final class BelegDateiAntwort {

    /** Inline nur für sichere Formate; SVG fehlt bewusst (kann Skripte enthalten → Stored XSS). */
    private static final Set<String> INLINE_SICHER = Set.of(
            "image/jpeg", "image/jpg", "image/png", "image/webp", "image/heic", "image/heif", "application/pdf");

    private BelegDateiAntwort() {
    }

    /** 404, wenn die Datei fehlt. */
    static ResponseEntity<Resource> von(Path datei, String mimeType, String name) {
        try {
            if (!Files.exists(datei)) {
                return ResponseEntity.notFound().build();
            }
            String mime = mimeType != null ? mimeType.toLowerCase(Locale.ROOT) : null;
            boolean inline = mime != null && INLINE_SICHER.contains(mime);
            ContentDisposition cd = (inline ? ContentDisposition.inline() : ContentDisposition.attachment())
                    .filename(name, StandardCharsets.UTF_8)
                    .build();
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_TYPE, inline ? mime : "application/octet-stream")
                    .header(HttpHeaders.CONTENT_DISPOSITION, cd.toString())
                    .header("X-Content-Type-Options", "nosniff")
                    .body(new UrlResource(datei.toUri()));
        } catch (IOException | RuntimeException e) {
            log.error("Beleg-Download fehlgeschlagen", e);
            return ResponseEntity.internalServerError().build();
        }
    }
}
