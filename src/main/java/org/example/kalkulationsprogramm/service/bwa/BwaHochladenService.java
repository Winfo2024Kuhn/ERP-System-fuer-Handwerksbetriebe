package org.example.kalkulationsprogramm.service.bwa;

import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.domain.BwaHerkunft;
import org.example.kalkulationsprogramm.domain.BwaTyp;
import org.example.kalkulationsprogramm.domain.BwaUpload;
import org.example.kalkulationsprogramm.dto.BwaUploadDto;
import org.example.kalkulationsprogramm.repository.BwaUploadRepository;
import org.example.kalkulationsprogramm.service.SteuerberaterPeriode;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * BWA-PDF hochladen und gespeicherte BWAs neu lesen. Gelesen wird nach Fachregel 6
 * ({@link BwaLeseService}): erst lokal, KI nur mit Zustimmung.
 *
 * <p>Nur PDFs (Endung <b>und</b> {@code %PDF}-Kopf), höchstens 20 MB. Die Datei liegt unter einer
 * UUID in der {@link BwaDateiablage}; vom Originalnamen bleibt nur der reine Dateiname als
 * Anzeigename (ohne Pfad-Anteile).</p>
 *
 * <p>Das Lesen (PDF-Text, bei Bedarf die KI mit bis zu drei Minuten Wartezeit) läuft <b>ohne</b>
 * Datenbank-Transaktion; nur Laden und Speichern sind je eine kurze Transaktion. So hält ein
 * langsamer KI-Aufruf keine Datenbank-Verbindung fest.</p>
 */
@Slf4j
@Service
public class BwaHochladenService {

    static final long MAX_BYTES = PdfLayoutText.MAX_BYTES;
    private static final byte[] PDF_KOPF = "%PDF".getBytes(StandardCharsets.US_ASCII);
    private static final int MAX_NAME = 255;

    private final BwaUploadRepository uploads;
    private final BwaDateiablage ablage;
    private final BwaDateiZugriff dateien;
    private final BwaLeseService leseService;
    private final TransactionTemplate transaktion;

    public BwaHochladenService(BwaUploadRepository uploads, BwaDateiablage ablage, BwaDateiZugriff dateien,
            BwaLeseService leseService, PlatformTransactionManager transaktionen) {
        this.uploads = uploads;
        this.ablage = ablage;
        this.dateien = dateien;
        this.leseService = leseService;
        this.transaktion = new TransactionTemplate(transaktionen);
    }

    /**
     * Jahr und Monat: Parameter, sonst aus dem Text der PDF, sonst aus dem Dateinamen; sonst 400.
     */
    public BwaUploadDto hochladen(MultipartFile datei, Integer jahr, Integer monat) {
        byte[] inhalt = pruefePdf(datei);
        if (jahr != null) {
            BwaPruefung.jahr(jahr);
        }
        BwaPruefung.monat(monat);
        BwaUpload bwa = new BwaUpload();
        bwa.setHerkunft(BwaHerkunft.HOCHGELADEN);
        bwa.setOriginalDateiname(anzeigename(datei.getOriginalFilename()));
        bwa.setUploadDatum(LocalDateTime.now());
        BwaLeseService.Kopfdaten kopf = leseService.lies(bwa, inhalt, true);
        Optional<SteuerberaterPeriode> ausName = SteuerberaterPeriode.nurAusDateiname(bwa.getOriginalDateiname());
        Integer j = jahr != null ? jahr : kopf.jahr() != null ? kopf.jahr() : ausName.map(SteuerberaterPeriode::jahr).orElse(null);
        Integer m = monat != null ? monat : kopf.monat() != null ? kopf.monat() : ausName.map(SteuerberaterPeriode::monat).orElse(null);
        if (j == null || m == null) {
            // Eigener Status (422), damit der Client nachfragt, ohne den Meldungstext auszuwerten.
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT,
                    "Monat und Jahr ließen sich nicht erkennen. Bitte von Hand angeben.");
        }
        bwa.setJahr(j);
        bwa.setMonat(m);
        bwa.setTyp(BwaTyp.MONATLICH);
        String dateiname = ablage.speichere(inhalt);
        bwa.setGespeicherterDateiname(dateiname);
        BwaUploadDto dto;
        try {
            dto = speichere(bwa);
        } catch (RuntimeException e) {
            // Ohne Eintrag in der Datenbank fände niemand die Datei wieder.
            ablage.loesche(dateiname);
            throw e;
        }
        log.info("[BWA] {} hochgeladen ({} Zeilen)", dto.getId(), bwa.getPositionen().size());
        return dto;
    }

    public BwaUploadDto neuLesen(Long id) {
        Geladen geladen = transaktion.execute(status -> lade(id));
        leseService.lies(geladen.bwa(), geladen.inhalt(), true);
        return speichere(geladen.bwa());
    }

    private record Geladen(BwaUpload bwa, byte[] inhalt) {
    }

    private Geladen lade(Long id) {
        BwaUpload bwa = uploads.findMitPositionen(id).orElseThrow(BwaPruefung::bwaFehlt);
        if (bwa.getHerkunft() == BwaHerkunft.HAND) {
            throw BwaPruefung.ungueltig("Diese BWA wurde von Hand angelegt und hat keine Datei.");
        }
        byte[] inhalt = dateien.lies(bwa)
                .orElseThrow(() -> BwaPruefung.ungueltig("Die Datei dieser BWA ist nicht mehr da."));
        return new Geladen(bwa, inhalt);
    }

    /** Speichert und baut die Antwort in derselben kurzen Transaktion (verknüpfte Daten werden nachgeladen). */
    private BwaUploadDto speichere(BwaUpload bwa) {
        return transaktion.execute(status -> BwaMapper.alsDtoMitZeilen(uploads.save(bwa)));
    }

    private static byte[] pruefePdf(MultipartFile datei) {
        String meldung = "Bitte eine PDF-Datei hochladen.";
        if (datei == null || datei.isEmpty() || datei.getOriginalFilename() == null
                || !datei.getOriginalFilename().toLowerCase(Locale.ROOT).strip().endsWith(".pdf")) {
            throw BwaPruefung.ungueltig(meldung);
        }
        if (datei.getSize() > MAX_BYTES) {
            throw BwaPruefung.ungueltig("Die Datei ist größer als 20 MB.");
        }
        byte[] inhalt;
        try {
            inhalt = datei.getBytes();
        } catch (IOException e) {
            throw BwaPruefung.ungueltig(meldung);
        }
        if (inhalt.length < PDF_KOPF.length || !Arrays.equals(inhalt, 0, PDF_KOPF.length, PDF_KOPF, 0, PDF_KOPF.length)) {
            throw BwaPruefung.ungueltig(meldung);
        }
        return inhalt;
    }

    /** Nur der reine Dateiname, ohne Pfad und ohne Zeichen, die in Dateinamen nichts verloren haben. */
    static String anzeigename(String original) {
        String name = original == null ? "" : original.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1);
        name = name.replaceAll("[\\\\/:*?\"<>|]", "_");
        name = Path.of(name.isBlank() ? "bwa.pdf" : name).getFileName().toString();
        return name.length() > MAX_NAME ? name.substring(name.length() - MAX_NAME) : name;
    }
}
