package org.example.kalkulationsprogramm.service.beleg;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegAufteilungsModus;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.BelegKiAnalyseStatus;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.service.BelegAuditService;
import org.example.kalkulationsprogramm.service.BelegKiAnalyseService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Hochladen eines Belegs vom Scanner (Handy und PC): Datei prüfen und unter {@code uploads/belege} ablegen, Beleg mit
 * Status {@code NEU} anlegen, Erfassung protokollieren und die KI-Erkennung nach dem Commit anstoßen. Die KI blockiert
 * die Antwort nicht – sobald die Beleg-ID zurückkommt, ist der Scanner frei für den nächsten Beleg.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BelegUpload {

    /** Erlaubte Dateitypen. SVG fehlt bewusst (Stored XSS über die Vorschau). */
    private static final Set<String> ERLAUBTE_MIME_TYPES = Set.of(
            "image/jpeg", "image/jpg", "image/png", "image/webp",
            "image/heic", "image/heif", "application/pdf");

    /** Erlaubte Endungen – zusätzlich zum Typ, denn den Typ meldet der Client. */
    private static final Set<String> ERLAUBTE_ENDUNGEN = Set.of(
            ".jpg", ".jpeg", ".png", ".webp", ".heic", ".heif", ".pdf");

    /** Höchstgröße einer Belegdatei; die allgemeine Upload-Grenze ist großzügiger. */
    private static final long MAX_DATEI_BYTES = 25L * 1024 * 1024;

    private final BelegRepository belegRepository;
    private final LieferantenRepository lieferantenRepository;
    private final BelegAuditService auditService;
    private final BelegKiAnalyseService kiAnalyseService;

    @Value("${upload.path:uploads}")
    private String uploadPath;

    /**
     * @param lieferantId      optional vom Handy-Scanner vorausgewählter Lieferant; eine unbekannte ID wird ignoriert,
     *                         damit ein veralteter Client den Upload nicht zerstört. Die KI sucht dann keinen Lieferanten
     *                         mehr per Name; das Lieferanten-Dokument entsteht nach {@link BelegKette}
     * @param aufteilungsModus {@code null} = {@code VOLLSTAENDIG}
     * @throws IllegalArgumentException leere, zu große, unerlaubte Datei oder Dateiname mit Pfadteilen (Controller: 400)
     */
    @Transactional
    public Beleg hochladen(MultipartFile datei, Long lieferantId, BelegAufteilungsModus aufteilungsModus,
                           Mitarbeiter uploader) throws IOException {
        return hochladen(datei, lieferantId, aufteilungsModus, uploader, null);
    }

    /**
     * Wie {@link #hochladen(MultipartFile, Long, BelegAufteilungsModus, Mitarbeiter)}, mit schon bekannter Art.
     *
     * @param art {@code null} = die KI erkennt sie; sonst geht sie der KI vor
     */
    @Transactional
    public Beleg hochladen(MultipartFile datei, Long lieferantId, BelegAufteilungsModus aufteilungsModus,
                           Mitarbeiter uploader, LieferantDokumentTyp art) throws IOException {
        String originalFilename = pruefeDatei(datei);
        String mimeType = datei.getContentType().toLowerCase(Locale.ROOT);

        String storedFilename = UUID.randomUUID() + "_" + originalFilename;
        Path belegDir = Path.of(uploadPath, "belege");
        Files.createDirectories(belegDir);
        Path target = belegDir.resolve(storedFilename);
        datei.transferTo(target);

        Beleg beleg = new Beleg();
        // Fingerabdruck direkt nach dem Speichern: Im Steuerberater-Paket ist so nachweisbar, dass das Bild im Ordner
        // genau das geprüfte ist – ein später ausgetauschtes Foto fällt beim Abgleich auf.
        beleg.setDateiHash(berechneDateiHash(target));
        beleg.setStatus(BelegStatus.NEU);
        beleg.setKiAnalyseStatus(BelegKiAnalyseStatus.PENDING);
        beleg.setBelegKategorie(BelegKategorie.UNZUGEORDNET);
        beleg.setAufteilungsModus(aufteilungsModus != null ? aufteilungsModus : BelegAufteilungsModus.VOLLSTAENDIG);
        beleg.setOriginalDateiname(originalFilename);
        beleg.setGespeicherterDateiname(storedFilename);
        beleg.setMimeType(mimeType);
        beleg.setUploadDatum(LocalDateTime.now());
        beleg.setUploadedBy(uploader);
        beleg.setDokumentTyp(art);
        if (lieferantId != null) {
            lieferantenRepository.findById(lieferantId).ifPresent(beleg::setLieferant);
        }

        beleg = belegRepository.save(beleg);
        auditService.protokolliereErfassung(beleg, uploader, null);
        stosseKiAnNachCommit(beleg.getId());
        return beleg;
    }

    /** Ort der Belegdatei unter {@code uploads/belege}. */
    public Path dateiPfad(Beleg beleg) {
        return dateiPfad(beleg.getGespeicherterDateiname());
    }

    /** Wie {@link #dateiPfad(Beleg)}, für eine Datei mit diesem gespeicherten Namen; führt nie aus dem Ordner heraus. */
    Path dateiPfad(String gespeicherterDateiname) {
        Path ordner = Path.of(uploadPath, "belege").toAbsolutePath().normalize();
        Path datei = ordner.resolve(gespeicherterDateiname).normalize();
        if (!datei.startsWith(ordner)) {
            throw new IllegalStateException("Ungültiger gespeicherter Dateiname");
        }
        return datei;
    }

    /**
     * Größe, Dateiname (keine Pfadteile wie {@code ..}, {@code /}, {@code \}), Typ und Endung müssen passen.
     *
     * @return der bereinigte Originalname
     */
    static String pruefeDatei(MultipartFile datei) {
        if (datei == null || datei.isEmpty()) {
            throw new IllegalArgumentException("Datei fehlt");
        }
        if (datei.getSize() > MAX_DATEI_BYTES) {
            throw new IllegalArgumentException("Datei zu groß (max. 25 MB)");
        }
        String originalFilename = StringUtils.cleanPath(
                Objects.requireNonNullElse(datei.getOriginalFilename(), "beleg"));
        if (originalFilename.contains("..") || originalFilename.contains("/")
                || originalFilename.contains("\\")) {
            throw new IllegalArgumentException("Ungueltiger Dateiname");
        }
        String mimeType = datei.getContentType() != null ? datei.getContentType().toLowerCase(Locale.ROOT) : "";
        if (!ERLAUBTE_MIME_TYPES.contains(mimeType)) {
            throw new IllegalArgumentException("Dateityp nicht erlaubt. Erlaubt sind: JPG, PNG, WEBP, HEIC, PDF");
        }
        String lower = originalFilename.toLowerCase(Locale.ROOT);
        int dot = lower.lastIndexOf('.');
        String endung = dot >= 0 ? lower.substring(dot) : "";
        if (!ERLAUBTE_ENDUNGEN.contains(endung)) {
            throw new IllegalArgumentException(
                    "Dateiendung nicht erlaubt. Erlaubt sind: " + String.join(", ", ERLAUBTE_ENDUNGEN));
        }
        return originalFilename;
    }

    /**
     * Die KI-Erkennung startet erst nach dem Commit – sonst sähe der Hintergrund-Thread den neuen Beleg in seiner
     * eigenen Transaktion noch nicht. Ohne Transaktion (Tests) sofort.
     */
    private void stosseKiAnNachCommit(Long belegId) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    stosseKiAn(belegId);
                }
            });
        } else {
            stosseKiAn(belegId);
        }
    }

    private void stosseKiAn(Long belegId) {
        try {
            kiAnalyseService.analysiereBelegAsync(belegId);
        } catch (Exception e) {
            log.warn("KI-Analyse fuer Beleg {} konnte nicht angestossen werden: {}", belegId, e.getMessage());
        }
    }

    /**
     * SHA-256 als Hex-Text, blockweise gelesen (ein 25-MB-Scan muss nicht in den Speicher). Derselbe Wert steht als
     * {@code dateiHash} am Beleg.
     */
    public static String fingerabdruck(InputStream in) throws IOException {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] puffer = new byte[8192];
            int gelesen;
            while ((gelesen = in.read(puffer)) > 0) {
                md.update(puffer, 0, gelesen);
            }
            return HexFormat.of().formatHex(md.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e); // SHA-256 gehört zu jedem Java
        }
    }

    /** Scheitert das Lesen, bleibt der Fingerabdruck leer – ein verlorener Beleg wäre schlimmer. */
    private static String berechneDateiHash(Path datei) {
        try (InputStream in = Files.newInputStream(datei)) {
            return fingerabdruck(in);
        } catch (Exception e) {
            log.warn("Datei-Fingerabdruck konnte nicht berechnet werden: {}", e.getClass().getSimpleName());
            return null;
        }
    }
}
