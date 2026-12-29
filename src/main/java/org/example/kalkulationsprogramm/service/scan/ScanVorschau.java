package org.example.kalkulationsprogramm.service.scan;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.service.BildVorschauService;
import org.example.kalkulationsprogramm.service.beleg.BelegUpload;
import org.example.kalkulationsprogramm.service.vorschau.PdfErsteSeiteAlsBild;
import org.example.kalkulationsprogramm.service.vorschau.Umrechnungsplaetze;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.ETag;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * Erste Seite eines Scans als kleines JPEG. Rechte und Eigentum prüft jeder Abruf neu, auch vor „unverändert“ (304).
 * Der Server merkt sich nichts: Das Handy behält das Bild, und die Datei eines Belegs ändert sich nie.
 */
@Slf4j
@Service
public class ScanVorschau {

    /** Reicht für die Karte und das kleine Bild im Fenster auch auf scharfen Handy-Bildschirmen. */
    static final int MAX_KANTE = 720;
    static final String KEINE_VORSCHAU = "Für diesen Scan gibt es keine Vorschau.";

    private static final int PARALLEL = 2;
    private static final long WARTEZEIT_MS = 10_000;

    private final ScanAbfrage scans;
    private final BelegUpload dateien;
    private final BildVorschauService bilder;
    private final PdfErsteSeiteAlsBild pdfs;
    private final Umrechnungsplaetze plaetze;

    /** {@code jpeg == null} heißt unverändert, das Handy hat das Bild schon. */
    public record Bild(String etag, byte[] jpeg) {
    }

    @Autowired
    public ScanVorschau(ScanAbfrage scans, BelegUpload dateien, BildVorschauService bilder, PdfErsteSeiteAlsBild pdfs) {
        this(scans, dateien, bilder, pdfs, new Umrechnungsplaetze(PARALLEL, WARTEZEIT_MS));
    }

    ScanVorschau(ScanAbfrage scans, BelegUpload dateien, BildVorschauService bilder, PdfErsteSeiteAlsBild pdfs,
                 Umrechnungsplaetze plaetze) {
        this.scans = scans;
        this.dateien = dateien;
        this.bilder = bilder;
        this.pdfs = pdfs;
        this.plaetze = plaetze;
    }

    /**
     * @param wennNichtGleich Wert von {@code If-None-Match} oder {@code null}
     * @throws ResponseStatusException 403/404 wie beim Scan selbst, 404 auch ohne darstellbare Datei
     * @throws org.example.kalkulationsprogramm.service.vorschau.UmrechnungAusgelastetException zu viele gleichzeitig
     */
    public Bild vorschau(Long mitarbeiterId, Long id, String wennNichtGleich) {
        Beleg beleg = scans.beleg(mitarbeiterId, id);
        if (!ScanAnsicht.hatVorschau(beleg)) {
            throw keine();
        }
        String etag = "\"scan-vorschau-v1-" + id + "\"";
        if (passt(wennNichtGleich, etag)) {
            return new Bild(etag, null);
        }
        byte[] jpeg = plaetze.belege(() -> erzeuge(beleg));
        if (jpeg == null) {
            throw keine();
        }
        return new Bild(etag, jpeg);
    }

    private byte[] erzeuge(Beleg beleg) {
        Path datei = dateien.dateiPfad(beleg);
        try {
            if (!Files.isRegularFile(datei)) {
                return null;
            }
            return "application/pdf".equalsIgnoreCase(beleg.getMimeType())
                    ? pdfs.alsJpeg(datei, MAX_KANTE)
                    : bilder.erzeugeVerkleinert(new FileSystemResource(datei), MAX_KANTE);
        } catch (IOException | RuntimeException | StackOverflowError e) {
            log.info("Keine Vorschau zu Beleg {}: {}", beleg.getId(), e.getClass().getSimpleName());
            return null;
        }
    }

    private static boolean passt(String wennNichtGleich, String etag) {
        if (wennNichtGleich == null || wennNichtGleich.isBlank()) {
            return false;
        }
        try {
            return ETag.parse(wennNichtGleich).stream()
                    .anyMatch(e -> e.isWildcard() || e.compare(ETag.create(etag), false));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static ResponseStatusException keine() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, KEINE_VORSCHAU);
    }
}
