package org.example.kalkulationsprogramm.controller;

import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.config.HandyAnmeldung;
import org.example.kalkulationsprogramm.dto.ScanDto;
import org.example.kalkulationsprogramm.service.scan.ScanAbfrage;
import org.example.kalkulationsprogramm.service.scan.ScanBearbeitung;
import org.example.kalkulationsprogramm.service.scan.ScanUpload;
import org.example.kalkulationsprogramm.service.scan.ScanVorschau;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * „Dokumente scannen“ in der Handy-App (docs/DOKUMENTE_SCANNEN.md). Der Mitarbeiter kommt aus der geprüften Anmeldung,
 * nie aus einem Parameter; eine Sitzung vom PC bekommt 403. Fehler: {@link ScanFehlerAntworten}.
 */
@RestController
@RequestMapping("/api/scans")
@RequiredArgsConstructor
public class ScanController {

    private final ScanAbfrage abfrage;
    private final ScanUpload upload;
    private final ScanBearbeitung bearbeitung;
    private final ScanVorschau vorschau;

    @GetMapping("/rechte")
    public ScanDto.Rechte rechte() {
        return abfrage.rechte(HandyAnmeldung.mitarbeiterId());
    }

    /** Kommt sofort zurück; die KI liest danach. Dieselbe Datei noch einmal liefert den vorhandenen Scan. */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ScanDto.Scan hochladen(@RequestParam(required = false) MultipartFile datei,
            @RequestParam(required = false) Long lieferantId, @RequestParam(required = false) String art)
            throws IOException {
        return upload.hochladen(HandyAnmeldung.mitarbeiterId(), datei, lieferantId, art);
    }

    @GetMapping
    public ScanDto.Liste liste(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "25") int size) {
        return abfrage.liste(HandyAnmeldung.mitarbeiterId(), page, size);
    }

    @GetMapping("/{id}")
    public ScanDto.Scan scan(@PathVariable Long id) {
        return abfrage.scan(HandyAnmeldung.mitarbeiterId(), id);
    }

    /** Das Handy darf das Bild behalten, fragt aber jedes Mal nach: So greift ein entzogenes Recht sofort. */
    @GetMapping("/{id}/vorschau")
    public ResponseEntity<byte[]> vorschau(@PathVariable Long id,
            @RequestHeader(name = HttpHeaders.IF_NONE_MATCH, required = false) String wennNichtGleich) {
        ScanVorschau.Bild bild = vorschau.vorschau(HandyAnmeldung.mitarbeiterId(), id, wennNichtGleich);
        ResponseEntity.BodyBuilder antwort = ResponseEntity
                .status(bild.jpeg() == null ? HttpStatus.NOT_MODIFIED : HttpStatus.OK)
                .eTag(bild.etag())
                .cacheControl(CacheControl.noCache().cachePrivate())
                .header("X-Content-Type-Options", "nosniff");
        return bild.jpeg() == null ? antwort.build() : antwort.contentType(MediaType.IMAGE_JPEG).body(bild.jpeg());
    }

    @PutMapping("/{id}")
    public ScanDto.Scan aendern(@PathVariable Long id, @RequestBody ScanDto.Aendern eingabe) {
        return bearbeitung.aendern(HandyAnmeldung.mitarbeiterId(), id, eingabe);
    }

    /** „Verstanden“ bei einem nicht angenommenen Scan. */
    @PostMapping("/{id}/gesehen")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void gesehen(@PathVariable Long id) {
        bearbeitung.gesehen(HandyAnmeldung.mitarbeiterId(), id);
    }
}
