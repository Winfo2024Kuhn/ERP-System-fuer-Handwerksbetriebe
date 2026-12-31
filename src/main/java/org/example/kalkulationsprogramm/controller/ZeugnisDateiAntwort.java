package org.example.kalkulationsprogramm.controller;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisPdf;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;

/** Liefert ein Zeugnis zur Anzeige im Browser aus. Eine nur dafür geschnittene Datei ist danach gelöscht. */
final class ZeugnisDateiAntwort {

    private ZeugnisDateiAntwort() {
    }

    static ResponseEntity<Resource> aus(ZeugnisPdf.Datei datei) {
        Path pfad = datei.pfad();
        String inlineTyp = LieferantDateiAntwort.sichererInlineTyp(pfad);
        try {
            long laenge = Files.size(pfad);
            Resource inhalt = datei.temporaer()
                    ? new InputStreamResource(Files.newInputStream(pfad, StandardOpenOption.DELETE_ON_CLOSE))
                    : new FileSystemResource(pfad);
            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType(LieferantDateiAntwort.inhaltsTyp(inlineTyp)))
                    .contentLength(laenge)
                    .cacheControl(CacheControl.noCache().cachePrivate())
                    .header("X-Content-Type-Options", "nosniff")
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            LieferantDateiAntwort.disposition(inlineTyp, datei.name()))
                    .body(inhalt);
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "Die Datei zu diesem Zeugnis wurde nicht gefunden.");
        }
    }
}
