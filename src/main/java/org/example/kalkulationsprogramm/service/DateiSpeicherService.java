package org.example.kalkulationsprogramm.service;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.AnfrageDokument;
import org.example.kalkulationsprogramm.domain.AnfrageGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Dokument;
import org.example.kalkulationsprogramm.domain.DokumentGruppe;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.Mahnstufe;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.ProjektDokument;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.Zugferd.ZugferdDaten;
import org.example.kalkulationsprogramm.exception.ForbiddenException;
import org.example.kalkulationsprogramm.exception.NotFoundException;
import org.example.kalkulationsprogramm.mapper.ProduktkategorieMapper;
import org.example.kalkulationsprogramm.repository.AnfrageDokumentRepository;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.KundeRepository;
import org.example.kalkulationsprogramm.repository.ProduktkategorieRepository;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService;
import org.example.kalkulationsprogramm.util.Rechnungsnummern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import jakarta.transaction.Transactional;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class DateiSpeicherService {
    private final ProjektDokumentRepository dokumentRepository;
    private final ProjektRepository projektRepository;
    private final AnfrageDokumentRepository anfrageDokumentRepository;
    private final AnfrageRepository anfrageRepository;
    private final Path dokumentenSpeicherplatz;
    private final Path anfragenSpeicherplatz;
    /** Läuft der Server unter Windows? In Tests umschaltbar. */
    boolean istWindows = java.io.File.separatorChar == '\\';
    private final Path bilderSpeicherplatz;
    private final Path schnittbilderSpeicherplatz;
    private final ProduktkategorieRepository produktkategorieRepository;
    private final KundeRepository kundeRepository;
    private final ZugferdExtractorService zugferdExtractorService;
    private final ProduktkategorieMapper produktkategorieMapper;
    private final String networkDriveLetter;
    private final SystemSettingsService systemSettingsService;
    /** Leitet Auftragspreis und Bezahlt-Status aus den Dokumenten ab. */
    private final AusgangsGeschaeftsDokumentService ausgangsGeschaeftsDokumentService;
    private final ProjektpreisService projektpreisService;
    /** Cache der Datei-Ordner-Auflösung; invalidiert sich, wenn der Einstellungs-String wechselt. */
    private volatile String zuletztAufgeloesterDateiOrdner;
    private volatile Path dateiOrdnerCache;
    private static final List<String> ERLAUBTE_BILD_TYPEN = List.of("image/jpeg", "image/png", "image/gif",
            "image/webp");
    private static final Pattern AUSGANGSRECHNUNG_INVOICE_PATTERN = Pattern.compile("\\d{4}/\\d{2}/\\d{5}");

    // Für Mitarbeiter-Dokument-Vorschau: Setter-Injection, da Konstruktor schon
    // sehr groß ist
    @Setter(onMethod_ = @org.springframework.beans.factory.annotation.Autowired)
    private org.example.kalkulationsprogramm.repository.MitarbeiterDokumentRepository mitarbeiterDokumentRepository;

    // Für Bestellungskosten-Zuordnungen zu Projekten
    @Setter(onMethod_ = @org.springframework.beans.factory.annotation.Autowired)
    private org.example.kalkulationsprogramm.repository.LieferantDokumentProjektAnteilRepository lieferantDokumentProjektAnteilRepository;

    @Autowired
    public DateiSpeicherService(@Value("${file.upload-dir}") String uploadDir,
            @Value("${file.offer-upload-dir:${file.upload-dir}}") String offerUploadDir,
            @Value("${file.image-upload-dir}") String iconUploadDir,
            @Value("${file.cutaway_images-dir:${file.image-upload-dir}}") String cutawayImagesDir,
            @Value("${hicad.network-drive-letter:}") String networkDriveLetter,
            ProjektDokumentRepository projektDokumentRepository,
            ProjektRepository projektRepository,
            AnfrageDokumentRepository anfrageDokumentRepository,
            AnfrageRepository anfrageRepository,
            ProduktkategorieRepository produktkategorieRepository,
            KundeRepository kundeRepository,
            ZugferdExtractorService zugferdExtractorService,
            ProduktkategorieMapper produktkategorieMapper,
            SystemSettingsService systemSettingsService,
            AusgangsGeschaeftsDokumentService ausgangsGeschaeftsDokumentService,
            ProjektpreisService projektpreisService) {
        this.ausgangsGeschaeftsDokumentService = ausgangsGeschaeftsDokumentService;
        this.projektpreisService = projektpreisService;
        this.dokumentRepository = projektDokumentRepository;
        this.projektRepository = projektRepository;
        this.anfrageDokumentRepository = anfrageDokumentRepository;
        this.anfrageRepository = anfrageRepository;
        this.dokumentenSpeicherplatz = Path.of(uploadDir).toAbsolutePath().normalize();
        this.anfragenSpeicherplatz = Path.of(offerUploadDir).toAbsolutePath().normalize();
        this.bilderSpeicherplatz = Path.of(iconUploadDir).toAbsolutePath().normalize();
        this.schnittbilderSpeicherplatz = Path.of(cutawayImagesDir).toAbsolutePath().normalize();
        this.produktkategorieRepository = produktkategorieRepository;
        this.kundeRepository = kundeRepository;
        this.zugferdExtractorService = zugferdExtractorService;
        this.produktkategorieMapper = produktkategorieMapper;
        this.networkDriveLetter = networkDriveLetter != null ? networkDriveLetter.trim() : "";
        this.systemSettingsService = systemSettingsService;

        try {
            Files.createDirectories(this.bilderSpeicherplatz);
            Files.createDirectories(this.dokumentenSpeicherplatz);
            Files.createDirectories(this.anfragenSpeicherplatz);
            Files.createDirectories(this.schnittbilderSpeicherplatz);
        } catch (Exception exception) {
            throw new RuntimeException("Konnte das Upload-Verzeichnis nicht erstellen.", exception);
        }
    }

    /**
     * Löst den gemeinsamen Datei-Ordner (HiCAD/Tenado/Excel) bei jedem Zugriff
     * über die System-Einstellungen auf, damit Änderungen aus dem
     * Ersteinrichtungs-Assistenten ohne Neustart wirken. Das Ergebnis wird
     * gecacht, bis sich der Einstellungs-String ändert.
     */
    private Path hicadSpeicherplatz() {
        String konfiguriert = systemSettingsService.getDateiOrdnerPfad();
        Path cache = this.dateiOrdnerCache;
        if (cache == null || !konfiguriert.equals(this.zuletztAufgeloesterDateiOrdner)) {
            Path neu = Path.of(konfiguriert).toAbsolutePath().normalize();
            try {
                Files.createDirectories(neu);
            } catch (Exception exception) {
                throw new RuntimeException("Konnte den Datei-Ordner nicht erstellen: " + neu, exception);
            }
            this.dateiOrdnerCache = neu;
            this.zuletztAufgeloesterDateiOrdner = konfiguriert;
            cache = neu;
        }
        return cache;
    }

    private String hicadNetworkUrl() {
        return systemSettingsService.getDateiOrdnerNetworkUrl();
    }

    private static Path resolveAndValidate(Path baseDir, String filename) {
        String safeName = Path.of(filename).getFileName().toString();
        Path resolved = baseDir.resolve(safeName).normalize();
        if (!resolved.startsWith(baseDir)) {
            throw new SecurityException("Ungültiger Dateipfad: Verzeichnistraversal erkannt");
        }
        return resolved;
    }

    public ProjektDokument speichereDatei(MultipartFile datei, Long projektID) {
        return speichereDatei(datei, projektID, DokumentGruppe.DIVERSE_DOKUMENTE, null);
    }

    public ProjektDokument speichereDatei(MultipartFile datei, Long projektID, DokumentGruppe gruppe) {
        return speichereDatei(datei, projektID, gruppe, null, null);
    }

    public ProjektDokument speichereDatei(MultipartFile datei, Long projektID, DokumentGruppe gruppe,
            Mitarbeiter uploadedBy) {
        return speichereDatei(datei, projektID, gruppe, uploadedBy, null);
    }

    public ProjektDokument speichereDatei(MultipartFile datei, Long projektID, DokumentGruppe gruppe,
            Mitarbeiter uploadedBy,
            Lieferanten lieferant) {
        return speichereDatei(datei, projektID, gruppe, uploadedBy, lieferant, null);
    }

    public ProjektDokument speichereDatei(MultipartFile datei, Long projektID, DokumentGruppe gruppe,
            Mitarbeiter uploadedBy, Lieferanten lieferant, String overrideFilename) {
        Projekt projekt = projektRepository.findById(projektID)
                .orElseThrow(() -> new RuntimeException("Projekt nicht gefunden!"));
        String rawName = overrideFilename != null ? overrideFilename
                : StringUtils.cleanPath(Objects.requireNonNull(datei.getOriginalFilename()));
        String originalDateiname = Path.of(rawName).getFileName().toString();
        String gespeicherterDateiname = generiereEinzigartigenDateinamen(originalDateiname);
        String lowerName = originalDateiname.toLowerCase();
        boolean isDrawing = lowerName.contains("zeichnung") || lowerName.contains("entwurf");
        boolean useHicadStorage = lowerName.endsWith(".sza") || lowerName.endsWith(".tcd")
                || lowerName.endsWith(".xls") || lowerName.endsWith(".xlsx") || lowerName.endsWith(".xlsm")
                || lowerName.endsWith(".csv") || lowerName.endsWith(".ods") || lowerName.endsWith(".xlsb");
        Path basisPfad = useHicadStorage ? hicadSpeicherplatz() : this.dokumentenSpeicherplatz;
        Path zielPfad = resolveAndValidate(basisPfad, gespeicherterDateiname);

        try {
            Files.copy(datei.getInputStream(), zielPfad, StandardCopyOption.REPLACE_EXISTING);
            if (useHicadStorage) {
                kopiereNachNetzwerkFreigabeFallsAbweichend(gespeicherterDateiname, zielPfad);
            }
        } catch (IOException ioException) {
            throw new RuntimeException("Datei konnte nicht gespeichert werden.", ioException);
        }
        ProjektDokument dokument;
        // Bei PDFs wird versucht, ZUGFeRD-Metadaten zu extrahieren
        boolean istPdf = "application/pdf".equalsIgnoreCase(datei.getContentType());
        if (istPdf) {
            try {
                var zugferdDaten = this.zugferdExtractorService.extract(zielPfad.toString(), originalDateiname);
                // Ist die Rechnung (z. B. als "RE-…") schon erfasst, bleibt die Datei ein normales Dokument –
                // sonst entstünde ein zweiter offener Posten und die Rechnung zählte doppelt (Issue #503).
                boolean istAusgangsrechnung = isAusgangsrechnungInvoiceId(zugferdDaten.getRechnungsnummer())
                        && !dokumentRepository.existsRechnungsnummer(
                                Rechnungsnummern.schreibweisen(zugferdDaten.getRechnungsnummer()));
                if (istAusgangsrechnung) {
                    var geschaeftsdokument = new ProjektGeschaeftsdokument();
                    String dokumentart = normalizeGeschaeftsdokumentart(zugferdDaten.getGeschaeftsdokumentart());
                    geschaeftsdokument.setDokumentid(zugferdDaten.getRechnungsnummer());
                    geschaeftsdokument.setGeschaeftsdokumentart(dokumentart);
                    geschaeftsdokument.setRechnungsdatum(zugferdDaten.getRechnungsdatum());
                    geschaeftsdokument.setFaelligkeitsdatum(
                            (istRechnung(dokumentart) || istMahnung(dokumentart)) ? zugferdDaten.getFaelligkeitsdatum()
                                    : null);
                    geschaeftsdokument.setBruttoBetrag(zugferdDaten.getBetrag());
                    geschaeftsdokument.setBezahlt(false);
                    dokument = geschaeftsdokument;
                    if (dokumentart.toLowerCase().contains("auftragsbest")) {
                        if (projekt.getAuftragsnummer() == null || projekt.getAuftragsnummer().isBlank()) {
                            projekt.setAuftragsnummer(zugferdDaten.getRechnungsnummer());
                            projektRepository.save(projekt);
                        }
                    }
                } else {
                    if (isDrawing) {
                        var geschaeftsdokument = new ProjektGeschaeftsdokument();
                        // Dokument-ID aus Dateiname ableiten (ohne Endung)
                        String base = originalDateiname;
                        int dot = base.lastIndexOf('.');
                        if (dot > 0)
                            base = base.substring(0, dot);
                        geschaeftsdokument.setDokumentid(base);
                        geschaeftsdokument.setGeschaeftsdokumentart("Zeichnung");
                        dokument = geschaeftsdokument;
                    } else {
                        dokument = new ProjektDokument();
                    }
                }
            } catch (Exception ignored) {
                if (isDrawing) {
                    var geschaeftsdokument = new ProjektGeschaeftsdokument();
                    String base = originalDateiname;
                    int dot = base.lastIndexOf('.');
                    if (dot > 0)
                        base = base.substring(0, dot);
                    geschaeftsdokument.setDokumentid(base);
                    geschaeftsdokument.setGeschaeftsdokumentart("Zeichnung");
                    dokument = geschaeftsdokument;
                } else {
                    dokument = new ProjektDokument();
                }
            }
        } else {
            dokument = new ProjektDokument();
        }

        dokument.setProjekt(projekt);
        dokument.setOriginalDateiname(originalDateiname);
        dokument.setGespeicherterDateiname(gespeicherterDateiname);
        dokument.setDateityp(datei.getContentType());
        dokument.setDateigroesse(datei.getSize());
        dokument.setUploadDatum(LocalDate.now());
        DokumentGruppe verwendeteGruppe = gruppe;
        if (dokument instanceof ProjektGeschaeftsdokument && isDrawing) {
            verwendeteGruppe = DokumentGruppe.GESCHAEFTSDOKUMENTE;
        }
        dokument.setDokumentGruppe(verwendeteGruppe);
        dokument.setUploadedBy(uploadedBy);
        if (lieferant != null) {
            dokument.setLieferant(lieferant);
        }

        ProjektDokument gespeichertesDokument = dokumentRepository.save(dokument);
        aktualisiereProjektFinanzstatus(projektID);
        return gespeichertesDokument;
    }

    public AnfrageDokument speichereAnfragesDatei(MultipartFile datei, Long anfrageID, DokumentGruppe gruppe) {
        return speichereAnfragesDatei(datei, anfrageID, gruppe, null);
    }

    public AnfrageDokument speichereAnfragesDatei(MultipartFile datei, Long anfrageID, DokumentGruppe gruppe,
            Mitarbeiter uploadedBy) {
        Anfrage anfrage = anfrageRepository.findById(anfrageID)
                .orElseThrow(() -> new RuntimeException("Anfrage nicht gefunden!"));
        String originalDateiname = Path.of(StringUtils.cleanPath(Objects.requireNonNull(datei.getOriginalFilename()))).getFileName().toString();
        String gespeicherterDateiname = generiereEinzigartigenDateinamen(originalDateiname);
        String lowerName = originalDateiname.toLowerCase();
        boolean isDrawing = lowerName.contains("zeichnung") || lowerName.contains("entwurf");
        boolean useHicadStorage = lowerName.endsWith(".sza") || lowerName.endsWith(".tcd")
                || lowerName.endsWith(".xls") || lowerName.endsWith(".xlsx") || lowerName.endsWith(".xlsm")
                || lowerName.endsWith(".csv") || lowerName.endsWith(".ods") || lowerName.endsWith(".xlsb");
        Path basisPfad = useHicadStorage ? hicadSpeicherplatz() : this.anfragenSpeicherplatz;
        Path zielPfad = resolveAndValidate(basisPfad, gespeicherterDateiname);
        try {
            Files.copy(datei.getInputStream(), zielPfad, StandardCopyOption.REPLACE_EXISTING);
            if (useHicadStorage) {
                kopiereNachNetzwerkFreigabeFallsAbweichend(gespeicherterDateiname, zielPfad);
            }
        } catch (IOException ioException) {
            throw new RuntimeException("Datei konnte nicht gespeichert werden.", ioException);
        }
        AnfrageDokument dokument;
        boolean istPdf = "application/pdf".equalsIgnoreCase(datei.getContentType());
        if (istPdf) {
            try {
                var zugferdDaten = this.zugferdExtractorService.extract(zielPfad.toString(), originalDateiname);
                if (zugferdDaten.getKundennummer() != null && anfrage.getKunde() != null) {
                    anfrage.getKunde().setKundennummer(zugferdDaten.getKundennummer());
                }
                if (zugferdDaten.getBetrag() != null) {
                    anfrage.setBetrag(zugferdDaten.getBetrag());
                }
                anfrageRepository.save(anfrage);
                boolean hatDaten = zugferdDaten.getRechnungsnummer() != null;
                if (hatDaten) {
                    var geschaeftsdokument = new AnfrageGeschaeftsdokument();
                    geschaeftsdokument.setDokumentid(zugferdDaten.getRechnungsnummer());
                    geschaeftsdokument.setGeschaeftsdokumentart(zugferdDaten.getGeschaeftsdokumentart());
                    geschaeftsdokument.setBruttoBetrag(zugferdDaten.getBetrag());
                    dokument = geschaeftsdokument;
                } else {
                    if (isDrawing) {
                        var geschaeftsdokument = new AnfrageGeschaeftsdokument();
                        String base = originalDateiname;
                        int dot = base.lastIndexOf('.');
                        if (dot > 0)
                            base = base.substring(0, dot);
                        geschaeftsdokument.setDokumentid(base);
                        geschaeftsdokument.setGeschaeftsdokumentart("Zeichnung");
                        dokument = geschaeftsdokument;
                    } else {
                        dokument = new AnfrageDokument();
                    }
                }
            } catch (Exception ignored) {
                if (isDrawing) {
                    var geschaeftsdokument = new AnfrageGeschaeftsdokument();
                    String base = originalDateiname;
                    int dot = base.lastIndexOf('.');
                    if (dot > 0)
                        base = base.substring(0, dot);
                    geschaeftsdokument.setDokumentid(base);
                    geschaeftsdokument.setGeschaeftsdokumentart("Zeichnung");
                    dokument = geschaeftsdokument;
                } else {
                    dokument = new AnfrageDokument();
                }
            }
        } else {
            dokument = new AnfrageDokument();
        }
        dokument.setAnfrage(anfrage);
        dokument.setOriginalDateiname(originalDateiname);
        dokument.setGespeicherterDateiname(gespeicherterDateiname);
        dokument.setDateityp(datei.getContentType());
        dokument.setDateigroesse(datei.getSize());
        dokument.setUploadDatum(LocalDate.now());
        dokument.setUploadedBy(uploadedBy);
        DokumentGruppe verwendeteGruppe = gruppe;
        if (dokument instanceof AnfrageGeschaeftsdokument && isDrawing) {
            verwendeteGruppe = DokumentGruppe.GESCHAEFTSDOKUMENTE;
        }
        dokument.setDokumentGruppe(verwendeteGruppe);
        return anfrageDokumentRepository.save(dokument);
    }

    public ProjektGeschaeftsdokument speichereZugferdDatei(Path zugferdPfad, String originalDateiname, Long projektID,
            ZugferdDaten daten) {
        Projekt projekt = projektRepository.findById(projektID)
                .orElseThrow(() -> new RuntimeException("Projekt nicht gefunden!"));
        String gespeicherterDateiname = generiereEinzigartigenDateinamen(originalDateiname);
        Path zielPfad = resolveAndValidate(this.dokumentenSpeicherplatz, gespeicherterDateiname);
        try {
            Files.copy(zugferdPfad, zielPfad, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new RuntimeException("Datei konnte nicht gespeichert werden.", e);
        }
        ProjektGeschaeftsdokument dokument = new ProjektGeschaeftsdokument();
        dokument.setProjekt(projekt);
        dokument.setOriginalDateiname(originalDateiname);
        dokument.setGespeicherterDateiname(gespeicherterDateiname);
        dokument.setDateityp("application/pdf");
        try {
            dokument.setDateigroesse(Files.size(zielPfad));
        } catch (IOException ignored) {
        }
        dokument.setUploadDatum(LocalDate.now());
        dokument.setDokumentGruppe(DokumentGruppe.GESCHAEFTSDOKUMENTE);
        String dokumentart = normalizeGeschaeftsdokumentart(daten.getGeschaeftsdokumentart());
        dokument.setGeschaeftsdokumentart(dokumentart);
        dokument.setMahnstufe(null);
        ProjektGeschaeftsdokument referenz = null;
        if (istMahnung(dokumentart)) {
            if (daten.getReferenzDokumentId() == null) {
                throw new IllegalArgumentException("Für Mahnungen muss eine Referenzrechnung gewählt werden.");
            }
            ProjektDokument referenzDok = dokumentRepository.findById(daten.getReferenzDokumentId())
                    .orElseThrow(() -> new RuntimeException("Referenzrechnung nicht gefunden."));
            if (!(referenzDok instanceof ProjektGeschaeftsdokument referenzGeschaeftsdokument)) {
                throw new RuntimeException("Referenzdokument ist kein Geschäfts­dokument.");
            }
            referenz = referenzGeschaeftsdokument;
            if (referenz.getProjekt() == null || !referenz.getProjekt().getId().equals(projektID)) {
                throw new RuntimeException("Referenzrechnung gehört zu einem anderen Projekt.");
            }
            if (!istRechnung(referenz.getGeschaeftsdokumentart())) {
                throw new IllegalArgumentException("Mahnung muss sich auf eine Rechnung beziehen.");
            }
            dokument.setReferenzDokument(referenz);
            Mahnstufe mahnstufe = parseMahnstufe(daten.getMahnstufe());
            if (mahnstufe == null) {
                mahnstufe = Mahnstufe.ZAHLUNGSERINNERUNG;
            }
            dokument.setMahnstufe(mahnstufe);
        } else {
            dokument.setReferenzDokument(null);
        }
        String rechnungsnummer = daten.getRechnungsnummer();
        if ((rechnungsnummer == null || rechnungsnummer.isBlank()) && referenz != null) {
            rechnungsnummer = referenz.getDokumentid();
        }
        if (rechnungsnummer == null || rechnungsnummer.isBlank()) {
            throw new IllegalArgumentException("Rechnungsnummer muss angegeben werden.");
        }

        // Duplikat-Prüfung: dokumentid muss eindeutig sein, auch mit/ohne Typ-Kürzel (Issue #503)
        if (dokumentRepository.existsRechnungsnummer(Rechnungsnummern.schreibweisen(rechnungsnummer))) {
            throw new IllegalArgumentException("Ein Dokument mit der Rechnungsnummer '" +
                    rechnungsnummer + "' existiert bereits.");
        }

        dokument.setDokumentid(rechnungsnummer);

        LocalDate rechnungsdatum = daten.getRechnungsdatum() != null ? daten.getRechnungsdatum()
                : referenz != null ? referenz.getRechnungsdatum() : null;
        dokument.setRechnungsdatum(rechnungsdatum);

        if ((istRechnung(dokumentart) || istMahnung(dokumentart))) {
            dokument.setFaelligkeitsdatum(daten.getFaelligkeitsdatum());
            if (istMahnung(dokumentart) && dokument.getFaelligkeitsdatum() == null) {
                throw new IllegalArgumentException("Für Mahnungen muss ein neues Zahlungsziel eingetragen werden.");
            }
        } else {
            dokument.setFaelligkeitsdatum(null);
        }

        BigDecimal betrag = daten.getBetrag() != null ? daten.getBetrag()
                : referenz != null ? referenz.getBruttoBetrag() : null;
        if (istMahnung(dokumentart) && betrag == null) {
            throw new IllegalArgumentException(
                    "Für Mahnungen muss ein Betrag angegeben oder in der Referenzrechnung hinterlegt sein.");
        }
        dokument.setBruttoBetrag(betrag);
        dokument.setBezahlt(false);
        ProjektGeschaeftsdokument gespeichertesDokument = (ProjektGeschaeftsdokument) dokumentRepository.save(dokument);
        aktualisiereProjektFinanzstatus(projektID);
        return gespeichertesDokument;
    }

    public AnfrageGeschaeftsdokument speichereAnfragesZugferdDatei(Path zugferdPfad,
            String originalDateiname,
            Long anfrageID,
            ZugferdDaten daten) {
        Anfrage anfrage = anfrageRepository.findById(anfrageID)
                .orElseThrow(() -> new RuntimeException("Anfrage nicht gefunden!"));
        String gespeicherterDateiname = generiereEinzigartigenDateinamen(originalDateiname);
        Path zielPfad = resolveAndValidate(this.anfragenSpeicherplatz, gespeicherterDateiname);
        try {
            Files.copy(zugferdPfad, zielPfad, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new RuntimeException("Datei konnte nicht gespeichert werden.", e);
        }

        AnfrageGeschaeftsdokument dokument = new AnfrageGeschaeftsdokument();
        dokument.setAnfrage(anfrage);
        dokument.setOriginalDateiname(originalDateiname);
        dokument.setGespeicherterDateiname(gespeicherterDateiname);
        dokument.setDateityp("application/pdf");
        try {
            dokument.setDateigroesse(Files.size(zielPfad));
        } catch (IOException ignored) {
        }
        dokument.setUploadDatum(LocalDate.now());
        dokument.setDokumentGruppe(DokumentGruppe.GESCHAEFTSDOKUMENTE);

        String dokumentart = normalizeGeschaeftsdokumentart(daten.getGeschaeftsdokumentart());
        if (istRechnung(dokumentart)) {
            dokumentart = "Angebot";
        }

        // DokumentID: verwende rechnungsnummer, falls null verwende Dateinamen als
        // Fallback
        String dokumentId = daten.getRechnungsnummer();
        if (dokumentId == null || dokumentId.isBlank()) {
            // Fallback: Dateiname ohne Erweiterung als ID
            String base = originalDateiname;
            int dot = base.lastIndexOf('.');
            if (dot > 0) {
                base = base.substring(0, dot);
            }
            dokumentId = base;
        }
        dokument.setDokumentid(dokumentId);
        dokument.setGeschaeftsdokumentart(dokumentart);
        dokument.setBruttoBetrag(daten.getBetrag());

        AnfrageGeschaeftsdokument gespeichertesDokument = (AnfrageGeschaeftsdokument) anfrageDokumentRepository
                .save(dokument);

        boolean geaendert = false;
        if (daten.getBetrag() != null) {
            anfrage.setBetrag(daten.getBetrag());
            geaendert = true;
        }

        if (daten.getKundennummer() != null && !daten.getKundennummer().isBlank()) {
            var existingKunde = kundeRepository.findByKundennummerIgnoreCase(daten.getKundennummer());
            if (existingKunde.isPresent()) {
                anfrage.setKunde(existingKunde.get());
                geaendert = true;
            } else {
                if (daten.getKundenName() != null && !daten.getKundenName().isBlank()) {
                    Kunde k = new Kunde();
                    k.setName(daten.getKundenName());
                    k.setKundennummer(daten.getKundennummer());
                    try {
                        k = kundeRepository.save(k);
                        anfrage.setKunde(k);
                        geaendert = true;
                    } catch (Exception e) {
                        // Ignore
                    }
                }
            }
        }

        if (geaendert) {
            anfrageRepository.save(anfrage);
        }
        return gespeichertesDokument;
    }

    public ProjektDokument speichereErzeugteDatei(byte[] inhalt,
            String originalDateiname,
            Long projektID,
            DokumentGruppe gruppe,
            String contentType) {
        Projekt projekt = projektRepository.findById(projektID)
                .orElseThrow(() -> new RuntimeException("Projekt nicht gefunden!"));
        String gespeicherterDateiname = generiereEinzigartigenDateinamen(originalDateiname);
        Path zielPfad = resolveAndValidate(this.dokumentenSpeicherplatz, gespeicherterDateiname);
        try {
            Files.write(zielPfad, inhalt);
        } catch (IOException e) {
            throw new RuntimeException("Datei konnte nicht gespeichert werden.", e);
        }
        ProjektDokument dokument = new ProjektDokument();
        dokument.setProjekt(projekt);
        dokument.setOriginalDateiname(originalDateiname);
        dokument.setGespeicherterDateiname(gespeicherterDateiname);
        dokument.setDateityp(contentType != null ? contentType : "application/pdf");
        try {
            dokument.setDateigroesse(Files.size(zielPfad));
        } catch (IOException ignored) {
        }
        dokument.setUploadDatum(LocalDate.now());
        dokument.setDokumentGruppe(gruppe != null ? gruppe : DokumentGruppe.PLANUNGSDOKUMENTE);
        return dokumentRepository.save(dokument);
    }

    public void verschiebeAnfragesDatei(AnfrageDokument anfrageDokument, Projekt projekt) {
        ProjektDokument dokument;
        if (anfrageDokument instanceof AnfrageGeschaeftsdokument gesDoc) {
            ProjektGeschaeftsdokument geschaeftsDok = new ProjektGeschaeftsdokument();
            geschaeftsDok.setDokumentid(gesDoc.getDokumentid());
            geschaeftsDok.setGeschaeftsdokumentart(gesDoc.getGeschaeftsdokumentart());
            geschaeftsDok.setBruttoBetrag(gesDoc.getBruttoBetrag());
            dokument = geschaeftsDok;
        } else {
            dokument = new ProjektDokument();
        }

        dokument.setProjekt(projekt);
        dokument.setOriginalDateiname(anfrageDokument.getOriginalDateiname());
        dokument.setGespeicherterDateiname(anfrageDokument.getGespeicherterDateiname());
        dokument.setDateityp(anfrageDokument.getDateityp());
        dokument.setDateigroesse(anfrageDokument.getDateigroesse());
        dokument.setUploadDatum(anfrageDokument.getUploadDatum());
        dokument.setUploadedBy(anfrageDokument.getUploadedBy());
        dokument.setEmailVersandDatum(anfrageDokument.getEmailVersandDatum());
        dokument.setDokumentGruppe(anfrageDokument.getDokumentGruppe());

        dokumentRepository.save(dokument);
        aktualisiereProjektFinanzstatus(projekt.getId());
    }

    public void aktualisiereProjektFinanzstatus(Long projektID) {
        // bruttoPreis und bezahlt werden ausschließlich von
        // ProjektpreisService.aktualisiereProjektPreisAusDokumenten() berechnet.
        // Damit ein von Hand nacherfasstes oder gelöschtes Geschäftsdokument den
        // Auftragspreis sofort nachzieht, delegiert diese Methode dorthin.
        if (projektID == null) {
            return;
        }
        projektpreisService.aktualisiereProjektPreisAusDokumenten(projektID);
    }

    public List<ProjektDokument> holeDokumenteZuProjekt(Long projektID) {
        return dokumentRepository.findByProjektId(projektID);
    }

    public List<AnfrageDokument> holeDokumenteZuAnfrage(Long anfrageID) {
        return anfrageDokumentRepository.findByAnfrageId(anfrageID);
    }

    public List<ProjektGeschaeftsdokument> holeOffeneGeschaeftsdokumente() {
        return dokumentRepository.findOffeneGeschaeftsdokumente();
    }

    /** Bezahlte Kundenrechnungen der letzten 12 Monate, ohne stornierte (Offene Posten, Issue #263). */
    public List<ProjektGeschaeftsdokument> holeBezahlteRechnungen() {
        return dokumentRepository.findBezahlteRechnungenSeit(java.time.LocalDate.now().minusMonths(12));
    }

    public List<ProjektGeschaeftsdokument> holeRechnungenZuProjekt(Long projektId) {
        return dokumentRepository.findRechnungenByProjektId(projektId);
    }

    private double berechneProjektArbeitskosten(Projekt projekt) {
        if (projekt == null || projekt.getId() == null) {
            return 0d;
        }
        Projekt voller = projektRepository.findById(projekt.getId()).orElse(null);
        if (voller == null) {
            return 0d;
        }
        return voller.getZeitbuchungen() != null ? voller.getZeitbuchungen().stream()
                .mapToDouble(z -> {
                    java.math.BigDecimal anzahl = z.getAnzahlInStunden() != null ? z.getAnzahlInStunden()
                            : java.math.BigDecimal.ZERO;
                    java.math.BigDecimal satz = z.getArbeitsgangStundensatz() != null
                            ? z.getArbeitsgangStundensatz().getSatz()
                            : java.math.BigDecimal.ZERO;
                    return anzahl.multiply(satz).doubleValue();
                }).sum() : 0d;
    }

    private double berechneProjektMaterialkosten(Projekt projekt) {
        if (projekt == null || projekt.getId() == null) {
            return 0d;
        }
        Projekt voller = projektRepository.findById(projekt.getId()).orElse(null);
        if (voller == null) {
            return 0d;
        }
        // Manuelle Materialkosten
        double material = voller.getMaterialkosten() != null ? voller.getMaterialkosten().stream()
                .mapToDouble(m -> m.getBetrag() != null ? m.getBetrag().doubleValue() : 0d).sum() : 0d;

        // Artikel im Projekt
        double artikel = voller.getArtikelInProjekt() != null ? voller.getArtikelInProjekt().stream()
                .mapToDouble(a -> a.getPreisProStueck() != null && a.getStueckzahl() != null
                        ? a.getPreisProStueck().multiply(BigDecimal.valueOf(a.getStueckzahl())).doubleValue()
                        : 0d)
                .sum() : 0d;

        // Zugeordnete Bestellungskosten (Lieferanten-Rechnungen)
        double bestellungen = 0d;
        if (lieferantDokumentProjektAnteilRepository != null) {
            var zuordnungen = lieferantDokumentProjektAnteilRepository.findByProjektId(projekt.getId());
            bestellungen = zuordnungen.stream()
                    .mapToDouble(z -> z.getBerechneterBetrag() != null ? z.getBerechneterBetrag().doubleValue() : 0d)
                    .sum();
        }

        return material + artikel + bestellungen;
    }

    public double berechneProjektKosten(Projekt projekt) {
        return berechneProjektArbeitskosten(projekt) + berechneProjektMaterialkosten(projekt);
    }

    public ProjektDokument holeDokument(Long dokumentID) {
        return this.dokumentRepository.findById(dokumentID)
                .orElseThrow(() -> new RuntimeException("Projektdokument konnte nicht gefunden werden!"));
    }

    /**
     * Setzt den Bezahlt-Haken eines offenen Postens. Fehler gehen als
     * {@link ResponseStatusException} mit deutscher Meldung an den Client (404 / 400);
     * ein Versionskonflikt am Projekt läuft unverändert zum RestExceptionHandler (409).
     */
    @Transactional
    public void setzeGeschaeftsdokumentBezahlt(Long dokumentID, boolean bezahlt) {
        ProjektDokument dokument = dokumentRepository.findById(dokumentID)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Diese Rechnung gibt es nicht mehr. Vielleicht wurde sie inzwischen gelöscht."));
        if (!(dokument instanceof ProjektGeschaeftsdokument geschaeftsdokument)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Dieses Dokument ist keine Rechnung und kann nicht als bezahlt markiert werden.");
        }
        // Stornierte Rechnungen gelten als erledigt; wieder öffnen würde sie erneut mahnen.
        if (!bezahlt && geschaeftsdokument.getDokumentid() != null
                && dokumentRepository.istStorniert(geschaeftsdokument.getDokumentid())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Diese Rechnung wurde storniert und bleibt deshalb erledigt.");
        }
        // Ob das Projekt damit bezahlt und beendet ist, entscheidet allein die
        // zentrale Regel in AusgangsGeschaeftsDokumentService – sonst laufen zwei
        // Regeln auseinander und das Projekt springt zwischen offen und beendet.
        ausgangsGeschaeftsDokumentService.setzeOffenenPostenBezahlt(geschaeftsdokument, bezahlt);
    }

    @Transactional
    public void loescheDatei(Long dokumentID) {
        ProjektDokument dokument = this.dokumentRepository.findById(dokumentID)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Dieses Dokument gibt es nicht mehr. Vielleicht wurde es inzwischen gelöscht."));
        Long projektId = dokument.getProjekt() != null ? dokument.getProjekt().getId() : null;
        try {
            Path dateipfad = this.dokumentenSpeicherplatz.resolve(dokument.getGespeicherterDateiname());
            Files.deleteIfExists(dateipfad);
        } catch (IOException e) {
            // Nur die ID nennen: Originaldateinamen enthalten oft Kunden- oder Personennamen (DSGVO, Log).
            throw new IllegalStateException("Datei zu Projektdokument " + dokumentID + " konnte nicht gelöscht werden.", e);
        }
        this.dokumentRepository.delete(dokument);
        if (projektId != null) {
            aktualisiereProjektFinanzstatus(projektId);
        }
    }

    @Transactional
    public void loescheAnfrageDatei(Long dokumentID) {
        AnfrageDokument dokument = this.anfrageDokumentRepository.findById(dokumentID)
                .orElseThrow(() -> new RuntimeException("Anfragesdokument konnte nicht gefunden werden!"));
        try {
            Path dateipfad = this.anfragenSpeicherplatz.resolve(dokument.getGespeicherterDateiname());
            if (!Files.deleteIfExists(dateipfad)) {
                Path hicadPfad = hicadSpeicherplatz().resolve(dokument.getGespeicherterDateiname());
                if (!Files.deleteIfExists(hicadPfad)) {
                    Path fallbackPfad = this.dokumentenSpeicherplatz.resolve(dokument.getGespeicherterDateiname());
                    Files.deleteIfExists(fallbackPfad);
                }
            }
        } catch (IOException e) {
            throw new RuntimeException("Fehler beim löschen der phyisischen Datei: " + dokument.getOriginalDateiname(),
                    e);
        }
        this.anfrageDokumentRepository.delete(dokument);
    }

    /**
     * Speichert ein Bild und gibt den relativen, über den {@code DateiController}
     * abrufbaren Web-Pfad zurück.
     *
     * @param datei Das hochgeladene Bild
     * @return Der relative Web-Pfad zum Bild, z.B. "/api/images/xyz.png"
     */
    public String speichereBild(MultipartFile datei) {
        String dateityp = datei.getContentType();
        if (dateityp == null || !ERLAUBTE_BILD_TYPEN.contains(dateityp)) {
            throw new RuntimeException("Ungültiger Dateityp! Nur JPEG, PNG, GIF und WebP sind erlaubt.");
        }
        String originalDateiname = Path.of(StringUtils.cleanPath(Objects.requireNonNull(datei.getOriginalFilename()))).getFileName().toString();
        String speichername = generiereEinzigartigenDateinamen(originalDateiname);
        Path zielPfad = resolveAndValidate(this.bilderSpeicherplatz, speichername);
        try {
            Files.copy(datei.getInputStream(), zielPfad, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new RuntimeException("Bild konnte nicht gespeichert werden.", e);
        }
        // Gib den vom Backend bereitgestellten Web-Pfad zurück
        return "/api/images/" + speichername;
    }

    /** Speichert ein Projekt-Notizbild im selben konfigurierten Ordner wie die Dateiauslieferung. */
    public String speichereProjektNotizBild(MultipartFile datei) {
        String dateityp = datei.getContentType();
        if (datei.isEmpty() || dateityp == null || !ERLAUBTE_BILD_TYPEN.contains(dateityp)) {
            throw new IllegalArgumentException("Bitte ein Bild als JPEG, PNG, GIF oder WebP auswählen.");
        }
        String originalDateiname = Path.of(Objects.requireNonNullElse(datei.getOriginalFilename(), "bild"))
                .getFileName().toString().replaceAll("[\\\\/:*?\"<>|]", "_");
        // Die erlaubte MIME-Klasse bestimmt die Endung, kein vom Client gelieferter HTML-/JS-Name.
        String endung = switch (dateityp) {
            case "image/jpeg" -> ".jpg";
            case "image/png" -> ".png";
            case "image/gif" -> ".gif";
            case "image/webp" -> ".webp";
            default -> throw new IllegalArgumentException("Ungültiger Bildtyp.");
        };
        String dateiname = generiereEinzigartigenDateinamen(originalDateiname + endung);
        Path ziel = resolveAndValidate(dokumentenSpeicherplatz, dateiname);
        try (var input = datei.getInputStream()) {
            Files.copy(input, ziel);
        } catch (IOException e) {
            throw new RuntimeException("Bild konnte nicht gespeichert werden.", e);
        }
        return dateiname;
    }

    /** Entfernt ein Notizbild ohne Abhängigkeit von einer ProjektDokument-ID. */
    public void loescheProjektNotizBild(String dateiname) {
        if (dateiname == null || dateiname.isBlank() || dateiname.contains("/") || dateiname.contains("\\")
                || dateiname.equals(".") || dateiname.equals("..")) {
            throw new IllegalArgumentException("Ungültiger Bildname.");
        }
        try {
            Files.deleteIfExists(resolveAndValidate(dokumentenSpeicherplatz, dateiname));
        } catch (IOException e) {
            throw new RuntimeException("Bild konnte nicht gelöscht werden.", e);
        }
    }

    /**
     * Kopiert ein Notiz-Bild aus dem Bilder-Speicherplatz in den Dokumenten-Speicherplatz
     * und vergibt einen frischen UUID-Dateinamen. Wird beim Transfer Anfrage→Projekt
     * verwendet, damit das Projekt-Notiz-Bild über {@code /api/dokumente/&lt;name&gt;}
     * (welches in {@code dokumentenSpeicherplatz} sucht) auffindbar bleibt.
     *
     * @param quellDateiname Dateiname im Bilder-Speicherplatz (UUID + Extension)
     * @return neuer Dateiname im Dokumenten-Speicherplatz
     */
    public String kopiereBildZuDokumenten(String quellDateiname) {
        Path quelle = resolveAndValidate(this.bilderSpeicherplatz, quellDateiname);
        if (!Files.exists(quelle)) {
            // Eigener Typ, damit Aufrufer "Datei fehlt schon" von echten Kopierfehlern trennen können
            throw new NotFoundException("Quelldatei für Notiz-Bild nicht gefunden: " + quellDateiname);
        }
        String neuerName = generiereEinzigartigenDateinamen(quellDateiname);
        Path ziel = resolveAndValidate(this.dokumentenSpeicherplatz, neuerName);
        try {
            Files.copy(quelle, ziel, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new RuntimeException("Notiz-Bild konnte nicht kopiert werden: " + quellDateiname, e);
        }
        return neuerName;
    }

    @Transactional
    public void loescheBild(String bildUrl) {
        try {
            String dateiname = Path.of(bildUrl).getFileName().toString();
            Path dateipfad = resolveAndValidate(this.bilderSpeicherplatz, dateiname);
            Files.deleteIfExists(dateipfad);
        } catch (IOException e) {
            throw new RuntimeException("Fehler beim löschen der phyisischen Datei:", e);
        }
    }

    /**
     * NEU: Lädt eine gespeicherte Bilddatei als Resource.
     *
     * @param dateiname Der einzigartige Name der Datei auf der Festplatte.
     * @return Die Datei als Resource-Objekt.
     */
    public Resource ladeBildAlsResource(String dateiname) {
        try {
            // 1) Zuerst im normalen Bilderordner nachsehen
            Path dateipfad = resolveAndValidate(bilderSpeicherplatz, dateiname);
            Resource resource = new UrlResource(dateipfad.toUri());
            if (resource.exists() && resource.isReadable()) {
                return resource;
            }
            // 2) Danach im Ordner für Schnittbilder prüfen
            Path altPfad = resolveAndValidate(schnittbilderSpeicherplatz, dateiname);
            Resource altRes = new UrlResource(altPfad.toUri());
            if (altRes.exists() && altRes.isReadable()) {
                return altRes;
            }
            throw new RuntimeException("Datei nicht gefunden oder nicht lesbar: " + dateiname);
        } catch (MalformedURLException e) {
            throw new RuntimeException("Fehler beim Lesen der Datei: " + dateiname, e);
        }
    }

    /**
     * Liest ausschließlich die zuvor freigegebene mobile Datei im zugehörigen
     * Speicher. Keine Originalnamen-Aliasse, HiCAD-Suche oder anderen Ordner.
     */
    public Resource ladeMobileDateiAlsResource(MobileObjectAccessService.FreigegebeneDatei datei) {
        Path basis = switch (datei.speicher()) {
            case PROJEKT -> dokumentenSpeicherplatz;
            case ANFRAGE -> anfragenSpeicherplatz;
            case BILD -> bilderSpeicherplatz;
        };
        String name = datei.dateiname();
        if (name == null || name.isBlank() || name.contains("/") || name.contains("\\")
                || name.equals(".") || name.equals("..")) {
            throw new NotFoundException("Datei nicht gefunden.");
        }
        Path pfad = basis.resolve(name).normalize();
        try {
            if (!pfad.startsWith(basis) || Files.isSymbolicLink(pfad)
                    || !Files.isRegularFile(pfad) || !Files.isReadable(pfad)
                    || !pfad.toRealPath().startsWith(basis.toRealPath())) {
                throw new NotFoundException("Datei nicht gefunden.");
            }
            return new UrlResource(pfad.toUri());
        } catch (IOException e) {
            throw new NotFoundException("Datei nicht gefunden.");
        }
    }

    public Resource ladeDokumentAlsResource(String dateiname) {
        try {
            // Try all storage locations in order
            Path[] searchPaths = {
                    resolveAndValidate(dokumentenSpeicherplatz, dateiname),
                    resolveAndValidate(anfragenSpeicherplatz, dateiname),
                    resolveAndValidate(hicadSpeicherplatz(), dateiname)
            };

            for (Path pfad : searchPaths) {
                if (Files.exists(pfad)) {
                    Resource resource = new UrlResource(pfad.toUri());
                    if (resource.exists() && resource.isReadable()) {
                        return resource;
                    }
                }
            }

            // If not found with exact name, try case-insensitive search in each directory
            for (Path basePath : new Path[] { dokumentenSpeicherplatz, anfragenSpeicherplatz, hicadSpeicherplatz() }) {
                try {
                    if (Files.exists(basePath) && Files.isDirectory(basePath)) {
                        // try-with-resources: Files.list haelt ein Verzeichnis-Handle offen,
                        // das unter Windows sonst bis zur GC belegt bleibt.
                        java.util.Optional<Path> found;
                        try (java.util.stream.Stream<Path> eintraege = Files.list(basePath)) {
                            found = eintraege
                                    .filter(p -> p.getFileName().toString().equalsIgnoreCase(dateiname))
                                    .findFirst();
                        }
                        if (found.isPresent()) {
                            Resource resource = new UrlResource(found.get().toUri());
                            if (resource.exists() && resource.isReadable()) {
                                return resource;
                            }
                        }
                    }
                } catch (IOException ignored) {
                    // Continue to next directory
                }
            }

            throw new RuntimeException("Datei nicht gefunden oder nicht lesbar: " + dateiname +
                    " (gesucht in: " + dokumentenSpeicherplatz + ", " + anfragenSpeicherplatz + ", "
                    + hicadSpeicherplatz() + ")");
        } catch (MalformedURLException e) {
            throw new RuntimeException("Fehler beim Lesen der Datei: " + dateiname, e);
        }
    }

    /**
     * Prueft, ob eine gespeicherte Datei physisch im HiCAD-Speicherpfad liegt.
     * 
     * @param dateiname gespeicherter Dateiname (UUID + Extension)
     * @return true, wenn die Datei unterhalb von hicadSpeicherplatz existiert
     */
    public boolean liegtInHicadSpeicher(String dateiname) {
        try {
            Path p = hicadSpeicherplatz().resolve(dateiname).normalize();
            return Files.exists(p);
        } catch (Exception ignored) {
            return false;
        }
    }

    public String holeNetzwerkPfad(String relativerPfad) {
        if (relativerPfad.contains("..")) {
            throw new ForbiddenException("Pfad außerhalb des freigegebenen Verzeichnisses");
        }
        String netzwerkUrl = hicadNetworkUrl();
        if (netzwerkUrl == null || !netzwerkUrl.startsWith("\\\\")) {
            throw new IllegalStateException("network-url muss UNC sein");
        }
        String cleaned = relativerPfad.replace("/", "\\");
        return netzwerkUrl.endsWith("\\") ? netzwerkUrl + cleaned : netzwerkUrl + "\\" + cleaned;
    }

    public String holeWindowsLaufwerkPfad(String relativerPfad) {
        if (relativerPfad == null || relativerPfad.contains("..")) {
            throw new ForbiddenException("Pfad ausserhalb des freigegebenen Verzeichnisses");
        }
        if (networkDriveLetter == null || networkDriveLetter.isBlank()) {
            return null;
        }
        String letter = networkDriveLetter.endsWith(":") ? networkDriveLetter : (networkDriveLetter + ":");
        String cleaned = relativerPfad.replace("/", "\\");
        return letter + "\\" + cleaned;
    }

    private boolean isAusgangsrechnungInvoiceId(String invoiceId) {
        if (invoiceId == null) {
            return false;
        }
        String normalized = invoiceId.trim();
        return AUSGANGSRECHNUNG_INVOICE_PATTERN.matcher(normalized).matches();
    }

    private String normalizeGeschaeftsdokumentart(String art) {
        if (art == null) {
            return "Rechnung";
        }
        String trimmed = art.trim();
        return trimmed.isEmpty() ? "Rechnung" : trimmed;
    }

    public static final Set<String> MAHNBARE_RECHNUNGSARTEN = Set.of(
            "rechnung",
            "teilrechnung",
            "abschlagsrechnung",
            "schlussrechnung"
    );

    public static boolean istMahnfaehigeRechnung(String art) {
        if (art == null) {
            return false;
        }
        return MAHNBARE_RECHNUNGSARTEN.contains(art.trim().toLowerCase(Locale.GERMAN));
    }

    private boolean istRechnung(String art) {
        return istMahnfaehigeRechnung(art);
    }

    private boolean istMahnung(String art) {
        return art != null && "mahnung".equalsIgnoreCase(art);
    }

    private Mahnstufe parseMahnstufe(String wert) {
        if (wert == null) {
            return null;
        }
        String normalized = wert.trim();
        if (normalized.isEmpty()) {
            return null;
        }
        try {
            return Mahnstufe.valueOf(normalized.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private String generiereEinzigartigenDateinamen(String dateiname) {
        String dateiendung = "";
        int findePunkt = dateiname.lastIndexOf(".");
        if (findePunkt > 0 && findePunkt < dateiname.length() - 1) {
            dateiendung = dateiname.substring(findePunkt);
        }
        return UUID.randomUUID() + dateiendung;
    }

    private void kopiereNachNetzwerkFreigabeFallsAbweichend(String gespeicherterDateiname,
            Path bereitsGespeichertPfad) {
        try {
            String netzwerkUrl = hicadNetworkUrl();
            if (netzwerkUrl == null || !netzwerkUrl.startsWith("\\\\")) {
                return; // keine UNC-Freigabe konfiguriert
            }
            if (!istWindows) {
                // Nur Windows versteht \\server\freigabe als Netzwerkpfad. Unter Linux (Docker)
                // waere es ein Ordner mit diesem Namen im Arbeitsverzeichnis - jede Datei landete
                // dort ein zweites Mal. Die Freigabe zeigt dort ohnehin auf den Datei-Ordner selbst.
                return;
            }
            Path netzBasis = Path.of(netzwerkUrl).toAbsolutePath().normalize();
            Path netzZiel = resolveAndValidate(netzBasis, gespeicherterDateiname);
            if (!bereitsGespeichertPfad.normalize().equals(netzZiel)) {
                // Erzeuge Zielordner und kopiere falls nicht identisch
                try {
                    Files.createDirectories(netzBasis);
                } catch (Exception ignored) {
                }
                try {
                    Files.copy(bereitsGespeichertPfad, netzZiel, StandardCopyOption.REPLACE_EXISTING);
                } catch (Exception ignored) {
                }
            }
        } catch (Exception ignored) {
            // Keine harten Fehler werfen – falls Netzpfad nicht erreichbar, bleibt Datei
            // lokal vorhanden
        }
    }

    public Dokument ladeDokumentMetadaten(String dateiname) {
        return dokumentRepository.findByGespeicherterDateinameIgnoreCase(dateiname)
                .map(d -> (Dokument) d)
                .or(() -> dokumentRepository.findByOriginalDateinameIgnoreCase(dateiname).map(d -> (Dokument) d))
                .or(() -> anfrageDokumentRepository.findByGespeicherterDateinameIgnoreCase(dateiname)
                        .map(d -> (Dokument) d))
                // Fallback: Mitarbeiter-Dokumente
                .or(() -> mitarbeiterDokumentRepository != null
                        ? mitarbeiterDokumentRepository.findByGespeicherterDateiname(dateiname).map(d -> (Dokument) d)
                        : java.util.Optional.empty())
                .orElseThrow(() -> new NotFoundException("Dokument nicht in der Datenbank gefunden: " + dateiname));
    }

}
