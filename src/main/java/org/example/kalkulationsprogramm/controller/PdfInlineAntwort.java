package org.example.kalkulationsprogramm.controller;

import java.net.MalformedURLException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import org.springframework.core.io.ByteArrayResource;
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
            return aus(new UrlResource(pfad.toUri()), anzeigeName);
        } catch (MalformedURLException e) {
            return ResponseEntity.internalServerError().build();
        }
    }

    /** Für eine gerade erzeugte PDF, die nirgends abgelegt ist. */
    static ResponseEntity<Resource> aus(byte[] pdf, String anzeigeName) {
        return aus(new ByteArrayResource(pdf), anzeigeName);
    }

    private static ResponseEntity<Resource> aus(Resource resource, String anzeigeName) {
        ContentDisposition inline = ContentDisposition.inline()
                .filename(anzeigeName, StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .cacheControl(CacheControl.noCache().cachePrivate())
                .header(HttpHeaders.CONTENT_DISPOSITION, inline.toString())
                .body(resource);
    }
}
