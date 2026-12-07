package org.example.kalkulationsprogramm.controller;

import java.net.MalformedURLException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/**
 * Antwort für eine rechtegeschützte PDF: {@code inline} mit Dateinamen (RFC 6266, auch mit Umlauten) und
 * {@code Cache-Control: no-cache, private}, damit entzogene Rechte sofort greifen.
 */
final class PdfInlineAntwort {

    private PdfInlineAntwort() {
    }

    static ResponseEntity<Resource> aus(Path pfad, String anzeigeName) {
        try {
            Resource resource = new UrlResource(pfad.toUri());
            ContentDisposition inline = ContentDisposition.inline()
                    .filename(anzeigeName, StandardCharsets.UTF_8)
                    .build();
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_PDF)
                    .cacheControl(CacheControl.noCache().cachePrivate())
                    .header(HttpHeaders.CONTENT_DISPOSITION, inline.toString())
                    .body(resource);
        } catch (MalformedURLException e) {
            return ResponseEntity.internalServerError().build();
        }
    }
}
