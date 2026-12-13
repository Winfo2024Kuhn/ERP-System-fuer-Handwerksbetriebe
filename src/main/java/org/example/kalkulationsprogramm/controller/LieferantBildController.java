package org.example.kalkulationsprogramm.controller;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.example.kalkulationsprogramm.config.MobilePrincipal;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Lieferant.LieferantBildDto;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.service.BildVorschauService;
import org.example.kalkulationsprogramm.service.LieferantBildService;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import lombok.RequiredArgsConstructor;

/**
 * Bilder eines Lieferanten (Reklamationsfotos): Liste, Datei, verkleinerte Vorschau,
 * Hochladen und Löschen. Fachlogik in {@link LieferantBildService}.
 */
@RestController
@RequestMapping("/api/lieferanten")
@RequiredArgsConstructor
public class LieferantBildController {

    private final LieferantenRepository lieferantenRepository;
    private final LieferantBildService bildService;
    private final BildVorschauService bildVorschauService;
    private final AnmeldeCodes anmeldeCodes;

    @GetMapping("/{id}/bilder")
    public ResponseEntity<List<LieferantBildDto>> listBilder(@PathVariable Long id) {
        if (!lieferantenRepository.existsById(id)) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(bildService.liste(id));
    }

    @GetMapping("/bilder/file/{dateiname:.+}")
    public ResponseEntity<Resource> getBildDatei(@PathVariable String dateiname) {
        var bild = bildService.sichtbaresBild(dateiname).orElse(null);
        if (bild == null) {
            return ResponseEntity.notFound().build();
        }
        try {
            Path path = bildService.datei(bild).orElse(null);
            if (path == null) {
                return ResponseEntity.notFound().build();
            }
            String inlineTyp = LieferantDateiAntwort.sichererInlineTyp(path);
            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType(LieferantDateiAntwort.inhaltsTyp(inlineTyp)))
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            LieferantDateiAntwort.disposition(inlineTyp, path.getFileName().toString()))
                    .header("X-Content-Type-Options", "nosniff")
                    .body(new UrlResource(path.toUri()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * Liefert eine verkleinerte Vorschau (max. 300 px) eines Lieferantenbildes.
     *
     * <p>Reklamationsfotos kommen direkt vom Handy und sind gern mehrere Megabyte groß.
     * In der Galerie werden sie aber nur briefmarkengroß angezeigt — dort das Original
     * zu laden, lässt die Seite unnötig lange hängen. Beim ersten Aufruf wird die
     * Vorschau erzeugt und danach aus dem Cache bedient.</p>
     */
    @GetMapping("/bilder/file/{dateiname:.+}/vorschau")
    public ResponseEntity<byte[]> getBildVorschau(@PathVariable String dateiname) {
        var bild = bildService.sichtbaresBild(dateiname).orElse(null);
        if (bild == null) {
            return ResponseEntity.notFound().build();
        }

        // Der Dateiname allein ist als Cache-Schlüssel eindeutig (UUID-Präfix beim Upload),
        // durch das Präfix kollidiert er aber auch nicht mit Dokument-Thumbnails.
        String cacheKey = "lieferant-bild:" + dateiname;
        byte[] cached = bildVorschauService.ausCache(cacheKey);
        if (cached != null) {
            return vorschauAntwort(cached, dateiname);
        }

        Path path = bildService.datei(bild).orElse(null);
        if (path == null) {
            return ResponseEntity.notFound().build();
        }

        try {
            byte[] vorschau = bildVorschauService.erzeugeUndCache(cacheKey, new UrlResource(path.toUri()));
            if (vorschau == null) {
                // Format nicht lesbar (z.B. HEIC ohne Plugin) – dann eben das Original
                return originalAlsBytes(path, dateiname);
            }
            return vorschauAntwort(vorschau, dateiname);
        } catch (IOException e) {
            return ResponseEntity.internalServerError().build();
        }
    }

    private ResponseEntity<byte[]> vorschauAntwort(byte[] jpeg, String dateiname) {
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_JPEG)
                .cacheControl(MobilePrincipal.current() != null ? CacheControl.noStore()
                        : CacheControl.maxAge(86400, TimeUnit.SECONDS).cachePrivate())
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        LieferantDateiAntwort.inlineDisposition("vorschau_" + dateiname))
                .body(jpeg);
    }

    private ResponseEntity<byte[]> originalAlsBytes(Path path, String dateiname) throws IOException {
        String inlineTyp = LieferantDateiAntwort.sichererInlineTyp(path);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(LieferantDateiAntwort.inhaltsTyp(inlineTyp)))
                .header(HttpHeaders.CONTENT_DISPOSITION, LieferantDateiAntwort.disposition(inlineTyp, dateiname))
                .header("X-Content-Type-Options", "nosniff")
                .body(Files.readAllBytes(path));
    }

    @PostMapping(value = "/{id}/bilder", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Transactional
    public ResponseEntity<LieferantBildDto> uploadBild(
            @PathVariable Long id,
            @RequestPart("datei") MultipartFile datei,
            @RequestPart(value = "beschreibung", required = false) String beschreibung,
            @RequestParam(value = "token", required = false) String token) {
        Lieferanten lieferant = lieferantenRepository.findById(id).orElse(null);
        if (lieferant == null) {
            return ResponseEntity.notFound().build();
        }
        // Nur aktive Mitarbeiter: deaktivierte verlieren mit altem Token sofort den Zugriff.
        Mitarbeiter mitarbeiter = anmeldeCodes.findeAktiven(token).orElse(null);
        if (mitarbeiter == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        try {
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(bildService.hochladen(lieferant, datei, beschreibung, mitarbeiter));
        } catch (IOException e) {
            return ResponseEntity.internalServerError().build();
        }
    }

    @DeleteMapping("/{id}/bilder/{bildId}")
    @Transactional
    public ResponseEntity<Void> deleteBild(@PathVariable Long id, @PathVariable Long bildId) {
        if (!lieferantenRepository.existsById(id) || !bildService.loesche(id, bildId)) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.noContent().build();
    }
}
