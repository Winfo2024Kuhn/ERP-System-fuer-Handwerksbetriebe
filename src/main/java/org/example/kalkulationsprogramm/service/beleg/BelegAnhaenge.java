package org.example.kalkulationsprogramm.service.beleg;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegAnhang;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.repository.BelegAnhangRepository;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.service.BelegAuditService;
import org.example.kalkulationsprogramm.util.DateiLoeschung;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Dateien, die später zu einem Beleg dazukommen, z. B. das Foto der unterschriebenen Lohnquittung. Geht auch nach dem
 * Monatsabschluss: Es kommt nur etwas dazu, Belegdatei und Buchung bleiben unberührt, und jeder Anhang steht im
 * Verlauf. Löschen oder Ersetzen gibt es nicht.
 */
@Service
@RequiredArgsConstructor
public class BelegAnhaenge {

    /** Mehr Dateien nimmt ein Beleg nicht auf. */
    static final int HOECHSTENS = 10;

    private static final int MAX_NAME = 255;

    private final BelegRepository belege;
    private final BelegAnhangRepository anhaenge;
    private final BelegAbfrage abfrage;
    private final BelegUpload upload;
    private final BelegAuditService auditService;

    /** Eine Datei samt dem, was zum Ausliefern nötig ist. */
    public record Datei(Path pfad, String mimeType, String name) {
    }

    /**
     * @return der neue Anhang oder leer, wenn es den Beleg nicht gibt
     * @throws IllegalArgumentException leere, zu große oder unerlaubte Datei (400)
     * @throws ResponseStatusException  409, wenn der Beleg schon {@value #HOECHSTENS} Anhänge hat; am Handy 404 für
     *                                  fremde Belege
     */
    @Transactional(rollbackFor = IOException.class)
    public Optional<BelegDto.Anhang> haengeAn(Long belegId, MultipartFile datei, Mitarbeiter wer) throws IOException {
        String name = BelegUpload.pruefeDatei(datei);
        // Gesperrt geladen, sonst kämen zwei gleichzeitige Uploads zusammen über die Grenze.
        Beleg beleg = belege.findByIdZumAendern(belegId).orElse(null);
        if (beleg == null || abfrage.sichtbarerBeleg(belegId) == null) {
            return Optional.empty();
        }
        if (anhaenge.countByBelegId(belegId) >= HOECHSTENS) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "An einem Beleg können höchstens " + HOECHSTENS + " Dateien hängen.");
        }
        String gespeichert = UUID.randomUUID() + name.substring(name.lastIndexOf('.')).toLowerCase(Locale.ROOT);
        Path ziel = upload.dateiPfad(gespeichert);
        Files.createDirectories(ziel.getParent());
        DateiLoeschung.beiRollback("Anhang von Beleg " + belegId, ziel);
        datei.transferTo(ziel);

        BelegAnhang anhang = new BelegAnhang();
        anhang.setBeleg(beleg);
        anhang.setOriginalDateiname(name.length() > MAX_NAME ? name.substring(name.length() - MAX_NAME) : name);
        anhang.setGespeicherterDateiname(gespeichert);
        anhang.setMimeType(datei.getContentType().toLowerCase(Locale.ROOT));
        try (InputStream in = Files.newInputStream(ziel)) {
            anhang.setDateiHash(BelegUpload.fingerabdruck(in));
        }
        anhang.setHochgeladenAm(LocalDateTime.now());
        anhang.setHochgeladenVon(wer);
        anhang = anhaenge.save(anhang);
        auditService.protokolliereAenderung(beleg, wer, "Datei angehängt: " + anhang.getOriginalDateiname()
                + " (Prüfsumme " + anhang.getDateiHash() + ")", null);
        return Optional.of(alsDto(anhang));
    }

    /** @return leer, wenn es den Anhang an diesem Beleg nicht gibt */
    @Transactional(readOnly = true)
    public Optional<Datei> datei(Long belegId, Long anhangId) {
        if (abfrage.sichtbarerBeleg(belegId) == null) {
            return Optional.empty();
        }
        return anhaenge.findByIdAndBelegId(anhangId, belegId).map(a -> new Datei(
                upload.dateiPfad(a.getGespeicherterDateiname()), a.getMimeType(), a.getOriginalDateiname()));
    }

    public static List<BelegDto.Anhang> alsDto(List<BelegAnhang> anhaenge) {
        return anhaenge.stream().map(BelegAnhaenge::alsDto).toList();
    }

    private static BelegDto.Anhang alsDto(BelegAnhang a) {
        return new BelegDto.Anhang(a.getId(), a.getOriginalDateiname(), a.getMimeType(), a.getHochgeladenAm());
    }
}
