package org.example.kalkulationsprogramm.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegAufteilungsModus;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.BelegKiAnalyseStatus;
import org.example.kalkulationsprogramm.domain.BelegKostenstellenAnteil;
import org.example.kalkulationsprogramm.domain.BelegPosition;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MitarbeiterArt;
import org.example.kalkulationsprogramm.domain.Sachkonto;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.service.beleg.BelegListenZusatz;
import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.config.MobilePrincipal;
import org.example.kalkulationsprogramm.repository.AbteilungDokumentBerechtigungRepository;
import org.example.kalkulationsprogramm.repository.BelegKostenstellenAnteilRepository;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.repository.KostenstelleRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.repository.SachkontoRepository;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes;
import org.springframework.security.core.Authentication;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Kernservice für das Beleg-Modul.
 *
 * - Upload (Mobile + PC): speichert Datei, legt Beleg mit Status=NEU an,
 *   stößt asynchrone KI-Analyse an. KI darf das HTTP-Response NICHT blockieren.
 * - Update: Validierung am PC, korrigiert KI-Vorschläge.
 * - Kassenbuch: chronologische Liste der Bar-Bewegungen mit laufendem Saldo.
 * - Permission-Check: Mitarbeiter darf scannen/sehen, wenn er einer Abteilung
 *   angehört, die für LieferantDokumentTyp.BELEG entsprechend berechtigt ist
 *   (verwaltet unter Administration → Lieferanten-Dokumentenrechte).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BelegService {

    private static final String BELEG_TYP = LieferantDokumentTyp.BELEG.name();

    private final BelegRepository belegRepository;
    private final LieferantenRepository lieferantenRepository;
    private final MitarbeiterRepository mitarbeiterRepository;
    private final AnmeldeCodes anmeldeCodes;
    private final AbteilungDokumentBerechtigungRepository berechtigungRepository;
    private final SachkontoRepository sachkontoRepository;
    private final KostenstelleRepository kostenstelleRepository;
    private final BelegKiAnalyseService kiAnalyseService;
    private final BelegZuordnungService zuordnungService;
    private final LieferantDokumentRepository lieferantDokumentRepository;
    private final FrontendUserProfileRepository frontendUserProfileRepository;
    private final BelegSplitService belegSplitService;
    private final org.example.kalkulationsprogramm.repository.BelegPositionRepository belegPositionRepository;
    private final KasseSaldoService kasseSaldoService;
    private final BelegKostenstellenAnteilRepository belegKostenstellenAnteilRepository;
    private final BelegAuditService auditService;
    private final KassenbuchSchreibschutz schreibschutz;
    private final org.example.kalkulationsprogramm.repository.KassenbuchMonatsabschlussRepository monatsabschlussRepository;

    private final BelegVorschlagService vorschlagService;

    @Value("${upload.path:uploads}")
    private String uploadPath;

    /** Whitelist der akzeptierten Beleg-MIME-Types. Alles andere wird abgelehnt. */
    private static final Set<String> ERLAUBTE_MIME_TYPES = Set.of(
            "image/jpeg", "image/jpg", "image/png", "image/webp",
            "image/heic", "image/heif", "application/pdf");

    /** Whitelist der Dateiendungen. Defense-in-Depth zu MIME — Client darf nicht entscheiden. */
    private static final Set<String> ERLAUBTE_ENDUNGEN = Set.of(
            ".jpg", ".jpeg", ".png", ".webp", ".heic", ".heif", ".pdf");

    /** Max. Belegdateigröße. Globale multipart-max-file-size ist zu großzügig. */
    private static final long MAX_DATEI_BYTES = 25L * 1024 * 1024;

    // ===================== Permissions =====================

    public BelegDto.PermissionResponse getPermissions(Mitarbeiter mitarbeiter) {
        if (mitarbeiter == null || mitarbeiter.getAbteilungen() == null
                || mitarbeiter.getAbteilungen().isEmpty()) {
            return BelegDto.PermissionResponse.builder()
                    .darfScannen(false).darfSehen(false).build();
        }
        List<Long> abteilungIds = mitarbeiter.getAbteilungen().stream()
                .map(a -> a.getId()).toList();
        Set<String> sichtbar = Set.copyOf(berechtigungRepository.findSichtbareTypenByAbteilungIds(abteilungIds));
        Set<String> scanbar = Set.copyOf(berechtigungRepository.findScanbarTypenByAbteilungIds(abteilungIds));
        return BelegDto.PermissionResponse.builder()
                .darfSehen(sichtbar.contains(BELEG_TYP))
                .darfScannen(scanbar.contains(BELEG_TYP))
                .build();
    }

    public boolean darfScannen(Mitarbeiter mitarbeiter) {
        return getPermissions(mitarbeiter).isDarfScannen();
    }

    public boolean darfSehen(Mitarbeiter mitarbeiter) {
        return getPermissions(mitarbeiter).isDarfSehen();
    }

    // ===================== Upload =====================

    /**
     * Nimmt eine Datei vom Scanner entgegen, speichert sie und legt einen Beleg
     * mit Status=NEU an. Stößt anschließend die asynchrone KI-Analyse an.
     *
     * Der Aufrufer (Mobile/PC) blockiert nicht auf der KI — sobald die Antwort
     * mit der Beleg-ID zurückkommt, ist der Scanner wieder bereit für den
     * nächsten Beleg.
     */
    @Transactional
    public Beleg uploadBeleg(MultipartFile datei, Mitarbeiter uploader) throws IOException {
        return uploadBeleg(datei, null, BelegAufteilungsModus.VOLLSTAENDIG, uploader);
    }

    /** Backwards-Compat-Overload: ohne expliziten Modus -> VOLLSTAENDIG. */
    @Transactional
    public Beleg uploadBeleg(MultipartFile datei, Long lieferantId, Mitarbeiter uploader) throws IOException {
        return uploadBeleg(datei, lieferantId, BelegAufteilungsModus.VOLLSTAENDIG, uploader);
    }

    /**
     * Wie {@link #uploadBeleg(MultipartFile, Mitarbeiter)}, aber mit optionaler
     * Lieferanten-Vorauswahl vom Mobile-Scanner. Wenn der Scanner einen
     * Lieferanten setzt, wird er sofort am Beleg gespeichert; die KI sieht das
     * als "schon zugeordnet" und versucht nicht mehr per Namens-Match. Ist die
     * KI-Klassifikation spaeter RECHNUNG/GUTSCHRIFT, wird automatisch ein
     * LieferantGeschaeftsdokument angelegt (siehe BelegKiAnalyseService).
     */
    @Transactional
    public Beleg uploadBeleg(MultipartFile datei, Long lieferantId,
                             BelegAufteilungsModus aufteilungsModus,
                             Mitarbeiter uploader) throws IOException {
        if (datei == null || datei.isEmpty()) {
            throw new IllegalArgumentException("Datei fehlt");
        }
        if (datei.getSize() > MAX_DATEI_BYTES) {
            throw new IllegalArgumentException("Datei zu groß (max. 25 MB)");
        }

        String originalFilename = StringUtils.cleanPath(
                Objects.requireNonNullElse(datei.getOriginalFilename(), "beleg"));
        // Pfad-Traversal blocken: Namen mit "..", "/" oder "\" werden abgelehnt
        if (originalFilename.contains("..") || originalFilename.contains("/")
                || originalFilename.contains("\\")) {
            throw new IllegalArgumentException("Ungueltiger Dateiname");
        }

        // MIME + Extension müssen beide auf der Whitelist stehen.
        // SVG würde z.B. als image/* durchrutschen, ist hier aber nicht in
        // ERLAUBTE_MIME_TYPES — Schutz vor Stored-XSS via Beleg-Vorschau.
        String mimeType = datei.getContentType() != null
                ? datei.getContentType().toLowerCase(Locale.ROOT) : "";
        if (!ERLAUBTE_MIME_TYPES.contains(mimeType)) {
            throw new IllegalArgumentException(
                    "Dateityp nicht erlaubt. Erlaubt sind: JPG, PNG, WEBP, HEIC, PDF");
        }
        String lower = originalFilename.toLowerCase(Locale.ROOT);
        int dot = lower.lastIndexOf('.');
        String endung = dot >= 0 ? lower.substring(dot) : "";
        if (!ERLAUBTE_ENDUNGEN.contains(endung)) {
            throw new IllegalArgumentException(
                    "Dateiendung nicht erlaubt. Erlaubt sind: " + String.join(", ", ERLAUBTE_ENDUNGEN));
        }

        String storedFilename = UUID.randomUUID() + "_" + originalFilename;
        Path belegDir = Path.of(uploadPath, "belege");
        Files.createDirectories(belegDir);
        Path target = belegDir.resolve(storedFilename);
        datei.transferTo(target);

        Beleg beleg = new Beleg();
        // Fingerabdruck der Datei direkt nach dem Speichern. Damit ist im
        // Steuerberater-Paket nachweisbar, dass das Bild im Ordner genau das
        // ist, das der Buchhalter geprueft hat -- ein spaeter ausgetauschtes
        // Foto faellt beim Abgleich sofort auf.
        beleg.setDateiHash(berechneDateiHash(target));
        beleg.setStatus(BelegStatus.NEU);
        beleg.setKiAnalyseStatus(BelegKiAnalyseStatus.PENDING);
        beleg.setBelegKategorie(BelegKategorie.UNZUGEORDNET);
        beleg.setAufteilungsModus(aufteilungsModus != null
                ? aufteilungsModus : BelegAufteilungsModus.VOLLSTAENDIG);
        beleg.setOriginalDateiname(originalFilename);
        beleg.setGespeicherterDateiname(storedFilename);
        beleg.setMimeType(mimeType);
        beleg.setUploadDatum(LocalDateTime.now());
        beleg.setUploadedBy(uploader);

        // Optional vom Mobile-Scanner vorausgewaehlten Lieferant zuordnen.
        // findById gibt Optional<> — ungueltige ID wird ignoriert (kein Hard-Fail,
        // damit ein veralteter Mobile-Client den Upload nicht zerstoert).
        if (lieferantId != null) {
            lieferantenRepository.findById(lieferantId).ifPresent(beleg::setLieferant);
        }

        beleg = belegRepository.save(beleg);
        auditService.protokolliereErfassung(beleg, uploader, null);

        // Async-Start NACH Transaktions-Commit. Sonst würde der Async-Thread
        // den frisch persistierten Beleg in seiner eigenen Transaktion noch
        // nicht sehen und mit "Beleg null" abbrechen.
        final Long belegId = beleg.getId();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    try {
                        kiAnalyseService.analysiereBelegAsync(belegId);
                    } catch (Exception e) {
                        log.warn("KI-Analyse fuer Beleg {} konnte nicht angestossen werden: {}",
                                belegId, e.getMessage());
                    }
                }
            });
        } else {
            // Falls keine Transaktion aktiv ist (Tests etc.) — direkter Aufruf reicht.
            try {
                kiAnalyseService.analysiereBelegAsync(belegId);
            } catch (Exception e) {
                log.warn("KI-Analyse fuer Beleg {} konnte nicht angestossen werden: {}",
                        belegId, e.getMessage());
            }
        }

        return beleg;
    }

    // ===================== Read =====================

    /**
     * Mobile-Sicht auf die zuletzt vom Aufrufer hochgeladenen Belege.
     * Bewusst auf den Aufrufer eingeschraenkt (anders als die PC-Liste in
     * {@link org.example.kalkulationsprogramm.service.beleg.BelegListe}),
     * weil das Handy nur den Wiederfindungs-Use-Case bedient: "ich habe gerade
     * etwas gescannt, ist es angekommen". Der Buchhalter sieht am PC die volle
     * Firmen-Liste.
     */
    @Transactional(readOnly = true)
    public List<BelegDto.Response> listBelegeFuerMobile(Mitarbeiter uploader) {
        if (uploader == null) {
            return List.of();
        }
        return belegRepository.findTop20ByUploadedByOrderByUploadDatumDesc(uploader)
                .stream()
                .map(b -> toDto(b, false))
                .toList();
    }

    @Transactional(readOnly = true)
    public BelegDto.Response getBeleg(Long id) {
        Beleg beleg = getRawBeleg(id);
        return beleg == null ? null : toDto(beleg, true);
    }

    @Transactional(readOnly = true)
    public Beleg getRawBeleg(Long id) {
        Beleg beleg = belegRepository.findById(id).orElse(null);
        assertMobileOwnership(beleg);
        return beleg;
    }

    /** Mobile zeigt wie die bestehende Scan-Liste ausschließlich eigene Uploads. */
    private void assertMobileOwnership(Beleg beleg) {
        MobilePrincipal mobile = MobilePrincipal.current();
        if (mobile != null && (beleg == null || beleg.getUploadedBy() == null
                || !Objects.equals(mobile.mitarbeiterId(), beleg.getUploadedBy().getId()))) {
            // Fremde, nicht zugeordnete und fehlende Belege sind nicht unterscheidbar.
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Beleg nicht gefunden");
        }
    }

    public Path getBelegDatei(Beleg beleg) {
        return Path.of(uploadPath, "belege", beleg.getGespeicherterDateiname());
    }

    // ===================== Update / Validierung =====================

    @Transactional
    public BelegDto.Response updateBeleg(Long id, BelegDto.UpdateRequest req, Mitarbeiter validierer) {
        Beleg beleg = belegRepository.findById(id).orElse(null);
        if (beleg == null) {
            return null;
        }

        if (req.getZahlungsstatus() != null
                && !Set.of("BEZAHLT", "OFFEN").contains(req.getZahlungsstatus())) {
            throw new IllegalArgumentException("Zahlungsstatus muss BEZAHLT oder OFFEN sein.");
        }

        // Festgeschriebene Belege sind in ihrem Kern unveraenderlich. Was der
        // Aufrufer trotzdem daran drehen wollte, wird hier abgewiesen --
        // bevor irgendein Feld angefasst ist.
        if (beleg.istFestgeschrieben()) {
            assertNurKontierungGeaendert(beleg, req);
        }
        // Ein noch offener Beleg darf nicht in einen abgeschlossenen Monat
        // umdatiert werden. Sonst faellt er zwischen die Stuehle: Der Abschluss
        // dieses Monats ist durch, der naechste Abschluss beginnt erst danach --
        // der Beleg wuerde also nie festgeschrieben, nie nummeriert und bliebe
        // dauerhaft frei aenderbar, ohne dass es irgendwo auffiele.
        if (req.getBelegDatum() != null && !req.getBelegDatum().equals(beleg.getBelegDatum())) {
            schreibschutz.assertMonatOffen(req.getBelegDatum());
        }

        // Snapshot fuer die Kasse-Mindestbestand-Pruefung am Ende. Ohne diese
        // Werte koennten wir nicht zwischen "Erstvalidierung" und "Update an
        // bereits validiertem Beleg" unterscheiden.
        BelegStatus alterStatus = beleg.getStatus();
        BelegKategorie alteKategorie = beleg.getBelegKategorie();
        BigDecimal alterBrutto = beleg.getBetragBrutto();
        // Zweiter Snapshot, diesmal fuers Protokoll: daraus wird der Text
        // "Betrag 12,00 -> 15,00", der spaeter im Beleg-Verlauf steht.
        List<String> aenderungen = new ArrayList<>();

        if (req.getBelegKategorie() != null) {
            try {
                BelegKategorie neu = BelegKategorie.valueOf(req.getBelegKategorie());
                merke(aenderungen, "Art der Buchung", beleg.getBelegKategorie(), neu);
                beleg.setBelegKategorie(neu);
            } catch (IllegalArgumentException ignored) {
                // ungueltige Kategorie -> Feld unveraendert lassen
            }
        }
        if (req.getAufteilungsModus() != null) {
            try {
                BelegAufteilungsModus neu = BelegAufteilungsModus.valueOf(req.getAufteilungsModus());
                BelegAufteilungsModus alt = beleg.getAufteilungsModus();
                merke(aenderungen, "Aufteilung Firma/Privat", alt, neu);
                beleg.setAufteilungsModus(neu);
                // Bei Wechsel werden Firma-Summen via SplitService neu berechnet
                // (bei VOLLSTAENDIG -> Felder werden geleert).
                if (alt != neu) {
                    belegSplitService.recomputeFirmaSummen(beleg);
                }
            } catch (IllegalArgumentException ignored) {
                // ungueltiger Modus -> unveraendert lassen
            }
        }
        if (req.getStatus() != null) {
            try {
                BelegStatus neuerStatus = BelegStatus.valueOf(req.getStatus());
                boolean wechselAufValidiert = beleg.getStatus() != BelegStatus.VALIDIERT
                        && neuerStatus == BelegStatus.VALIDIERT;
                merke(aenderungen, "Status", beleg.getStatus(), neuerStatus);
                beleg.setStatus(neuerStatus);
                if (wechselAufValidiert) {
                    beleg.setValidiertAm(LocalDateTime.now());
                    beleg.setValidiertVon(validierer);
                }
            } catch (IllegalArgumentException ignored) {
            }
        }
        if (req.getBelegDatum() != null) {
            merke(aenderungen, "Datum", beleg.getBelegDatum(), req.getBelegDatum());
            beleg.setBelegDatum(req.getBelegDatum());
        }
        if (req.getBelegNummer() != null) {
            merke(aenderungen, "Belegnummer", beleg.getBelegNummer(), req.getBelegNummer());
            beleg.setBelegNummer(req.getBelegNummer());
        }
        if (req.getBeschreibung() != null) {
            merke(aenderungen, "Verwendungszweck", beleg.getBeschreibung(), req.getBeschreibung());
            beleg.setBeschreibung(req.getBeschreibung());
        }
        if (req.getBetragNetto() != null) {
            merke(aenderungen, "Netto", beleg.getBetragNetto(), req.getBetragNetto());
            beleg.setBetragNetto(req.getBetragNetto());
        }
        if (req.getBetragBrutto() != null) {
            merke(aenderungen, "Brutto", beleg.getBetragBrutto(), req.getBetragBrutto());
            beleg.setBetragBrutto(req.getBetragBrutto());
        }
        if (req.getMwstSatz() != null) {
            merke(aenderungen, "MwSt-Satz", beleg.getMwstSatz(), req.getMwstSatz());
            beleg.setMwstSatz(req.getMwstSatz());
        }
        if (req.getZahlungsart() != null) {
            merke(aenderungen, "Zahlungsart", beleg.getZahlungsart(), req.getZahlungsart());
            beleg.setZahlungsart(req.getZahlungsart());
        }
        // Die Entscheidung im Pruef-Dialog ist massgeblich und ueberschreibt,
        // was KI oder Lieferanten-Vorauskasse vorher gesetzt haben.
        if (req.getZahlungsstatus() != null) {
            lieferantDokumentRepository.findByBelegId(id)
                    .map(d -> d.getGeschaeftsdaten())
                    .ifPresent(rechnung -> {
                        boolean bezahlt = "BEZAHLT".equals(req.getZahlungsstatus());
                        LocalDate bezahltAm = bezahlt
                                ? (req.getBezahltAm() != null ? req.getBezahltAm() : LocalDate.now())
                                : null;
                        merke(aenderungen, "Bezahlt", rechnung.getBezahlt(), bezahlt);
                        merke(aenderungen, "Bezahlt am", rechnung.getBezahltAm(), bezahltAm);
                        // Haken raus setzt auch den Hinweis "bereits gezahlt" (KI/Vorauskasse)
                        // zurueck, Haken rein laesst ihn stehen (setzeBezahltVonHand).
                        if (!bezahlt) {
                            merke(aenderungen, "Bereits gezahlt (KI)", rechnung.getBereitsGezahlt(), false);
                        }
                        rechnung.setzeBezahltVonHand(bezahlt);
                        rechnung.setBezahltAm(bezahltAm);
                        // Beide Entitaeten sind in dieser Transaktion verwaltet;
                        // JPA schreibt auch die Geschaeftsdaten beim Commit.
                    });
        }
        if (req.getNotiz() != null) {
            merke(aenderungen, "Notiz", beleg.getNotiz(), req.getNotiz());
            beleg.setNotiz(req.getNotiz());
        }

        if (req.getLieferantId() != null) {
            Lieferanten l = lieferantenRepository.findById(req.getLieferantId()).orElse(null);
            merke(aenderungen, "Lieferant",
                    beleg.getLieferant() != null ? beleg.getLieferant().getId() : null,
                    l != null ? l.getId() : null);
            beleg.setLieferant(l);
            // Lieferant erst hier gesetzt? Dann entsteht jetzt das Lieferanten-Dokument
            // (Rechnung, Gutschrift, Lieferschein) und findet seine Bestellung. Erst nach
            // dem Speichern und in eigener Transaktion – ein Fehler dort macht das
            // Speichern im Prüf-Dialog nicht rückgängig. Doppelt angelegt wird nichts.
            if (l != null && beleg.getDokumentTyp() != null
                    && BelegZuordnungService.SCANNER_TYPEN.contains(beleg.getDokumentTyp())) {
                zuordnungService.uebernehmeScannerBelegNachCommit(beleg.getId());
            }
        }
        if (req.getSachkontoId() != null) {
            Sachkonto sk = sachkontoRepository.findById(req.getSachkontoId()).orElse(null);
            merke(aenderungen, "Sachkonto",
                    beleg.getSachkonto() != null ? beleg.getSachkonto().getNummer() : null,
                    sk != null ? sk.getNummer() : null);
            beleg.setSachkonto(sk);
        }
        // Kostenstelle: 0 oder negativ wird als "abwaehlen" interpretiert,
        // ungueltige ID setzt zurueck — sonst Standard-Lookup.
        if (req.getKostenstelleId() != null) {
            String vorher = beleg.getKostenstelle() != null ? beleg.getKostenstelle().getBezeichnung() : null;
            if (req.getKostenstelleId() <= 0L) {
                beleg.setKostenstelle(null);
                merke(aenderungen, "Kostenstelle", vorher, null);
            } else {
                Kostenstelle ks = kostenstelleRepository.findById(req.getKostenstelleId()).orElse(null);
                merke(aenderungen, "Kostenstelle", vorher, ks != null ? ks.getBezeichnung() : null);
                beleg.setKostenstelle(ks);
            }
        }
        if (!beleg.istKostenrelevant()
                && ((req.getKostenstelleId() != null && req.getKostenstelleId() > 0)
                || (req.getKostenstellenSplits() != null && !req.getKostenstellenSplits().isEmpty()))) {
            throw new IllegalArgumentException("Dieser Kassenvorgang kann keiner Kostenstelle zugeordnet werden");
        }

        // Kasse-Mindestbestand-Pruefung: nur wenn der Beleg nach dem Update
        // VALIDIERT ist UND eine Bar-Kategorie hat. Wir vergleichen den
        // projizierten Saldo gegen den konfigurierten Mindestbestand.
        assertKasseNichtUnterMindestbestand(alterStatus, alteKategorie, alterBrutto, beleg);

        belegRepository.save(beleg);

        // Kostenstellen-Splits (#60): nur verarbeiten, wenn das Feld explizit
        // gesendet wurde. null = Liste unveraendert lassen (Frontend hat das
        // Modul nicht geoeffnet). Leere Liste = alle Splits loeschen.
        if (req.getKostenstellenSplits() != null) {
            persistiereSplits(beleg, req.getKostenstellenSplits(), validierer);
            aenderungen.add("Kostenstellen-Aufteilung neu gesetzt");
        }

        // Protokoll: das Pruefen ist der buchhalterisch bedeutsame Schritt und
        // bekommt deshalb einen eigenen Eintrag. Reine Feldaenderungen landen
        // als GEAENDERT im Verlauf -- ein Update, das nichts veraendert hat,
        // erzeugt bewusst keinen Eintrag, sonst waere das Protokoll voller
        // Rauschen und der Pruefer findet die echten Aenderungen nicht mehr.
        boolean wurdeGeprueft = alterStatus != BelegStatus.VALIDIERT
                && beleg.getStatus() == BelegStatus.VALIDIERT;
        if (!aenderungen.isEmpty()) {
            auditService.protokolliereAenderung(beleg, validierer,
                    String.join("; ", aenderungen), null);
        }
        if (wurdeGeprueft) {
            auditService.protokolliereValidierung(beleg, validierer, null);
        }

        return toDto(beleg);
    }

    /**
     * Felder, die nach der Festschreibung gesperrt sind: alles, was im
     * Kassenbuch steht. Wer daran etwas aendern will, storniert und bucht neu.
     *
     * <p>Bewusst nicht gesperrt sind Sachkonto, Kostenstelle, Lieferant und
     * Notiz. Das ist die Kontierung -- welcher Schublade die Ausgabe
     * buchhalterisch zugeordnet wird. Sie aendert weder Betrag noch Bestand
     * der Kasse, wird protokolliert und muss auch nach dem Abschluss noch
     * korrigierbar bleiben, sonst kostet jeder Kontierungsfehler des
     * Steuerberaters zwei zusaetzliche Zeilen im Kassenbuch.</p>
     */
    private void assertNurKontierungGeaendert(Beleg beleg, BelegDto.UpdateRequest req) {
        List<String> gesperrt = new ArrayList<>();

        if (req.getBelegDatum() != null && !req.getBelegDatum().equals(beleg.getBelegDatum())) {
            gesperrt.add("Datum");
        }
        if (betragWeichtAb(req.getBetragBrutto(), beleg.getBetragBrutto())) {
            gesperrt.add("Brutto-Betrag");
        }
        if (betragWeichtAb(req.getBetragNetto(), beleg.getBetragNetto())) {
            gesperrt.add("Netto-Betrag");
        }
        if (betragWeichtAb(req.getMwstSatz(), beleg.getMwstSatz())) {
            gesperrt.add("MwSt-Satz");
        }
        if (req.getBelegKategorie() != null
                && !req.getBelegKategorie().equals(
                        beleg.getBelegKategorie() != null ? beleg.getBelegKategorie().name() : null)) {
            gesperrt.add("Art der Buchung");
        }
        if (req.getZahlungsart() != null && !req.getZahlungsart().equals(beleg.getZahlungsart())) {
            gesperrt.add("Zahlungsart");
        }
        if (req.getBeschreibung() != null && !req.getBeschreibung().equals(beleg.getBeschreibung())) {
            gesperrt.add("Verwendungszweck");
        }
        if (req.getBelegNummer() != null && !req.getBelegNummer().equals(beleg.getBelegNummer())) {
            gesperrt.add("Belegnummer");
        }
        if (req.getAufteilungsModus() != null
                && !req.getAufteilungsModus().equals(
                        beleg.getAufteilungsModus() != null ? beleg.getAufteilungsModus().name() : null)) {
            gesperrt.add("Aufteilung Firma/Privat");
        }
        if (req.getStatus() != null
                && !req.getStatus().equals(beleg.getStatus() != null ? beleg.getStatus().name() : null)) {
            gesperrt.add("Status");
        }

        if (!gesperrt.isEmpty()) {
            throw new KassenbuchGesperrtException(
                    "Dieser Beleg ist festgeschrieben – "
                            + String.join(", ", gesperrt) + " kann nicht mehr geändert werden.",
                    "Storniere den Beleg und buche ihn richtig neu. "
                            + "Die alte Buchung bleibt dabei sichtbar stehen – so verlangt es das Finanzamt.");
        }
    }

    /** true, wenn ein Wert gesendet wurde und er sich vom gespeicherten unterscheidet. */
    private static boolean betragWeichtAb(BigDecimal neu, BigDecimal alt) {
        if (neu == null) return false;
        return alt == null || neu.compareTo(alt) != 0;
    }

    /** Haengt "Feld: alt -> neu" ans Protokoll, wenn sich wirklich etwas geaendert hat. */
    private static void merke(List<String> ziel, String feld, Object alt, Object neu) {
        boolean gleich = (alt instanceof BigDecimal a && neu instanceof BigDecimal n)
                ? a.compareTo(n) == 0
                : Objects.equals(alt, neu);
        if (gleich) return;
        ziel.add(feld + ": " + darstellen(alt) + " → " + darstellen(neu));
    }

    private static String darstellen(Object o) {
        if (o == null) return "leer";
        String s = o.toString();
        return s.length() > 60 ? s.substring(0, 60) + "…" : s;
    }

    /**
     * Loescht alle bestehenden Splits des Belegs und legt die uebergebenen neu
     * an. Validiert: Summe der Prozent-Werte &le; 100, jeder Eintrag hat
     * entweder Prozent ODER absoluten Betrag (nicht beides, nicht keines).
     * Setzt {@code berechneterBetrag} ueber {@link BelegKostenstellenAnteil#berechneAnteil}.
     */
    private void persistiereSplits(Beleg beleg, List<BelegDto.KostenstellenSplitDto> splits,
                                   Mitarbeiter validierer) {
        int prozentSumme = 0;
        BigDecimal betragSumme = BigDecimal.ZERO;
        for (BelegDto.KostenstellenSplitDto s : splits) {
            if (s.getKostenstelleId() == null) {
                throw new IllegalArgumentException("Kostenstelle pro Split-Eintrag ist Pflicht");
            }
            boolean hatProzent = s.getProzent() != null;
            boolean hatAbsolut = s.getAbsoluterBetrag() != null;
            if (hatProzent == hatAbsolut) {
                throw new IllegalArgumentException(
                        "Pro Split-Eintrag genau eines von prozent ODER absoluterBetrag setzen");
            }
            if (hatProzent) {
                if (s.getProzent() < 0 || s.getProzent() > 100) {
                    throw new IllegalArgumentException("Prozent muss zwischen 0 und 100 liegen");
                }
                prozentSumme += s.getProzent();
            }
            if (hatAbsolut) {
                betragSumme = betragSumme.add(s.getAbsoluterBetrag());
            }
            if (s.getBeschreibung() != null && s.getBeschreibung().length() > 255) {
                throw new IllegalArgumentException("Split-Beschreibung zu lang (max. 255 Zeichen)");
            }
        }
        if (prozentSumme > 100) {
            throw new IllegalArgumentException(
                    "Summe der Prozent-Anteile darf 100% nicht ueberschreiten (aktuell " + prozentSumme + "%)");
        }
        // Obergrenze fuer absolute Betraege -- wie im Handy-Pfad
        // (BestellungsUebersichtController). Bezugsgroesse ist der Buchungsbetrag:
        // bei einem Mischbon also nur der Firmenanteil, nicht der volle Bon.
        BigDecimal obergrenze = beleg.getBuchungsbetragNetto();
        if (obergrenze != null && betragSumme.compareTo(obergrenze) > 0) {
            throw new IllegalArgumentException(
                    "Summe der Betraege (" + betragSumme + ") darf den zu buchenden Belegbetrag ("
                            + obergrenze + ") nicht ueberschreiten");
        }

        belegKostenstellenAnteilRepository.deleteByBelegId(beleg.getId());

        // zugeordnetVon ist optional — bei manueller Split-Bearbeitung am PC
        // haben wir keinen direkten FrontendUserProfile-Lookup pro Mitarbeiter
        // (Repository unterstuetzt das aktuell nicht und wuerde Audit-Pfad ohne
        // Mehrwert verkomplizieren). validiertVon am Beleg selbst genuegt fuer
        // die Nachvollziehbarkeit.
        FrontendUserProfile profil = null;
        int defaultStartJahr = beleg.getBelegDatum() != null
                ? beleg.getBelegDatum().getYear()
                : LocalDate.now().getYear();

        for (BelegDto.KostenstellenSplitDto s : splits) {
            Kostenstelle ks = kostenstelleRepository.findById(s.getKostenstelleId()).orElse(null);
            if (ks == null) {
                throw new IllegalArgumentException(
                        "Kostenstelle " + s.getKostenstelleId() + " existiert nicht");
            }
            BelegKostenstellenAnteil anteil = new BelegKostenstellenAnteil();
            anteil.setBeleg(beleg);
            anteil.setKostenstelle(ks);
            anteil.setProzent(s.getProzent());
            anteil.setAbsoluterBetrag(s.getAbsoluterBetrag());
            anteil.setBeschreibung(s.getBeschreibung());
            int streckung = (s.getStreckungJahre() != null && s.getStreckungJahre() > 0)
                    ? s.getStreckungJahre() : 1;
            anteil.setStreckungJahre(streckung);
            // streckungStartJahr immer setzen, sonst zaehlt isStreckungAktivFuerJahr
            // den Anteil in JEDEM Jahr (Bug bei null + streckungJahre<=1).
            anteil.setStreckungStartJahr(
                    s.getStreckungStartJahr() != null ? s.getStreckungStartJahr() : defaultStartJahr);
            anteil.setZugeordnetVon(profil);
            // Buchungsbetrag statt Originalbetrag: bei einem Mischbon wird nur
            // der Firmenanteil auf Kostenstellen verteilt, nicht der private.
            // Der Handy-Pfad (BestellungsUebersichtController) macht das schon
            // so -- hier lief es bisher auf den vollen Belegbetrag.
            anteil.berechneAnteil(beleg.getBuchungsbetragNetto(), beleg.getBuchungsbetragBrutto());
            belegKostenstellenAnteilRepository.save(anteil);
        }
    }

    /**
     * Wrapper fuer den Mobile-Endpoint: nimmt die Checkbox-Auswahl entgegen
     * und gibt direkt das aktualisierte Beleg-DTO inklusive frisch berechneter
     * Firma-Summen zurueck.
     */
    @Transactional
    public BelegDto.Response setzePositionsAuswahl(Long belegId, List<Long> firmaPositionIds) {
        if (MobilePrincipal.current() != null) {
            // Vor jeder Änderung prüfen; der Desktop behält seine Abteilungsrechte.
            getRawBeleg(belegId);
        }
        java.util.Set<Long> ids = firmaPositionIds == null
                ? java.util.Set.of()
                : java.util.Set.copyOf(firmaPositionIds);
        Beleg beleg = belegSplitService.aktualisiereAuswahl(belegId, ids);
        return toDto(beleg);
    }

    /**
     * Verwirft einen Beleg (Schrott, Duplikat, Fehlscan).
     *
     * <p>Nur solange der Monat offen ist. Ein festgeschriebener Beleg steht im
     * Kassenbuch und kann nicht mehr verschwinden -- dort gibt es nur den Weg
     * ueber eine Gegenbuchung, damit die urspruengliche Zeile sichtbar bleibt.</p>
     *
     * <p>Die Datei bleibt in jedem Fall liegen; verworfen wird nur der Status.
     * Ein Steuerpruefer darf auch sehen, was aussortiert wurde.</p>
     *
     * @param grund Pflicht -- ohne Begruendung waere spaeter nicht mehr
     *              nachvollziehbar, warum ein Betrag aus dem Kassenbuch
     *              verschwunden ist.
     */
    @Transactional
    public boolean deleteBeleg(Long id, String grund, Mitarbeiter bearbeiter) {
        Beleg beleg = belegRepository.findById(id).orElse(null);
        if (beleg == null) {
            return false;
        }
        if (beleg.istFestgeschrieben()) {
            throw new KassenbuchGesperrtException(
                    "Dieser Beleg ist festgeschrieben und kann nicht mehr verworfen werden.",
                    "Storniere ihn stattdessen – die Buchung bleibt dann sichtbar, "
                            + "wird aber durch eine Gegenbuchung aufgehoben.");
        }
        if (beleg.getStatus() == BelegStatus.VERWORFEN) {
            return true; // schon verworfen -- kein zweiter Protokolleintrag noetig
        }
        String begruendung = (grund == null || grund.isBlank())
                ? "Beleg verworfen (keine Begründung angegeben)"
                : grund.trim();
        if (begruendung.length() > 500) {
            throw new IllegalArgumentException("Begründung zu lang (max. 500 Zeichen)");
        }

        beleg.setStatus(BelegStatus.VERWORFEN);
        belegRepository.save(beleg);
        auditService.protokolliereVerwerfen(beleg, bearbeiter, begruendung, null);
        return true;
    }

    // ===================== Umbuchung (ohne Beleg-Datei) =====================

    /**
     * Legt eine belegfreie Buchhaltungs-Bewegung an (Privatentnahme, Privat->Firma,
     * Kasse->Bank etc.). Wird vom PC ueber POST /api/buchhaltung/umbuchungen
     * erfasst; Mobile-Clients verwenden weiterhin nur den Datei-Upload.
     *
     * Der erzeugte Beleg ist sofort VALIDIERT (es gibt nichts mehr zu pruefen),
     * mit ist_umbuchung=true markiert und ohne Datei. Der Service blockt
     * unzulaessige Kategorien (UNZUGEORDNET, SONSTIGER_BELEG) — Umbuchungen
     * gehoeren in eine Kassen-/Bankkategorie, sonst landen sie nicht im Kassenbuch.
     */
    @Transactional
    public Beleg createUmbuchung(BelegDto.UmbuchungCreateRequest req, Mitarbeiter ersteller) {
        if (req == null) {
            throw new IllegalArgumentException("Anfrage fehlt");
        }
        if (req.getBelegKategorie() == null || req.getBelegKategorie().isBlank()) {
            throw new IllegalArgumentException("Kategorie fehlt");
        }
        BelegKategorie kategorie;
        try {
            kategorie = BelegKategorie.valueOf(req.getBelegKategorie());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Ungueltige Kategorie");
        }
        // Umbuchungen nur fuer Kassen-/Bank-Kategorien. UNZUGEORDNET und
        // SONSTIGER_BELEG waeren sonst Geisterbuchungen ohne Wirkung im
        // Kassenbuch / der Auswertung.
        if (kategorie == BelegKategorie.UNZUGEORDNET || kategorie == BelegKategorie.SONSTIGER_BELEG) {
            throw new IllegalArgumentException(
                    "Umbuchungen muessen einer Kassen-, Bank- oder Privat-Kategorie zugeordnet sein");
        }
        if (req.getBetragBrutto() == null || req.getBetragBrutto().signum() <= 0) {
            throw new IllegalArgumentException("Betrag fehlt oder ist nicht positiv");
        }
        if (req.getBelegDatum() == null) {
            throw new IllegalArgumentException("Datum fehlt");
        }
        // Sanity: 10.000-Zeichen-Limit auf Freitextfelder (TESTING_SECURITY 4)
        if (req.getBeschreibung() != null && req.getBeschreibung().length() > 500) {
            throw new IllegalArgumentException("Beschreibung zu lang (max. 500 Zeichen)");
        }
        if (req.getNotiz() != null && req.getNotiz().length() > 1000) {
            throw new IllegalArgumentException("Notiz zu lang (max. 1000 Zeichen)");
        }
        // Erst die Eingaben pruefen, dann die Buchhaltungsregel: Ein Tippfehler
        // soll den passenden Hinweis bekommen und nicht "Monat abgeschlossen".
        // In einen abgeschlossenen Monat darf nichts mehr hineingebucht werden
        // -- sonst waeren Endbestand und laufende Nummern des Abschlusses
        // nachtraeglich falsch.
        schreibschutz.assertMonatOffen(req.getBelegDatum());

        Beleg beleg = new Beleg();
        beleg.setStatus(BelegStatus.VALIDIERT);
        beleg.setKiAnalyseStatus(BelegKiAnalyseStatus.DONE); // keine KI noetig — direkt erfasst
        beleg.setBelegKategorie(kategorie);
        beleg.setIstUmbuchung(true);
        beleg.setBelegDatum(req.getBelegDatum());
        beleg.setBetragBrutto(req.getBetragBrutto());
        beleg.setBeschreibung(req.getBeschreibung());
        beleg.setZahlungsart(req.getZahlungsart());
        beleg.setNotiz(req.getNotiz());
        beleg.setUploadDatum(LocalDateTime.now());
        beleg.setUploadedBy(ersteller);
        beleg.setValidiertAm(LocalDateTime.now());
        beleg.setValidiertVon(ersteller);

        if (req.getSachkontoId() != null) {
            sachkontoRepository.findById(req.getSachkontoId()).ifPresent(beleg::setSachkonto);
        }

        // Vor dem Save pruefen: Umbuchung wird sofort validiert, also darf
        // ihr Effekt den Bar-Saldo nicht unter den Mindestbestand druecken.
        // Beim Neuanlegen gibt es keinen "alten" Beitrag → null/null.
        if (kategorie.istKassenBewegung()) {
            BigDecimal projiziert = kasseSaldoService.projiziereSaldo(
                    null, null, kategorie, req.getBetragBrutto());
            kasseSaldoService.assertSaldoMindestensMindestbestand(projiziert);
        }

        Beleg gespeichert = belegRepository.save(beleg);
        auditService.protokolliereErfassung(gespeichert, ersteller, null);
        return gespeichert;
    }

    /**
     * SHA-256 der gespeicherten Belegdatei, blockweise gelesen, damit auch
     * ein 25-MB-Scan nicht komplett in den Speicher muss.
     *
     * <p>Schlaegt das Lesen fehl, bleibt der Hash leer statt den Upload zu
     * versenken -- ein fehlender Fingerabdruck ist unangenehm, ein verlorener
     * Beleg waere schlimmer.</p>
     */
    private String berechneDateiHash(Path datei) {
        try (java.io.InputStream in = Files.newInputStream(datei)) {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] puffer = new byte[8192];
            int gelesen;
            while ((gelesen = in.read(puffer)) > 0) {
                md.update(puffer, 0, gelesen);
            }
            StringBuilder sb = new StringBuilder(64);
            for (byte b : md.digest()) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (Exception e) {
            log.warn("Datei-Fingerabdruck fuer {} konnte nicht berechnet werden: {}",
                    datei.getFileName(), e.getMessage());
            return null;
        }
    }

    /**
     * Stellt sicher, dass eine Beleg-Update-Operation den Bar-Saldo nicht unter
     * den konfigurierten Mindestbestand fallen laesst. Greift nur, wenn der
     * Beleg nach der Aenderung VALIDIERT ist UND eine Bar-Kategorie hat. Belege
     * im Status NEU duerfen vorlaeufig "negativ" sein — sie zaehlen erst beim
     * Validieren ins Kassenbuch.
     *
     * Der "alte" Beitrag (vom Vorgaenger-Stand) wird nur abgezogen, wenn der
     * Beleg vorher schon VALIDIERT war — andernfalls war er nicht im Saldo
     * enthalten.
     */
    private void assertKasseNichtUnterMindestbestand(BelegStatus alterStatus,
                                                     BelegKategorie alteKategorie,
                                                     BigDecimal alterBrutto,
                                                     Beleg beleg) {
        if (beleg.getStatus() != BelegStatus.VALIDIERT) {
            return;
        }
        BelegKategorie neueKategorie = beleg.getBelegKategorie();
        if (neueKategorie == null || !neueKategorie.istKassenBewegung()) {
            // Wechsel auf Nicht-Bar-Kategorie: trotzdem pruefen, weil der alte
            // Beitrag aus dem Saldo verschwindet — das kann den Saldo aber nur
            // erhoehen, nicht senken. Daher safe-by-default: nichts zu tun.
            return;
        }
        BelegKategorie effektivAlteKategorie =
                (alterStatus == BelegStatus.VALIDIERT) ? alteKategorie : null;
        BigDecimal effektivAlterBrutto =
                (alterStatus == BelegStatus.VALIDIERT) ? alterBrutto : null;

        BigDecimal projiziert = kasseSaldoService.projiziereSaldo(
                effektivAlteKategorie, effektivAlterBrutto,
                neueKategorie, beleg.getBetragBrutto());
        kasseSaldoService.assertSaldoMindestensMindestbestand(projiziert);
    }

    // ===================== Kassenbuch =====================

    @Transactional(readOnly = true)
    public BelegDto.KassenbuchResponse getKassenbuch(LocalDate von, LocalDate bis) {
        List<Beleg> belege = belegRepository.findValidierteByKategorien(
                BelegStatus.VALIDIERT,
                List.of(BelegKategorie.KASSE_EINNAHME,
                        BelegKategorie.KASSE_AUSGABE,
                        BelegKategorie.PRIVATENTNAHME,
                        BelegKategorie.PRIVATEINLAGE));

        // Saldo-Start: Summe aller Bar-Bewegungen VOR dem Startdatum
        BigDecimal saldoStart = BigDecimal.ZERO;
        if (von != null) {
            for (Beleg b : belege) {
                if (b.getBelegDatum() == null) continue;
                if (b.getBelegDatum().isBefore(von)) {
                    saldoStart = saldoStart.add(signedBetrag(b));
                }
            }
        }

        // Bewegungen im Zeitraum, chronologisch aufsteigend für laufenden Saldo
        List<Beleg> imZeitraum = new ArrayList<>();
        for (Beleg b : belege) {
            LocalDate d = b.getBelegDatum();
            if (d == null) continue;
            if (von != null && d.isBefore(von)) continue;
            if (bis != null && d.isAfter(bis)) continue;
            imZeitraum.add(b);
        }
        imZeitraum.sort(Comparator
                .comparing(Beleg::getBelegDatum, Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparing(Beleg::getId));

        BigDecimal saldo = saldoStart;
        BigDecimal sumEin = BigDecimal.ZERO;
        BigDecimal sumAus = BigDecimal.ZERO;
        BigDecimal sumPriv = BigDecimal.ZERO;
        BigDecimal sumPrivEinlage = BigDecimal.ZERO;

        List<BelegDto.KassenBewegung> bewegungen = new ArrayList<>(imZeitraum.size());
        for (Beleg b : imZeitraum) {
            BigDecimal signed = signedBetrag(b);
            saldo = saldo.add(signed);
            switch (b.getBelegKategorie()) {
                case KASSE_EINNAHME -> sumEin = sumEin.add(nullSafe(b.getBetragBrutto()));
                case KASSE_AUSGABE -> sumAus = sumAus.add(nullSafe(b.getBetragBrutto()));
                case PRIVATENTNAHME -> sumPriv = sumPriv.add(nullSafe(b.getBetragBrutto()));
                case PRIVATEINLAGE -> sumPrivEinlage = sumPrivEinlage.add(nullSafe(b.getBetragBrutto()));
                default -> {
                    // andere Kategorien sind hier nicht enthalten
                }
            }
            bewegungen.add(BelegDto.KassenBewegung.builder()
                    .belegId(b.getId())
                    .datum(b.getBelegDatum())
                    .kategorie(b.getBelegKategorie().name())
                    .beschreibung(b.getBeschreibung() != null ? b.getBeschreibung() : b.getBelegNummer())
                    .lieferantName(b.getLieferant() != null ? b.getLieferant().getLieferantenname() : null)
                    .betrag(signed.setScale(2, RoundingMode.HALF_UP))
                    .saldoNachher(saldo.setScale(2, RoundingMode.HALF_UP))
                    .laufendeNummer(b.getLaufendeNummer())
                    .festgeschrieben(b.istFestgeschrieben())
                    .sachkontoNummer(b.getSachkonto() != null ? b.getSachkonto().getNummer() : null)
                    .sachkontoBezeichnung(b.getSachkonto() != null ? b.getSachkonto().getBezeichnung() : null)
                    .zahlungsart(b.getZahlungsart())
                    .mwstSatz(b.getMwstSatz())
                    .mwstBetrag(differenzMwst(b))
                    .stornoFuerBelegId(b.getStornoFuerBelegId())
                    .storniertDurchBelegId(b.getStorniertDurchBelegId())
                    .build());
        }

        int offene = (int) imZeitraum.stream().filter(b -> !b.istFestgeschrieben()).count();

        return BelegDto.KassenbuchResponse.builder()
                .saldoStart(saldoStart.setScale(2, RoundingMode.HALF_UP))
                .saldoEnde(saldo.setScale(2, RoundingMode.HALF_UP))
                .summeEinnahmen(sumEin.setScale(2, RoundingMode.HALF_UP))
                .summeAusgaben(sumAus.setScale(2, RoundingMode.HALF_UP))
                .summePrivatentnahmen(sumPriv.setScale(2, RoundingMode.HALF_UP))
                .summePrivateinlagen(sumPrivEinlage.setScale(2, RoundingMode.HALF_UP))
                .bewegungen(bewegungen)
                .letzterAbschluss(monatsabschlussRepository.findFirstByOrderByJahrDescMonatDesc()
                        .map(m -> m.getJahr() + "-" + String.format("%02d", m.getMonat()))
                        .orElse(null))
                .offeneBewegungen(offene)
                .build();
    }

    // ===================== Steuerberater-Beleg-Export (Issue #58) =====================

    /**
     * Liefert eine flache Liste validierter Belege im Zeitraum fuer den
     * Steuerberater-Export. Bei {@code aufteilungsModus=TEILWEISE} stehen in
     * {@code betragNetto/Brutto/Mwst} die Firma-Anteile statt der Gesamt-
     * Belegsummen — der Steuerberater bekommt nur den betrieblichen Anteil
     * gebucht. Die Original-Gesamt-Bruttosumme + ein Kurztext mit den
     * gewaehlten Positionen gehen als Erlaeuterung mit, damit der
     * Steuerberater den Beleg dem physisch vorliegenden Original zuordnen kann.
     * <p>
     * Filter: Nur Belege des <b>Kassenkontos</b> (Bar-Kassenbuch). BANK,
     * KREDITKARTE und SONSTIGER_BELEG werden ausgeschlossen — diese kommen
     * ueber separate Kanaele zum Steuerberater (Bankauszug, KK-Abrechnung).
     */
    @Transactional(readOnly = true)
    public List<BelegDto.SteuerberaterExportEntry> listeFuerSteuerberaterExport(LocalDate von, LocalDate bis) {
        List<Beleg> belege = belegRepository.findValidierteImZeitraumFuerExport(von, bis).stream()
                .filter(b -> b.getBelegKategorie() != null && b.getBelegKategorie().istKassenBewegung())
                .toList();
        List<BelegDto.SteuerberaterExportEntry> result = new ArrayList<>(belege.size());
        for (Beleg b : belege) {
            boolean teilweise = b.getAufteilungsModus() == BelegAufteilungsModus.TEILWEISE
                    && b.getBetragFirmaBrutto() != null;

            BigDecimal netto  = teilweise ? b.getBetragFirmaNetto()  : b.getBetragNetto();
            BigDecimal brutto = teilweise ? b.getBetragFirmaBrutto() : b.getBetragBrutto();
            BigDecimal mwst   = teilweise ? b.getBetragFirmaMwst()   : differenzMwst(b);

            Integer positionenGesamt = null;
            Integer positionenFirma  = null;
            String positionenHinweis = null;
            if (teilweise) {
                List<BelegPosition> positionen =
                        belegPositionRepository.findByBelegIdOrderBySortierungAsc(b.getId());
                positionenGesamt = positionen.size();
                List<BelegPosition> firma = positionen.stream()
                        .filter(BelegPosition::isIstFuerFirma)
                        .toList();
                positionenFirma = firma.size();
                positionenHinweis = buildPositionenHinweis(firma);
            }

            result.add(BelegDto.SteuerberaterExportEntry.builder()
                    .belegId(b.getId())
                    .belegDatum(b.getBelegDatum())
                    .belegNummer(b.getBelegNummer())
                    .lieferantName(b.getLieferant() != null ? b.getLieferant().getLieferantenname() : null)
                    .belegKategorie(b.getBelegKategorie() != null ? b.getBelegKategorie().name() : null)
                    .dokumentTyp(b.getDokumentTyp() != null ? b.getDokumentTyp().name() : null)
                    .sachkontoNummer(b.getSachkonto() != null ? b.getSachkonto().getNummer() : null)
                    .sachkontoBezeichnung(b.getSachkonto() != null ? b.getSachkonto().getBezeichnung() : null)
                    .betragNetto(netto)
                    .betragBrutto(brutto)
                    .betragMwst(mwst)
                    .mwstSatz(b.getMwstSatz())
                    .notiz(b.getNotiz())
                    .beschreibung(b.getBeschreibung())
                    .aufteilungsModus(b.getAufteilungsModus() != null ? b.getAufteilungsModus().name() : null)
                    .gesamtBruttoOriginal(teilweise ? b.getBetragBrutto() : null)
                    .anzahlPositionenGesamt(positionenGesamt)
                    .anzahlPositionenFirma(positionenFirma)
                    .positionenHinweis(positionenHinweis)
                    .build());
        }
        return result;
    }

    /**
     * Baut einen Kurztext aus den ersten 3 Positionen, der dem Steuerberater
     * eine Orientierung gibt, welche Bestandteile betrieblich gebucht wurden.
     * Bei mehr als 3 Positionen wird mit "(+N weitere)" abgeschlossen.
     */
    private String buildPositionenHinweis(List<BelegPosition> firmaPositionen) {
        if (firmaPositionen == null || firmaPositionen.isEmpty()) return null;
        int limit = Math.min(3, firmaPositionen.size());
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < limit; i++) {
            BelegPosition p = firmaPositionen.get(i);
            String txt = p.getBeschreibung() != null && !p.getBeschreibung().isBlank()
                    ? p.getBeschreibung().trim()
                    : ("Pos " + p.getSortierung());
            if (i > 0) sb.append(" · ");
            sb.append(txt);
        }
        int weitere = firmaPositionen.size() - limit;
        if (weitere > 0) sb.append(" (+").append(weitere).append(" weitere)");
        return sb.toString();
    }

    /** Falls die MwSt nicht direkt am Beleg liegt: differenzberechnet aus brutto - netto. */
    private BigDecimal differenzMwst(Beleg b) {
        BigDecimal brutto = b.getBetragBrutto();
        BigDecimal netto = b.getBetragNetto();
        if (brutto == null || netto == null) return null;
        return brutto.subtract(netto);
    }

    private BigDecimal signedBetrag(Beleg b) {
        BigDecimal brutto = nullSafe(b.getBetragBrutto());
        return b.getBelegKategorie().istAusgang() ? brutto.negate() : brutto;
    }

    private BigDecimal nullSafe(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    // ===================== DTO-Mapping =====================

    public BelegDto.Response toDto(Beleg b) {
        // Default: mit Positionen — fuer Detail-Views und Auto-Tests, in denen
        // direkt nach Upload das DTO gerendert wird. Listen-Endpoints rufen
        // den (Beleg, boolean)-Overload mit mitPositionen=false.
        return toDto(b, true);
    }

    /**
     * Listen-Sicht ohne Abfrage je Zeile ({@code service/beleg/BelegListe}): ohne Positionen,
     * Splits und Vorschläge; Eingangsrechnungen und Bezeichnungen der KI-Vorschläge der ganzen
     * Seite hat der Aufrufer vorher gesammelt geladen.
     */
    public BelegDto.Response toListenDto(Beleg b, BelegListenZusatz zusatz) {
        return toDto(b, false,
                istEingangsrechnung(b) ? zusatz.eingangsrechnungen().get(b.getId()) : null,
                bezeichnung(zusatz.kostenstellen(), b.getKiVorgeschlagenerKostenstelleId()),
                bezeichnung(zusatz.sachkonten(), b.getKiVorgeschlagenerSachkontoId()));
    }

    private static String bezeichnung(java.util.Map<Long, String> bezeichnungen, Long id) {
        return id != null ? bezeichnungen.get(id) : null;
    }

    public BelegDto.Response toDto(Beleg b, boolean mitPositionen) {
        // Einzel-Sicht: verknuepfte Eingangsrechnung per Sub-Query auf lieferant_dokument(beleg_id).
        // Listen laden sie je Seite gesammelt und rufen toListenDto.
        LieferantGeschaeftsdokument eingangsrechnung = istEingangsrechnung(b)
                ? lieferantDokumentRepository.findByBelegId(b.getId()).map(d -> d.getGeschaeftsdaten()).orElse(null)
                : null;
        String kiKostenstelle = b.getKiVorgeschlagenerKostenstelleId() != null
                ? kostenstelleRepository.findById(b.getKiVorgeschlagenerKostenstelleId())
                        .map(Kostenstelle::getBezeichnung).orElse(null)
                : null;
        String kiSachkonto = b.getKiVorgeschlagenerSachkontoId() != null
                ? sachkontoRepository.findById(b.getKiVorgeschlagenerSachkontoId())
                        .map(Sachkonto::getBezeichnung).orElse(null)
                : null;
        return toDto(b, mitPositionen, eingangsrechnung, kiKostenstelle, kiSachkonto);
    }

    /** Nur als Rechnung/Gutschrift erkannte Belege haben eine verknüpfte Eingangsrechnung. */
    private static boolean istEingangsrechnung(Beleg b) {
        return b.getDokumentTyp() == LieferantDokumentTyp.RECHNUNG
                || b.getDokumentTyp() == LieferantDokumentTyp.GUTSCHRIFT;
    }

    private BelegDto.Response toDto(Beleg b, boolean mitPositionen, LieferantGeschaeftsdokument eingangsrechnung,
            String kiKostenstelle, String kiSachkonto) {
        // Vorschlaege nur in der Detail-Sicht ermitteln: Lieferanten-Historie
        // und Stammdaten-Lookups wuerden sonst N+1-Queries in Listen (BelegListe) erzeugen.
        BelegVorschlagService.Vorschlaege vorschlaege = mitPositionen
                ? vorschlagService.ermittle(b) : new BelegVorschlagService.Vorschlaege(null, null);
        return BelegDto.Response.builder()
                .id(b.getId())
                .quelle(b.getQuelle() != null ? b.getQuelle().name() : null)
                .gegenpartei(b.getGegenpartei())
                .ausgangsrechnungId(b.getAusgangsrechnungId())
                .kiZahlungsart(b.getKiZahlungsart())
                .kiBelegdatum(b.getKiBelegdatum())
                .kiBetragBrutto(b.getKiBetragBrutto())
                .kiKostenkontoHinweis(b.getKiKostenkontoHinweis())
                .vorschlagSachkonto(toVorschlagDto(vorschlaege.sachkonto()))
                .vorschlagKostenstelle(toVorschlagDto(vorschlaege.kostenstelle()))
                .belegKategorie(b.getBelegKategorie() != null ? b.getBelegKategorie().name() : null)
                .dokumentTyp(b.getDokumentTyp() != null ? b.getDokumentTyp().name() : null)
                .istUmbuchung(Boolean.TRUE.equals(b.getIstUmbuchung()))
                .status(b.getStatus() != null ? b.getStatus().name() : null)
                .kiAnalyseStatus(b.getKiAnalyseStatus() != null ? b.getKiAnalyseStatus().name() : null)
                .belegDatum(b.getBelegDatum())
                .belegNummer(b.getBelegNummer())
                .beschreibung(b.getBeschreibung())
                .betragNetto(b.getBetragNetto())
                .betragBrutto(b.getBetragBrutto())
                .mwstSatz(b.getMwstSatz())
                .zahlungsart(b.getZahlungsart())
                .lieferantId(b.getLieferant() != null ? b.getLieferant().getId() : null)
                .lieferantName(b.getLieferant() != null ? b.getLieferant().getLieferantenname() : null)
                .sachkontoId(b.getSachkonto() != null ? b.getSachkonto().getId() : null)
                .sachkontoBezeichnung(b.getSachkonto() != null ? b.getSachkonto().getBezeichnung() : null)
                .sachkontoNummer(b.getSachkonto() != null ? b.getSachkonto().getNummer() : null)
                .sachkontoTyp(b.getSachkonto() != null && b.getSachkonto().getKontoTyp() != null
                        ? b.getSachkonto().getKontoTyp().name() : null)
                .kostenstelleId(b.getKostenstelle() != null ? b.getKostenstelle().getId() : null)
                .kostenstelleBezeichnung(b.getKostenstelle() != null ? b.getKostenstelle().getBezeichnung() : null)
                .kostenstelleTyp(b.getKostenstelle() != null && b.getKostenstelle().getTyp() != null
                        ? b.getKostenstelle().getTyp().name() : null)
                .kostenstelleIstFixkosten(b.getKostenstelle() != null
                        ? b.getKostenstelle().isIstFixkosten() : null)
                .kiVorgeschlagenerLieferant(b.getKiVorgeschlagenerLieferant())
                .kiConfidence(b.getKiConfidence())
                .kiVorgeschlagenerKostenstelleId(b.getKiVorgeschlagenerKostenstelleId())
                .kiVorgeschlagenerKostenstelleBezeichnung(kiKostenstelle)
                .kiVorgeschlagenerSachkontoId(b.getKiVorgeschlagenerSachkontoId())
                .kiVorgeschlagenerSachkontoBezeichnung(kiSachkonto)
                .kiKostenkontoConfidence(b.getKiKostenkontoConfidence())
                .kiKostenkontoBegruendung(b.getKiKostenkontoBegruendung())
                .kiFehlerText(b.getKiFehlerText())
                .originalDateiname(b.getOriginalDateiname())
                .mimeType(b.getMimeType())
                .uploadDatum(b.getUploadDatum())
                .uploadedById(b.getUploadedBy() != null ? b.getUploadedBy().getId() : null)
                .uploadedByName(mitarbeiterName(b.getUploadedBy()))
                .validiertAm(b.getValidiertAm())
                .validiertVonId(b.getValidiertVon() != null ? b.getValidiertVon().getId() : null)
                .validiertVonName(mitarbeiterName(b.getValidiertVon()))
                .notiz(b.getNotiz())
                .eingangsrechnungId(eingangsrechnung != null ? eingangsrechnung.getId() : null)
                .eingangsrechnungBezahlt(eingangsrechnung != null
                        ? Boolean.TRUE.equals(eingangsrechnung.getBezahlt()) : null)
                .eingangsrechnungBezahltAm(eingangsrechnung != null ? eingangsrechnung.getBezahltAm() : null)
                .aufteilungsModus(b.getAufteilungsModus() != null ? b.getAufteilungsModus().name() : null)
                .betragFirmaNetto(b.getBetragFirmaNetto())
                .betragFirmaBrutto(b.getBetragFirmaBrutto())
                .betragFirmaMwst(b.getBetragFirmaMwst())
                .positionen(mitPositionen && b.getAufteilungsModus() == BelegAufteilungsModus.TEILWEISE
                        ? toPositionResponse(belegPositionRepository.findByBelegIdOrderBySortierungAsc(b.getId()))
                        : java.util.Collections.emptyList())
                // Splits nur fuer Detail-Views laden (N+1-Schutz fuer Listing-
                // Endpoints). Frontend laedt die Detail-Response separat, wenn
                // der User einen Beleg oeffnet.
                .kostenstellenSplits(mitPositionen
                        ? toSplitsDto(belegKostenstellenAnteilRepository.findByBelegId(b.getId()))
                        : java.util.Collections.emptyList())
                .laufendeNummer(b.getLaufendeNummer())
                .festgeschrieben(b.istFestgeschrieben())
                .festgeschriebenAm(b.getFestgeschriebenAm())
                .stornoFuerBelegId(b.getStornoFuerBelegId())
                .storniertDurchBelegId(b.getStorniertDurchBelegId())
                .storniertAm(b.getStorniertAm())
                .stornoGrund(b.getStornoGrund())
                .dateiHash(b.getDateiHash())
                .build();
    }

    private BelegDto.VorschlagDto toVorschlagDto(BelegVorschlagService.Vorschlag vorschlag) {
        if (vorschlag == null) return null;
        return BelegDto.VorschlagDto.builder()
                .id(vorschlag.id())
                .nummer(vorschlag.nummer())
                .bezeichnung(vorschlag.bezeichnung())
                .quelle(vorschlag.quelle().name())
                .begruendung(vorschlag.begruendung())
                .build();
    }

    private List<BelegDto.KostenstellenSplitDto> toSplitsDto(List<BelegKostenstellenAnteil> anteile) {
        if (anteile == null || anteile.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        return anteile.stream()
                .map(a -> BelegDto.KostenstellenSplitDto.builder()
                        .id(a.getId())
                        .kostenstelleId(a.getKostenstelle() != null ? a.getKostenstelle().getId() : null)
                        .kostenstelleBezeichnung(a.getKostenstelle() != null
                                ? a.getKostenstelle().getBezeichnung() : null)
                        .kostenstelleIstFixkosten(a.getKostenstelle() != null
                                ? a.getKostenstelle().isIstFixkosten() : null)
                        .prozent(a.getProzent())
                        .absoluterBetrag(a.getAbsoluterBetrag())
                        .berechneterBetrag(a.getBerechneterBetrag())
                        .beschreibung(a.getBeschreibung())
                        .streckungJahre(a.getStreckungJahre())
                        .streckungStartJahr(a.getStreckungStartJahr())
                        .build())
                .toList();
    }

    private List<BelegDto.PositionResponse> toPositionResponse(List<BelegPosition> positionen) {
        return positionen.stream()
                .map(p -> BelegDto.PositionResponse.builder()
                        .id(p.getId())
                        .sortierung(p.getSortierung())
                        .beschreibung(p.getBeschreibung())
                        .menge(p.getMenge())
                        .einheit(p.getEinheit())
                        .einzelpreis(p.getEinzelpreis())
                        .betragNetto(p.getBetragNetto())
                        .betragBrutto(p.getBetragBrutto())
                        .mwstSatz(p.getMwstSatz())
                        .istFuerFirma(p.isIstFuerFirma())
                        .build())
                .toList();
    }

    private String mitarbeiterName(Mitarbeiter m) {
        if (m == null) return null;
        String v = m.getVorname() != null ? m.getVorname() : "";
        String n = m.getNachname() != null ? m.getNachname() : "";
        return (v + " " + n).trim();
    }

    // Helper: Mitarbeiter per Login-Token holen — wird vom Controller benutzt,
    // damit alle Token-Lookups an einer Stelle liegen.
    public Mitarbeiter findByToken(String token) {
        if (token == null || token.isBlank()) return null;
        // Nur aktive Menschen (AnmeldeCodes): deaktivierte Mitarbeiter mit altem Code
        // verlieren sofort den Zugriff (konsistent mit Zeiterfassung-Login).
        return anmeldeCodes.findeAktiven(token).orElse(null);
    }

    /**
     * Zentraler Auth-Mapping fuer Buchhaltungs-Controller. Reihenfolge:
     * 1) Mobile (Anmelde-Code, vom Token-Filter geprueft) -> Mitarbeiter ueber AnmeldeCodes.
     * 2) PC (Session-Auth) -> FrontendUserProfile per ID -> verknuepfter Mitarbeiter
     *    ueber die direkte FK (FrontendUserProfile.mitarbeiter), nur wenn aktiv und MENSCH.
     *
     * <p>Bewusst KEIN Mapping ueber den Benutzernamen: Jeder Benutzer darf seinen Namen selbst
     * aendern ({@code PUT /api/auth/me/credentials}). Ein E-Mail-Abgleich liesse ihn sich als
     * Kollege ausgeben und dessen Abteilungsrechte uebernehmen. Ohne FK-Verknuepfung gibt es
     * keine Rechte - ein Admin verknuepft den Benutzer mit seinem Mitarbeiter.
     *
     * Liefert null wenn niemand sicher zugeordnet werden kann.
     */
    @Transactional(readOnly = true)
    public Mitarbeiter findCaller(String token, Authentication auth) {
        Mitarbeiter byToken = findByToken(token);
        if (byToken != null) return byToken;
        if (auth != null && auth.getPrincipal() instanceof MobilePrincipal mobile) {
            // Vom Token-Filter geprüfter Mitarbeiter (Token im Header statt im Querystring).
            return mitarbeiterRepository.findById(mobile.mitarbeiterId())
                    .filter(m -> Boolean.TRUE.equals(m.getAktiv()))
                    .orElse(null);
        }
        if (auth == null || !(auth.getPrincipal() instanceof FrontendUserPrincipal principal)) {
            return null;
        }
        if (principal.getId() != null) {
            Mitarbeiter linked = frontendUserProfileRepository.findById(principal.getId())
                    .map(p -> p.getMitarbeiter())
                    .orElse(null);
            if (linked != null && linked.getArt() == MitarbeiterArt.MENSCH && Boolean.TRUE.equals(linked.getAktiv())) {
                return linked;
            }
        }
        return null;
    }

}
