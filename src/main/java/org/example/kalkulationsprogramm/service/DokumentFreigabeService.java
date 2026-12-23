package org.example.kalkulationsprogramm.service;
import tools.jackson.databind.json.JsonMapper;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.AnfrageGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.DokumentFreigabe;
import org.example.kalkulationsprogramm.domain.FreigabeQuellTyp;
import org.example.kalkulationsprogramm.domain.FreigabeStatus;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AusgangsGeschaeftsDokumentErstellenDto;
import org.example.kalkulationsprogramm.dto.Freigabe.FreigabeAuditDto;
import org.example.kalkulationsprogramm.dto.Freigabe.FreigabePositionDto;
import org.example.kalkulationsprogramm.dto.Produktkategroie.KategorieVorschlagDto;
import org.example.kalkulationsprogramm.dto.Projekt.ProjektErstellenDto;
import org.example.kalkulationsprogramm.dto.ProjektProduktkategorie.ProjektProduktkategorieErfassenDto;
import org.example.kalkulationsprogramm.repository.AnfrageDokumentRepository;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.DokumentFreigabeRepository;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.example.kalkulationsprogramm.service.dokumentbetrag.PositionenNetto;
import org.example.kalkulationsprogramm.service.nummern.AuftragsNummern;
import org.example.kalkulationsprogramm.service.nummern.NummernKunde;
import org.example.kalkulationsprogramm.service.steuer.DokumentSteuer;
import org.example.kalkulationsprogramm.service.steuer.SteuerRechnung;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Locale;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * Verwaltet die digitale Freigabe von Geschäftsdokumenten (Angebot, Auftragsbestätigung)
 * über einen UUID-Token, der dem Kunden per E-Mail zugesandt wird.
 *
 * Sicherheitsmodell:
 *  - Beim Versand wird ein SHA-256-Hash über die Geschäftsdaten + serverseitiges Salt
 *    gespeichert ("Fingerabdruck zum Versand-Zeitpunkt").
 *  - Beim Annehmen wird ein zweiter Hash über Original-Hash + Akzeptanzdaten erstellt
 *    und als unveränderbarer Beweis gespeichert.
 *  - Standardgültigkeit: 14 Tage ab Versand.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DokumentFreigabeService
{
    /** Default-Gültigkeit in Tagen, wenn der Aufrufer keine eigene Wahl trifft. */
    public static final int DEFAULT_GUELTIGKEITS_TAGE = 14;
    /**
     * Marker-Message für unbekannte UUID — der Controller nutzt sie, um eindeutig
     * zwischen "Freigabe nicht gefunden" (→ 404) und Service-Validierungsfehlern
     * (→ 400) zu unterscheiden, ohne auf String-Heuristiken angewiesen zu sein.
     */
    public static final String UNBEKANNTE_UUID_MESSAGE = "Unbekannte Freigabe-UUID";
    /** Untere und obere Grenze für vom Anwender gewählte Gültigkeitstage. */
    private static final int MIN_GUELTIGKEITS_TAGE = 1;
    private static final int MAX_GUELTIGKEITS_TAGE = 365;

    private static final DateTimeFormatter ABLAUF_DATUM_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DateTimeFormatter NACHWEIS_ZEIT_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy 'um' HH:mm");

    /** Thread-safe und wiederverwendbar — einmalig statt pro Annahme neu instanziieren. */
    private static final ObjectMapper OBJECT_MAPPER = JsonMapper.builderWithJackson2Defaults().build();

    private final DokumentFreigabeRepository repository;
    private final AnfrageDokumentRepository anfrageDokumentRepository;
    private final ProjektDokumentRepository projektDokumentRepository;
    private final AusgangsGeschaeftsDokumentRepository ausgangsGeschaeftsDokumentRepository;
    private final AusgangsGeschaeftsDokumentService ausgangsGeschaeftsDokumentService;
    private final AusgangsGeschaeftsDokumentAuditService ausgangsGeschaeftsDokumentAuditService;
    private final WebPushService webPushService;
    private final AutoAuftragsbestaetigungVersandService autoAuftragsbestaetigungVersandService;
    private final ProjektManagementService projektManagementService;
    private final AnfrageRepository anfrageRepository;
    private final TaskExecutor taskExecutor;
    private final FreigabeCodeService freigabeCodeService;
    private final AuftragsNummern auftragsNummern;

    @Value("${freigabe.hash.salt:CHANGE_ME_LOCAL_ONLY}")
    private String hashSalt;

    /**
     * Öffentliche Adresse der Freigabe-Seite (z. B. die eigene Website), auf der Kunden
     * Angebote und Auftragsbestätigungen digital annehmen. Bewusst ohne Default: Jeder
     * Betrieb hat seine eigene Adresse. Ohne Eintrag gehen Mails ohne Annahme-Link raus.
     */
    @Value("${freigabe.public-base-url:}")
    private String publicBaseUrl;

    @PostConstruct
    void meldeFehlendeOeffentlicheAdresse()
    {
        if (!istOeffentlicheAdresseGesetzt())
        {
            log.warn("freigabe.public-base-url ist nicht gesetzt - Angebote und Auftragsbestätigungen "
                    + "werden ohne Link zur digitalen Annahme verschickt.");
        }
    }

    /** {@code true}, wenn eine öffentliche Adresse für Freigabe-Links eingetragen ist. */
    public boolean istOeffentlicheAdresseGesetzt()
    {
        return publicBaseUrl != null && !publicBaseUrl.isBlank();
    }

    /**
     * Freigabe-Token ohne öffentliche Adresse wären tote Links. Die Aufrufer fangen die
     * Ausnahme ab und verschicken die Mail ohne Annahme-Block.
     */
    private void pruefeOeffentlicheAdresse()
    {
        if (!istOeffentlicheAdresseGesetzt())
        {
            throw new IllegalStateException("freigabe.public-base-url ist nicht gesetzt");
        }
    }

    /**
     * Erzeugt einen Freigabe-Token für ein Anfrage-Geschäftsdokument
     * (Angebot oder Auftragsbestätigung an einer offenen Anfrage).
     */
    @Transactional
    public DokumentFreigabe erstelleFuerAnfrage(AnfrageGeschaeftsdokument dokument, String kundeName, String kundeEmail)
    {
        return erstelleFuerAnfrage(dokument, kundeName, kundeEmail, DEFAULT_GUELTIGKEITS_TAGE);
    }

    /**
     * Wie {@link #erstelleFuerAnfrage(AnfrageGeschaeftsdokument, String, String)},
     * aber mit individuell gewählter Gültigkeitsdauer in Tagen.
     */
    @Transactional
    public DokumentFreigabe erstelleFuerAnfrage(AnfrageGeschaeftsdokument dokument, String kundeName, String kundeEmail, int gueltigkeitTage)
    {
        pruefeOeffentlicheAdresse();
        revokeAltePendingFreigaben(FreigabeQuellTyp.ANFRAGE, dokument.getId());
        DokumentFreigabe freigabe = baseFreigabe(gueltigkeitTage);
        freigabe.setQuellTyp(FreigabeQuellTyp.ANFRAGE);
        freigabe.setQuellDokumentId(dokument.getId());
        freigabe.setDokumentNummer(dokument.getDokumentid());
        freigabe.setDokumentArt(dokument.getGeschaeftsdokumentart());
        freigabe.setDokumentBetrag(dokument.getBruttoBetrag());
        freigabe.setDokumentDatei(dokument.getGespeicherterDateiname());
        freigabe.setBauvorhaben(dokument.getAnfrage() != null ? dokument.getAnfrage().getBauvorhaben() : null);
        freigabe.setKundeName(kundeName);
        freigabe.setKundeEmail(kundeEmail);
        freigabe.setHashOriginal(berechneHashOriginal(freigabe));
        return repository.save(freigabe);
    }

    /**
     * Erzeugt einen Freigabe-Token für ein Projekt-Geschäftsdokument.
     */
    @Transactional
    public DokumentFreigabe erstelleFuerProjekt(ProjektGeschaeftsdokument dokument, String kundeName, String kundeEmail)
    {
        return erstelleFuerProjekt(dokument, kundeName, kundeEmail, DEFAULT_GUELTIGKEITS_TAGE);
    }

    /**
     * Wie {@link #erstelleFuerProjekt(ProjektGeschaeftsdokument, String, String)},
     * aber mit individuell gewählter Gültigkeitsdauer in Tagen.
     */
    @Transactional
    public DokumentFreigabe erstelleFuerProjekt(ProjektGeschaeftsdokument dokument, String kundeName, String kundeEmail, int gueltigkeitTage)
    {
        pruefeOeffentlicheAdresse();
        revokeAltePendingFreigaben(FreigabeQuellTyp.PROJEKT, dokument.getId());
        DokumentFreigabe freigabe = baseFreigabe(gueltigkeitTage);
        freigabe.setQuellTyp(FreigabeQuellTyp.PROJEKT);
        freigabe.setQuellDokumentId(dokument.getId());
        freigabe.setDokumentNummer(dokument.getDokumentid());
        freigabe.setDokumentArt(dokument.getGeschaeftsdokumentart());
        freigabe.setDokumentBetrag(dokument.getBruttoBetrag());
        freigabe.setDokumentDatei(dokument.getGespeicherterDateiname());
        freigabe.setBauvorhaben(dokument.getProjekt() != null ? dokument.getProjekt().getBauvorhaben() : null);
        freigabe.setKundeName(kundeName);
        freigabe.setKundeEmail(kundeEmail);
        freigabe.setHashOriginal(berechneHashOriginal(freigabe));
        return repository.save(freigabe);
    }

    /**
     * Liefert die fertige öffentliche URL, die in die E-Mail eingefügt wird.
     */
    public String buildPublicUrl(DokumentFreigabe freigabe)
    {
        pruefeOeffentlicheAdresse();
        String base = publicBaseUrl.strip().replaceAll("/+$", "");
        return base + "/freigabe/" + freigabe.getUuid();
    }

    /**
     * Bevorzugte Variante: Gültigkeitsdauer und Ablaufdatum stammen beide aus derselben
     * Freigabe und können deshalb nicht auseinanderlaufen. Die Variante mit explizitem
     * {@code gueltigkeitTage} bleibt für Aufrufer ohne gespeicherte Entity (Vorschau).
     */
    public static String buildFreigabeBlockHtml(String url, String dokumentArt, DokumentFreigabe freigabe)
    {
        return buildFreigabeBlockHtml(url, dokumentArt, ermittleGueltigkeitTage(freigabe),
                freigabe == null ? null : freigabe.getAblaufDatum());
    }

    /**
     * Leitet die Gültigkeit in Tagen aus der Freigabe selbst ab, damit im Mail-Text nie
     * eine andere Zahl steht als das genannte Ablaufdatum hergibt. Fehlt eines der beiden
     * Daten oder ergibt sich ein unplausibler Wert, bleibt es beim Default.
     */
    private static int ermittleGueltigkeitTage(DokumentFreigabe freigabe)
    {
        if (freigabe == null || freigabe.getErstelltAm() == null || freigabe.getAblaufDatum() == null)
        {
            return DEFAULT_GUELTIGKEITS_TAGE;
        }
        long tage = ChronoUnit.DAYS.between(freigabe.getErstelltAm(), freigabe.getAblaufDatum());
        if (tage < MIN_GUELTIGKEITS_TAGE || tage > MAX_GUELTIGKEITS_TAGE)
        {
            return DEFAULT_GUELTIGKEITS_TAGE;
        }
        return (int) tage;
    }

    /**
     * Erzeugt den HTML-Block für die E-Mail, der den Freigabe-Link enthält.
     * Wird sowohl beim E-Mail-Versand als auch bei der Template-Vorschau genutzt.
     *
     * Der Link steht bewusst zweimal drin — einmal als Button, einmal als sichtbare
     * Klartext-Adresse. Unsere Mails haben keinen text/plain-Teil: sowohl
     * {@code SmtpHtmlMailSender} als auch {@code org.example.email.EmailService} bauen
     * mixed → related → nur text/html. Wer HTML abschaltet, sieht daher nur, was sein
     * Mail-Programm aus dem HTML herausschält, und darin überlebt ein href="" nicht.
     * Ohne die Klartext-Zeile käme dieser Empfänger nicht mehr an seine Freigabe.
     */
    public static String buildFreigabeBlockHtml(String url, String dokumentArt, int gueltigkeitTage, LocalDateTime ablaufDatum)
    {
        String art = escapeHtml(dokumentArt == null || dokumentArt.isBlank() ? "Dokument" : dokumentArt);
        String link = escapeHtml(url);
        String tageText = gueltigkeitTage == 1 ? "1 Tag" : gueltigkeitTage + " Tage";
        String ablaufText = ablaufDatum != null
                ? "Der Link ist " + tageText + " gültig (bis zum " + ablaufDatum.format(ABLAUF_DATUM_FORMAT) + ")."
                : "Der Link ist " + tageText + " gültig.";
        return "<div style=\"margin:24px 0;padding:16px 18px;border-left:3px solid #500010;background:#fafafa;font-family:Arial,Helvetica,sans-serif;\">"
                + "<p style=\"margin:0 0 6px 0;font-weight:600;font-size:16px;color:#1e293b;\">" + art + " digital prüfen und annehmen</p>"
                + "<p style=\"margin:0 0 16px 0;color:#475569;line-height:1.45;\">"
                + "Sie können dieses " + art + " bequem online ansehen und mit einem Klick verbindlich annehmen."
                + "</p>"
                // Button als Tabellenzelle mit bgcolor: Outlook rendert Hintergrundfarben
                // auf <a> nicht, auf <td> dagegen zuverlässig. border-radius ignoriert
                // Outlook — dort wird der Button eckig, bleibt aber vollständig sichtbar.
                + "<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"border-collapse:separate;margin:0 0 16px 0;\">"
                + "<tr><td bgcolor=\"#500010\" style=\"border-radius:6px;\">"
                + "<a href=\"" + link + "\" style=\"display:inline-block;padding:13px 26px;font-family:Arial,Helvetica,sans-serif;font-size:15px;font-weight:700;color:#ffffff;text-decoration:none;border-radius:6px;\">"
                + "Jetzt ansehen und annehmen</a>"
                + "</td></tr></table>"
                + "<p style=\"margin:0 0 4px 0;color:#64748b;font-size:13px;line-height:1.45;\">"
                + "Falls der Button nicht funktioniert, öffnen Sie diese Adresse im Browser:"
                + "</p>"
                + "<p style=\"margin:0;\"><a href=\"" + link + "\" style=\"color:#500010;font-size:13px;text-decoration:underline;word-break:break-all;\">"
                + link + "</a></p>"
                + "<p style=\"margin:12px 0 0 0;color:#94a3b8;font-size:13px;\">" + ablaufText + "</p>"
                + "</div>";
    }

    /**
     * Ersetzt den Annahme-Block in der E-Mail, wenn das Dokument bereits digital
     * angenommen wurde. Bewusst ohne Link und ohne Button: Der Vorgang ist
     * abgeschlossen, die Mail ist nur noch eine Zweitschrift für den Kunden.
     *
     * <p>Die Texte kommen ohne Artikel vor der Dokumentart aus ("Ihre Zusage" statt
     * "dieses {@code <Art>}"), damit sie für jedes Genus stimmen — "Dieses
     * Auftragsbestätigung" wäre sonst über den Guard in
     * {@link #erstelleFuerAusgangsGeschaeftsDokument} erreichbar.</p>
     *
     * @param akzeptiertAm Zeitpunkt der ursprünglichen Annahme; {@code null} wenn
     *                     keine Freigabe mehr auffindbar ist (dann ohne Datumsangabe).
     */
    private static String buildBereitsAngenommenBlockHtml(String dokumentArt, LocalDateTime akzeptiertAm)
    {
        String art = escapeHtml(dokumentArt == null || dokumentArt.isBlank() ? "Dokument" : dokumentArt);
        String satz = akzeptiertAm != null
                ? "Ihre Zusage vom " + akzeptiertAm.format(ABLAUF_DATUM_FORMAT) + " liegt uns vor."
                : "Ihre Zusage liegt uns vor.";
        return "<div style=\"margin:24px 0;padding:16px 18px;border-left:3px solid #500010;background:#fafafa;font-family:Arial,Helvetica,sans-serif;\">"
                + "<p style=\"margin:0 0 6px 0;font-weight:600;font-size:16px;color:#1e293b;\">" + art + " bereits angenommen</p>"
                + "<p style=\"margin:0;color:#475569;line-height:1.45;\">"
                + satz + " Sie brauchen nichts weiter zu tun — diese E-Mail ist nur Ihre Kopie."
                + "</p>"
                + "</div>";
    }

    /**
     * Meldung für alle Wege, auf denen ein bereits angenommenes Dokument erneut
     * freigegeben werden soll. Ohne Artikel formuliert (siehe
     * {@link #buildBereitsAngenommenBlockHtml}).
     */
    private static String bereitsAngenommenMeldung(String dokumentArt)
    {
        String art = dokumentArt == null || dokumentArt.isBlank() ? "Dokument" : dokumentArt;
        return art + " wurde bereits angenommen.";
    }

    /**
     * Liefert den Zeitpunkt der bestehenden Annahme eines Ausgangs-Dokuments,
     * oder {@code null}, wenn keine akzeptierte Freigabe (mehr) dazu existiert.
     */
    private LocalDateTime findeAnnahmeZeitpunkt(Long quellDokumentId)
    {
        DokumentFreigabe f = findJuengsteProQuelle(FreigabeQuellTyp.AUSGANGS_DOKUMENT, List.of(quellDokumentId))
                .get(quellDokumentId);
        return f != null && f.getStatus() == FreigabeStatus.ACCEPTED ? f.getAkzeptiertAm() : null;
    }

    /**
     * Existiert zu derselben Quelle bereits eine andere, akzeptierte Freigabe?
     * Quelltyp-übergreifend und damit die einzige Absicherung, die auch für das
     * alte Anfrage-/Projekt-Dokumentsystem greift.
     */
    private boolean hatBereitsAkzeptierteFreigabe(DokumentFreigabe freigabe)
    {
        if (freigabe.getQuellTyp() == null || freigabe.getQuellDokumentId() == null) return false;
        return repository.findByQuelle(freigabe.getQuellTyp(), List.of(freigabe.getQuellDokumentId()))
                .stream()
                .anyMatch(f -> f.getStatus() == FreigabeStatus.ACCEPTED
                        && !java.util.Objects.equals(f.getUuid(), freigabe.getUuid()));
    }

    /** Trägt das Quelldokument im neuen Dokumentsystem bereits das Annahme-Flag? */
    private boolean istQuelleDigitalAngenommen(DokumentFreigabe freigabe)
    {
        if (freigabe.getQuellTyp() != FreigabeQuellTyp.AUSGANGS_DOKUMENT || freigabe.getQuellDokumentId() == null)
        {
            return false;
        }
        return ausgangsGeschaeftsDokumentRepository.findById(freigabe.getQuellDokumentId())
                .map(AusgangsGeschaeftsDokument::isDigitalAngenommen)
                .orElse(false);
    }

    /**
     * Minimal-Escaping für Werte, die in den Freigabe-Block eingesetzt werden.
     * Die Dokumentart stammt aus der DB und ist damit nicht garantiert HTML-sicher.
     */
    private static String escapeHtml(String s)
    {
        if (s == null) return "";
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    /**
     * Erzeugt einen Freigabe-Token für ein AusgangsGeschaeftsDokument (neues Dokumentsystem).
     * Die PDF-Datei wird beim E-Mail-Versand serverseitig gespeichert und hier eingetragen.
     * Nach Ablauf löst {@link #entfernePdfAusFreigabe(String)} sie vom Link; die Datei bleibt im ERP.
     */
    @Transactional
    public DokumentFreigabe erstelleFuerAusgangsGeschaeftsDokument(AusgangsGeschaeftsDokument dok, String kundeEmail, String pdfDateiname)
    {
        return erstelleFuerAusgangsGeschaeftsDokument(dok, kundeEmail, pdfDateiname, DEFAULT_GUELTIGKEITS_TAGE);
    }

    /**
     * Wie {@link #erstelleFuerAusgangsGeschaeftsDokument(AusgangsGeschaeftsDokument, String, String)},
     * aber mit individuell gewählter Gültigkeitsdauer in Tagen.
     */
    @Transactional
    public DokumentFreigabe erstelleFuerAusgangsGeschaeftsDokument(AusgangsGeschaeftsDokument dok, String kundeEmail, String pdfDateiname, int gueltigkeitTage)
    {
        pruefeOeffentlicheAdresse();
        // Ein angenommenes Dokument darf keinen zweiten Annahme-Token mehr bekommen:
        // sonst könnte derselbe Vorgang ein zweites Mal angenommen werden (anderer
        // Unterzeichner, andere IP, andere Alternativ-Auswahl), während die bereits
        // erzeugte Auftragsbestätigung unverändert bleibt. Der Mail-Weg fängt das
        // vorher ab (siehe erstelleFreigabeBlockFuerDokument) — das hier ist die
        // Absicherung für alle übrigen Aufrufer.
        if (dok.isDigitalAngenommen())
        {
            throw new IllegalStateException(bereitsAngenommenMeldung(typZuBezeichnung(dok.getTyp())));
        }
        revokeAltePendingFreigaben(FreigabeQuellTyp.AUSGANGS_DOKUMENT, dok.getId());
        DokumentFreigabe freigabe = baseFreigabe(gueltigkeitTage);
        freigabe.setQuellTyp(FreigabeQuellTyp.AUSGANGS_DOKUMENT);
        freigabe.setQuellDokumentId(dok.getId());
        freigabe.setDokumentNummer(dok.getDokumentNummer());
        freigabe.setDokumentArt(typZuBezeichnung(dok.getTyp()));
        freigabe.setDokumentBetrag(dok.getBetragBrutto());
        freigabe.setDokumentDatei(pdfDateiname);

        String bauvorhaben = null;
        String kundeName = null;
        if (dok.getProjekt() != null)
        {
            bauvorhaben = dok.getProjekt().getBauvorhaben();
            if (dok.getProjekt().getKundenId() != null)
            {
                kundeName = dok.getProjekt().getKundenId().getName();
            }
        }
        else if (dok.getAnfrage() != null)
        {
            bauvorhaben = dok.getAnfrage().getBauvorhaben();
            if (dok.getAnfrage().getKunde() != null)
            {
                kundeName = dok.getAnfrage().getKunde().getName();
            }
        }
        if (kundeName == null && dok.getKunde() != null)
        {
            kundeName = dok.getKunde().getName();
        }

        freigabe.setBauvorhaben(bauvorhaben);
        freigabe.setKundeName(kundeName);
        freigabe.setKundeEmail(kundeEmail);

        // GoBD-/Tamper-Schutz: Positions-Stand, Netto-Basis und Umsatzsteuer zum Versand-Zeitpunkt
        // einfrieren. Wird das Dokument später bearbeitet, bleiben Ansicht, Alternativ-
        // Validierung und AB-Erzeugung an genau diesen Stand gebunden.
        freigabe.setPositionenSnapshot(dok.getPositionenJson());
        freigabe.setBasisNetto(dok.getBetragNetto());
        freigabe.setMwstSatz(dok.getMwstSatz());
        freigabe.setSteuerart(dok.getSteuerart());

        freigabe.setHashOriginal(berechneHashOriginal(freigabe));
        return repository.save(freigabe);
    }

    /** Ergebnis von {@link #entfernePdfAusFreigabe(String)}. */
    public enum PdfEntfernenErgebnis
    {
        ENTFERNT,
        UNBEKANNT,
        /** Freigabe ist noch offen oder angenommen – die PDF bleibt abrufbar. */
        NOCH_GUELTIG
    }

    /**
     * Nimmt einer abgelaufenen oder zurückgezogenen Freigabe ihre PDF weg, damit der Link
     * sie nicht mehr ausliefert. Wird von der Internetseite aufgerufen, wenn der Link
     * abgelaufen ist.
     *
     * <p>Die Datei selbst bleibt liegen: Sie ist die PDF des Dokuments im ERP (Ausgangs-
     * dokument bzw. Projekt-/Anfrage-Dokument) und gehört zu den Geschäftsunterlagen.
     * Offene und angenommene Freigaben bleiben unverändert – sonst könnte ein Aufruf dem
     * Kunden das Dokument vor der Annahme bzw. den Beleg der Annahme wegnehmen.</p>
     */
    @Transactional
    public PdfEntfernenErgebnis entfernePdfAusFreigabe(String uuid)
    {
        Optional<DokumentFreigabe> opt = findByUuidUndAktualisiereStatus(uuid);
        if (opt.isEmpty())
        {
            return PdfEntfernenErgebnis.UNBEKANNT;
        }
        DokumentFreigabe freigabe = opt.get();
        if (freigabe.getStatus() != FreigabeStatus.EXPIRED && freigabe.getStatus() != FreigabeStatus.REVOKED)
        {
            return PdfEntfernenErgebnis.NOCH_GUELTIG;
        }
        if (freigabe.getDokumentDatei() != null)
        {
            freigabe.setDokumentDatei(null);
            repository.save(freigabe);
        }
        return PdfEntfernenErgebnis.ENTFERNT;
    }

    /**
     * Erstellt einen Freigabe-Token für ein Dokument (per ID) und gibt den fertigen
     * HTML-Block zurück, der in die E-Mail-Vorlage eingebettet werden kann.
     * Sucht zuerst im neuen System (AusgangsGeschaeftsDokument), dann im alten.
     * Nur für Angebote und Auftragsbestätigungen – bei anderen Typen wird Optional.empty() zurückgegeben.
     */
    @Transactional
    public Optional<String> erstelleFreigabeBlockFuerDokument(Long dokumentId, boolean isAnfrage, String recipient, String pdfDateiname)
    {
        return erstelleFreigabeBlockFuerDokument(dokumentId, isAnfrage, recipient, pdfDateiname, DEFAULT_GUELTIGKEITS_TAGE);
    }

    /**
     * Wie {@link #erstelleFreigabeBlockFuerDokument(Long, boolean, String, String)},
     * aber mit individuell gewählter Gültigkeitsdauer in Tagen.
     * Werte außerhalb [1; 365] werden auf den Default zurückgesetzt.
     */
    @Transactional
    public Optional<String> erstelleFreigabeBlockFuerDokument(Long dokumentId, boolean isAnfrage, String recipient, String pdfDateiname, int gueltigkeitTage)
    {
        if (dokumentId == null) return Optional.empty();
        int tage = clampGueltigkeitTage(gueltigkeitTage);
        try
        {
            // Neues System: AusgangsGeschaeftsDokument (DocumentEditor)
            Optional<AusgangsGeschaeftsDokument> agdOpt = ausgangsGeschaeftsDokumentRepository.findById(dokumentId);
            if (agdOpt.isPresent())
            {
                AusgangsGeschaeftsDokument agd = agdOpt.get();
                if (!istAngebotOderABTyp(agd.getTyp())) return Optional.empty();
                // Bereits digital angenommen: Der Anwender darf das Dokument weiter per
                // Mail zusenden (Kunde will z.B. nochmal die PDF), aber ohne neuen
                // Annahme-Link. Statt des Buttons steht ein Hinweis auf die bestehende
                // Annahme in der Mail — sonst würde der Kunde zu einer zweiten,
                // widersprüchlichen Annahme desselben Vorgangs eingeladen.
                if (agd.isDigitalAngenommen())
                {
                    // Noch offene Links aus der Zeit vor der Annahme mit zurückziehen:
                    // sonst zeigt die öffentliche Freigabe-Seite dem Kunden weiterhin das
                    // Annahme-Formular und bricht erst beim Absenden ab — und die dort
                    // hinterlegte PDF bliebe abrufbar liegen.
                    revokeAltePendingFreigaben(FreigabeQuellTyp.AUSGANGS_DOKUMENT, agd.getId());
                    return Optional.of(buildBereitsAngenommenBlockHtml(
                            typZuBezeichnung(agd.getTyp()), findeAnnahmeZeitpunkt(agd.getId())));
                }
                DokumentFreigabe freigabe = erstelleFuerAusgangsGeschaeftsDokument(agd, recipient, pdfDateiname, tage);
                return Optional.of(buildFreigabeBlockHtml(buildPublicUrl(freigabe), typZuBezeichnung(agd.getTyp()), tage, freigabe.getAblaufDatum()));
            }

            // Fallback: altes System
            if (isAnfrage)
            {
                return anfrageDokumentRepository.findById(dokumentId)
                        .filter(d -> d instanceof AnfrageGeschaeftsdokument)
                        .filter(d -> istAngebotOderAB(((AnfrageGeschaeftsdokument) d).getGeschaeftsdokumentart()))
                        .map(d -> {
                            AnfrageGeschaeftsdokument gesDoc = (AnfrageGeschaeftsdokument) d;
                            String kundeName = gesDoc.getAnfrage() != null && gesDoc.getAnfrage().getKunde() != null
                                    ? gesDoc.getAnfrage().getKunde().getName() : null;
                            DokumentFreigabe freigabe = erstelleFuerAnfrage(gesDoc, kundeName, recipient, tage);
                            return buildFreigabeBlockHtml(buildPublicUrl(freigabe), gesDoc.getGeschaeftsdokumentart(), tage, freigabe.getAblaufDatum());
                        });
            }
            else
            {
                return projektDokumentRepository.findById(dokumentId)
                        .filter(d -> d instanceof ProjektGeschaeftsdokument)
                        .filter(d -> istAngebotOderAB(((ProjektGeschaeftsdokument) d).getGeschaeftsdokumentart()))
                        .map(d -> {
                            ProjektGeschaeftsdokument gesDoc = (ProjektGeschaeftsdokument) d;
                            String kundeName = gesDoc.getProjekt() != null && gesDoc.getProjekt().getKundenId() != null
                                    ? gesDoc.getProjekt().getKundenId().getName() : null;
                            DokumentFreigabe freigabe = erstelleFuerProjekt(gesDoc, kundeName, recipient, tage);
                            return buildFreigabeBlockHtml(buildPublicUrl(freigabe), gesDoc.getGeschaeftsdokumentart(), tage, freigabe.getAblaufDatum());
                        });
            }
        }
        catch (Exception e)
        {
            // Ohne Log ginge die Mail still ganz ohne Block raus — weder Annahme-Link
            // noch "bereits angenommen"-Hinweis — und niemand könnte nachvollziehen,
            // warum. Der Versand selbst soll trotzdem nicht scheitern.
            log.warn("Freigabe-Block für Dokument {} konnte nicht erzeugt werden: {}",
                    dokumentId, e.getMessage(), e);
            return Optional.empty();
        }
    }

    private static int clampGueltigkeitTage(int tage)
    {
        if (tage < MIN_GUELTIGKEITS_TAGE || tage > MAX_GUELTIGKEITS_TAGE) return DEFAULT_GUELTIGKEITS_TAGE;
        return tage;
    }

    private static boolean istAngebotOderABTyp(AusgangsGeschaeftsDokumentTyp typ)
    {
        // Angebote UND Nachtragsangebote bekommen einen digitalen Freigabe-Link:
        // beide sind Angebote an den Kunden, die er digital annehmen kann.
        // Auftragsbestätigungen werden vom Büro versendet, der Kunde stimmt nur dem
        // Angebot zu — die AB ist dessen Folge und braucht keine zweite Bestätigung.
        return typ == AusgangsGeschaeftsDokumentTyp.ANGEBOT
                || typ == AusgangsGeschaeftsDokumentTyp.NACHTRAGSANGEBOT;
    }

    private static String typZuBezeichnung(AusgangsGeschaeftsDokumentTyp typ)
    {
        if (typ == null) return "Dokument";
        return switch (typ)
        {
            case ANGEBOT -> "Angebot";
            case NACHTRAGSANGEBOT -> "Nachtragsangebot";
            case AUFTRAGSBESTAETIGUNG -> "Auftragsbestätigung";
            default -> typ.name();
        };
    }

    private static boolean istAngebotOderAB(String art)
    {
        if (art == null) return false;
        String lower = art.toLowerCase(Locale.GERMAN);
        return lower.contains("angebot") || lower.contains("auftragsbest");
    }

    /**
     * Lädt eine Freigabe anhand der UUID und aktualisiert den Status auf EXPIRED,
     * falls das Ablaufdatum überschritten ist.
     */
    @Transactional
    public Optional<DokumentFreigabe> findByUuidUndAktualisiereStatus(String uuid)
    {
        return repository.findByUuid(uuid).map(freigabe ->
        {
            if (freigabe.getStatus() == FreigabeStatus.PENDING && freigabe.istAbgelaufen())
            {
                freigabe.setStatus(FreigabeStatus.EXPIRED);
                repository.save(freigabe);
            }
            return freigabe;
        });
    }

    /**
     * Markiert eine Freigabe als digital akzeptiert. Speichert IP, User-Agent,
     * Vor-/Nachname der unterzeichnenden Person und berechnet einen
     * unveränderbaren Acceptance-Hash als Beweis.
     *
     * <p>Idempotent: Wiederholtes Akzeptieren derselben UUID liefert die bereits
     * gespeicherte Freigabe ohne Namens-, IP- oder Hash-Felder zu überschreiben —
     * der erste Klick ist beweisrelevant.</p>
     *
     * <p>Vorher muss der Bestätigungscode stimmen, den der Kunde per E-Mail bekommen hat
     * (siehe {@link FreigabeCodeService}). Prüfung und Annahme laufen in einer Transaktion
     * auf der gesperrten Zeile; ein falscher Code rollt nicht zurück, damit der
     * Fehlversuch gezählt bleibt.</p>
     *
     * @throws IllegalArgumentException wenn Vor- oder Nachname fehlen
     *         (Service-Check, der die DB-NULLABLE-Spalte zusätzlich absichert).
     * @throws FreigabeCodeException wenn der Code fehlt, falsch, abgelaufen oder gesperrt ist
     */
    @Transactional(noRollbackFor = FreigabeCodeException.class)
    public DokumentFreigabe akzeptiereMitCode(String uuid, String ip, String userAgent, String email,
                                              String vorname, String nachname, String unterzeichnerName,
                                              List<String> ausgewaehlteAlternativen, String code)
    {
        return akzeptiereMitCode(uuid, ip, userAgent, email, vorname, nachname, unterzeichnerName,
                ausgewaehlteAlternativen, code, FreigabeErklaerung.KEINE);
    }

    /**
     * Wie {@link #akzeptiereMitCode(String, String, String, String, String, String, String, List, String)},
     * speichert aber zusätzlich den Rechtsnachweis der Annahme: Zustimmung zum vorzeitigen Beginn,
     * Stand von Widerrufsbelehrung und Datenschutzerklärung, Wortlaut von Häkchen und Knopf.
     * Alles fließt in den Acceptance-Hash ein.
     *
     * <p>Wie oben rollt ein falscher Code nicht zurück, damit der Fehlversuch gezählt bleibt.</p>
     */
    @Transactional(noRollbackFor = FreigabeCodeException.class)
    public DokumentFreigabe akzeptiereMitCode(String uuid, String ip, String userAgent, String email,
                                              String vorname, String nachname, String unterzeichnerName,
                                              List<String> ausgewaehlteAlternativen, String code,
                                              FreigabeErklaerung erklaerung)
    {
        // Zeile sperren, bevor irgendetwas geprüft wird: Ein Doppelklick wartet hier auf
        // den ersten und sieht danach dessen Status (ACCEPTED → idempotent) bzw. dessen
        // Fehlversuch. findByUuid in akzeptiere liefert anschließend dieselbe Instanz.
        DokumentFreigabe freigabe = repository.findByUuidZumSperren(uuid)
                .orElseThrow(() -> new IllegalArgumentException(UNBEKANNTE_UUID_MESSAGE));

        // Nur offene Freigaben brauchen den Code. Eine schon angenommene liefert weiter
        // idempotent die erste Annahme (der Code ist dann bereits verbraucht), abgelaufene
        // und zurückgezogene scheitern in akzeptiere mit der gewohnten 410-Meldung.
        if (freigabe.getStatus() == FreigabeStatus.PENDING && !freigabe.istAbgelaufen())
        {
            freigabeCodeService.pruefeUndVerbrauche(freigabe, code);
        }
        return akzeptiere(uuid, ip, userAgent, email, vorname, nachname, unterzeichnerName,
                ausgewaehlteAlternativen, erklaerung);
    }

    /**
     * Annahme ohne Code-Prüfung – nur noch für {@link #akzeptiereMitCode} und Tests.
     * Bewusst nicht öffentlich, damit kein neuer Aufrufer den Bestätigungscode umgeht.
     */
    @Transactional
    DokumentFreigabe akzeptiere(String uuid, String ip, String userAgent, String email,
                                String vorname, String nachname, String unterzeichnerName)
    {
        return akzeptiere(uuid, ip, userAgent, email, vorname, nachname, unterzeichnerName, null);
    }

    /**
     * Wie {@link #akzeptiere(String, String, String, String, String, String, String)}, nimmt
     * aber zusätzlich die vom Kunden mitbeauftragten Alternativpositionen entgegen
     * ({@code ausgewaehlteAlternativen} = blockIds). Der Service validiert jede ID gegen die
     * tatsächlich optionalen Positionen des Quelldokuments, berechnet den verbindlichen
     * Brutto-Betrag selbst neu (Client-Betrag wird nie vertraut) und speichert Auswahl +
     * Betrag als Teil der Beweissicherung (fließen in den Acceptance-Hash ein). Die gewählten
     * Alternativen werden anschließend in der automatisch erzeugten Auftragsbestätigung zu
     * festen Positionen.
     *
     * <p>Ohne Code-Prüfung, deshalb nicht öffentlich – der Weg von außen ist
     * {@link #akzeptiereMitCode}.</p>
     */
    @Transactional
    DokumentFreigabe akzeptiere(String uuid, String ip, String userAgent, String email,
                                String vorname, String nachname, String unterzeichnerName,
                                List<String> ausgewaehlteAlternativen)
    {
        return akzeptiere(uuid, ip, userAgent, email, vorname, nachname, unterzeichnerName,
                ausgewaehlteAlternativen, FreigabeErklaerung.KEINE);
    }

    /** Wie oben, mit Rechtsnachweis der Annahme (siehe {@link FreigabeErklaerung}). */
    @Transactional
    DokumentFreigabe akzeptiere(String uuid, String ip, String userAgent, String email,
                                String vorname, String nachname, String unterzeichnerName,
                                List<String> ausgewaehlteAlternativen, FreigabeErklaerung erklaerung)
    {
        DokumentFreigabe freigabe = repository.findByUuid(uuid)
                .orElseThrow(() -> new IllegalArgumentException(UNBEKANNTE_UUID_MESSAGE));

        if (freigabe.getStatus() == FreigabeStatus.ACCEPTED)
        {
            // Idempotenz: erster Klick bleibt der Beweis — Namen/IP/Hash unverändert.
            return freigabe;
        }
        if (freigabe.getStatus() != FreigabeStatus.PENDING)
        {
            throw new IllegalStateException("Freigabe ist nicht mehr gültig: " + freigabe.getStatus());
        }
        if (freigabe.istAbgelaufen())
        {
            freigabe.setStatus(FreigabeStatus.EXPIRED);
            repository.save(freigabe);
            throw new IllegalStateException("Freigabe ist abgelaufen");
        }
        // Der Vorgang selbst kann nur einmal angenommen werden. Greift für Links, die
        // vor dieser Absicherung verschickt wurden und noch in Postfächern liegen:
        // eine zweite Annahme hinge sonst mit eigenem Unterzeichner, eigener IP und
        // eigener Alternativ-Auswahl neben der ersten, ohne dass die längst erzeugte
        // Auftragsbestätigung das noch abbilden würde.
        //
        // Geprüft wird über die Freigabe-Historie — das gilt quelltyp-übergreifend und
        // deckt damit auch das alte Anfrage-/Projekt-Dokumentsystem ab, das gar kein
        // digitalAngenommen-Flag kennt. Das Flag wird zusätzlich geprüft, weil es auch
        // ohne eigene akzeptierte Freigabe gesetzt sein kann (z.B. bei der automatisch
        // erzeugten Auftragsbestätigung, die die Annahme des Angebots erbt).
        if (hatBereitsAkzeptierteFreigabe(freigabe) || istQuelleDigitalAngenommen(freigabe))
        {
            throw new IllegalStateException(bereitsAngenommenMeldung(freigabe.getDokumentArt()));
        }

        String vornameNorm = normalisiereName(vorname);
        String nachnameNorm = normalisiereName(nachname);
        String anzeigeName = normalisiereName(unterzeichnerName);
        if (vornameNorm == null || vornameNorm.isBlank() || nachnameNorm == null || nachnameNorm.isBlank())
        {
            // Service-Check: neue Akzeptanzen müssen den Namen tragen, auch wenn die
            // DB-Spalte aus Altbestand-Gründen NULLABLE ist.
            throw new IllegalArgumentException("Vor- und Nachname sind für die digitale Annahme erforderlich.");
        }
        if (anzeigeName == null || anzeigeName.isBlank())
        {
            anzeigeName = (vornameNorm + " " + nachnameNorm).trim();
        }

        // Vom Kunden mitbeauftragte Alternativen serverseitig auflösen und verbindlichen
        // Betrag neu berechnen — BEVOR der Acceptance-Hash gebildet wird, damit Auswahl und
        // Betrag in die unveränderbare Beweissicherung einfließen.
        AlternativAuswahl auswahl = loeseAlternativAuswahl(freigabe, ausgewaehlteAlternativen);

        LocalDateTime jetzt = LocalDateTime.now();
        freigabe.setStatus(FreigabeStatus.ACCEPTED);
        freigabe.setAkzeptiertAm(jetzt);
        freigabe.setAkzeptiertIp(ip);
        freigabe.setAkzeptiertUserAgent(userAgent);
        freigabe.setAkzeptiertEmail(email);
        freigabe.setUnterzeichnerVorname(vornameNorm);
        freigabe.setUnterzeichnerNachname(nachnameNorm);
        freigabe.setUnterzeichnerName(anzeigeName);
        freigabe.setAkzeptierteAlternativen(auswahl.json());
        freigabe.setAkzeptierterBetrag(auswahl.betragBrutto());
        // Rechtsnachweis (V423) VOR dem Hash setzen – er gehört zur unveränderbaren Beweissicherung.
        FreigabeErklaerung nachweis = (erklaerung == null ? FreigabeErklaerung.KEINE : erklaerung).bereinigt();
        freigabe.setVorzeitigerBeginn(nachweis.vorzeitigerBeginn());
        freigabe.setWiderrufStand(nachweis.widerrufStand());
        freigabe.setDatenschutzStand(nachweis.datenschutzStand());
        freigabe.setBestaetigungText(pruefeBestaetigungText(freigabe, nachweis.bestaetigungText()));
        freigabe.setKnopfText(nachweis.knopfText());
        // Wortlaut nur zusammen mit der Entscheidung: allein wäre er kein Nachweis von irgendetwas.
        freigabe.setVorzeitigerBeginnText(nachweis.vorzeitigerBeginn() == null ? null : nachweis.vorzeitigerBeginnText());
        freigabe.setHashAcceptance(berechneHashAcceptance(freigabe, ip, email, jetzt));
        DokumentFreigabe saved = repository.save(freigabe);

        // Push-Notification an alle registrierten Geräte (Büro), damit jemand sofort
        // sieht, dass der Kunde digital angenommen hat. Format: "Freigabe eingegangen
        // von <Unterzeichner> für <Kunde>" — Unterzeichner ist die konkret klickende
        // Person, Kunde der Stammdatensatz (bei Firmenkunden i.d.R. unterschiedlich).
        try {
            String art = saved.getDokumentArt() == null ? "Dokument" : saved.getDokumentArt();
            String kunde = saved.getKundeName() == null || saved.getKundeName().isBlank()
                    ? (saved.getKundeEmail() == null ? "Ein Kunde" : saved.getKundeEmail())
                    : saved.getKundeName();
            String unterzeichner = saved.getUnterzeichnerName() == null || saved.getUnterzeichnerName().isBlank()
                    ? null : saved.getUnterzeichnerName();
            String body = unterzeichner != null
                    ? "Freigabe eingegangen von " + unterzeichner + " für " + kunde
                        + " — " + art + " " + saved.getDokumentNummer() + " digital angenommen."
                    : kunde + " hat " + art + " " + saved.getDokumentNummer() + " digital angenommen.";
            String beginn = FreigabeArbeitsbeginn.hinweisFuersBuero(saved);
            if (beginn != null) body = body + " " + beginn;
            // Klick auf den Push oeffnet die Mobile-PWA-Projekteseite, weil mit der
            // Annahme die Anfrage zum Projekt wird (siehe erzeugeAutoAuftragsbestaetigungWennAngebot).
            webPushService.notifyFreigabeAnnahme(art + " angenommen", body, "/zeiterfassung/projekte");
        } catch (Exception ignored) {
            // Push-Probleme dürfen die Annahme nie blockieren
        }

        // Auto-Auftragsbestätigung: Hat der Kunde ein Angebot angenommen, erzeugen wir
        // direkt eine Auftragsbestätigung als Folgedokument (mit den geerbten Positionen
        // und den ABS-Standard-Textbausteinen). Fehler dürfen die Annahme nicht blockieren.
        try {
            erzeugeAutoAuftragsbestaetigungWennAngebot(saved, auswahl.idSet());
        } catch (Exception e) {
            // AB-Erstellung darf die (bereits gespeicherte) Annahme nie blockieren — aber
            // mit Stacktrace loggen: schlägt sie fehl, fehlt sonst still die AB inkl. der
            // mitbeauftragten Alternativen.
            log.warn("Auto-Auftragsbestätigung nach digitaler Annahme fehlgeschlagen (Freigabe {})",
                    saved.getUuid(), e);
        }
        return saved;
    }

    /**
     * Aufgelöste, validierte Alternativ-Auswahl eines Kunden.
     *
     * @param ids         gültige blockIds (sortiert, dedupliziert)
     * @param idSet       dieselben IDs als Set für Lookups
     * @param betragBrutto verbindlicher Brutto-Endbetrag inkl. gewählter Alternativen
     *                     ({@code null}, wenn keine Alternativen gewählt wurden)
     * @param json        JSON-Array der IDs für die Persistenz ({@code null} wenn leer)
     */
    private record AlternativAuswahl(List<String> ids, Set<String> idSet, BigDecimal betragBrutto, String json)
    {
        static final AlternativAuswahl LEER = new AlternativAuswahl(List.of(), Set.of(), null, null);
    }

    /**
     * Validiert die vom Kunden gewählten Alternativ-blockIds gegen die tatsächlich optionalen
     * Positionen des Quelldokuments und berechnet den verbindlichen Brutto-Endbetrag neu.
     * Greift nur für AUSGANGS_DOKUMENT-Freigaben; alle übrigen liefern {@link AlternativAuswahl#LEER}.
     */
    private AlternativAuswahl loeseAlternativAuswahl(DokumentFreigabe freigabe, List<String> angefragt)
    {
        if (freigabe.getQuellTyp() != FreigabeQuellTyp.AUSGANGS_DOKUMENT
                || freigabe.getQuellDokumentId() == null)
        {
            return AlternativAuswahl.LEER;
        }
        // Die Leer-Pruefung steht bewusst NICHT hier: eine leere Auswahl muss erst
        // gegen die Pflichtgruppen laufen (siehe unten), sonst koennte ein
        // manipulierter Client die Pflichtwahl schlicht weglassen.
        List<String> gewaehlteIds = angefragt != null ? angefragt : List.of();

        // Gegen den Snapshot vom Versand-Zeitpunkt rechnen (GoBD/Tamper) — nur Alt-Freigaben
        // ohne Snapshot greifen ersatzweise auf das Live-Dokument zurück.
        String json = freigabe.getPositionenSnapshot();
        BigDecimal basisNetto = freigabe.getBasisNetto();
        BigDecimal eingefrorenerSatz = freigabe.getMwstSatz();
        Steuerart eingefroreneArt = freigabe.getSteuerart();
        AusgangsGeschaeftsDokument dok = null;
        if (json == null)
        {
            dok = ausgangsGeschaeftsDokumentRepository
                    .findById(freigabe.getQuellDokumentId()).orElse(null);
            if (dok == null || dok.getPositionenJson() == null)
            {
                return AlternativAuswahl.LEER;
            }
            json = dok.getPositionenJson();
            basisNetto = dok.getBetragNetto();
            eingefrorenerSatz = null;
            eingefroreneArt = null;
        }

        // Tamper-Schutz: nur IDs übernehmen, die im Snapshot tatsächlich als optionale
        // (alternative) SERVICE-Position existieren. Unbekanntes/Manipuliertes wird verworfen.
        Set<String> erlaubt = ausgangsGeschaeftsDokumentService.sammleOptionaleAlternativIds(json);
        List<String> gueltig = gewaehlteIds.stream()
                .filter(erlaubt::contains)
                .distinct()
                .sorted()
                .toList();

        // Pflichtwahl pruefen, BEVOR eine leere Auswahl als "keine Alternativen" durchgeht.
        // Sonst koennte ein manipulierter Client die teure Variante einfach weglassen und
        // die Annahme trotzdem durchbringen.
        Map<String, Set<String>> gruppen = ausgangsGeschaeftsDokumentService.sammleAlternativGruppen(json);
        if (!gruppen.isEmpty())
        {
            Set<String> gewaehlt = new HashSet<>(gueltig);
            for (Map.Entry<String, Set<String>> eintrag : gruppen.entrySet())
            {
                long treffer = eintrag.getValue().stream().filter(gewaehlt::contains).count();
                if (treffer == 0)
                {
                    throw new IllegalArgumentException(
                            "Bitte wählen Sie eine Variante für: " + eintrag.getKey());
                }
                if (treffer > 1)
                {
                    throw new IllegalArgumentException(
                            "Für \"" + eintrag.getKey() + "\" ist nur eine Variante zulässig.");
                }
            }
        }

        if (gueltig.isEmpty())
        {
            return AlternativAuswahl.LEER;
        }

        Set<String> idSet = new HashSet<>(gueltig);
        // Verbindlicher Betrag = Snapshot-Basis (betragNetto ohne Optionale, vom Frontend per
        // calculateNetto gerechnet) + Delta der gewählten Alternativen (gleiche Top-Level+
        // 1-Ebene-Traversierung inkl. Rabatt).
        BigDecimal basis = basisNetto != null ? basisNetto : BigDecimal.ZERO;
        BigDecimal deltaNetto = ausgangsGeschaeftsDokumentService
                .summeAusgewaehlterAlternativenNetto(json, idSet);
        BigDecimal nettoGesamt = basis.add(deltaNetto);
        BigDecimal bruttoGesamt = SteuerRechnung.brutto(nettoGesamt,
                DokumentSteuer.angenommen(eingefroreneArt, eingefrorenerSatz, dok).satz());

        String auswahlJson;
        try
        {
            auswahlJson = OBJECT_MAPPER.writeValueAsString(gueltig);
        }
        catch (Exception e)
        {
            log.warn("Konnte gewählte Alternativen nicht serialisieren: {}", e.getMessage());
            auswahlJson = null;
        }
        return new AlternativAuswahl(gueltig, idSet, bruttoGesamt, auswahlJson);
    }

    /**
     * Kundensichere Positions-Ansicht einer Freigabe für die öffentliche Freigabe-Seite:
     * die HTML-Positionen des Quelldokuments samt Basisbeträgen und MwSt-Satz, damit das
     * Frontend Alternativen als Checkboxen rendern und die Endsumme live berechnen kann.
     * Liefert {@code null}, wenn die Freigabe kein positionsführendes Dokument referenziert
     * (z.B. Alt-Freigaben des Anfrage-/Projekt-Dokumentsystems).
     */
    @Transactional(readOnly = true)
    public FreigabePositionsAnsicht ladePositionsAnsicht(DokumentFreigabe f)
    {
        if (f == null || f.getQuellTyp() != FreigabeQuellTyp.AUSGANGS_DOKUMENT || f.getQuellDokumentId() == null)
        {
            return null;
        }
        // Snapshot vom Versand-Zeitpunkt bevorzugen; Fallback auf das Live-Dokument nur für
        // Alt-Freigaben (vor V326), die noch keinen Snapshot tragen.
        String json = f.getPositionenSnapshot();
        BigDecimal basisNetto = f.getBasisNetto();
        BigDecimal basisBrutto = f.getDokumentBetrag();
        BigDecimal mwst = f.getMwstSatz();
        Steuerart steuerart = f.getSteuerart();
        AusgangsGeschaeftsDokument dok = null;
        if (json == null)
        {
            dok = ausgangsGeschaeftsDokumentRepository
                    .findById(f.getQuellDokumentId()).orElse(null);
            if (dok == null || dok.getPositionenJson() == null)
            {
                return null;
            }
            json = dok.getPositionenJson();
            basisNetto = dok.getBetragNetto();
            basisBrutto = dok.getBetragBrutto();
            mwst = dok.getMwstSatz();
            // Gezeigt wird das Dokument von heute, also auch seine Steuerart
            steuerart = dok.getSteuerart();
        }
        List<FreigabePositionDto> positionen = ausgangsGeschaeftsDokumentService.baueKundenPositionen(json);
        if (positionen == null)
        {
            return null;
        }
        if (dok == null && steuerart == null && mwst != null && mwst.signum() == 0)
        {
            // Alt-Freigabe: Warum 0 %? Das weiß nur das Dokument (Kleinunternehmer oder Altbestand ohne Hinweis)
            dok = ausgangsGeschaeftsDokumentRepository.findById(f.getQuellDokumentId()).orElse(null);
        }
        boolean hatAlternativen = !ausgangsGeschaeftsDokumentService
                .sammleOptionaleAlternativIds(json).isEmpty();
        BigDecimal mwstProzent = mwst != null ? mwst.multiply(new BigDecimal("100")) : null;
        // Pauschalrabatt mitgeben: basisNetto/basisBrutto sind bereits rabattiert, aber
        // die Positionen darunter stehen zum vollen Preis. Ohne die Rabattzeile sieht der
        // Kunde eine unerklaerte Differenz zwischen Positionssumme und Gesamtbetrag.
        BigDecimal globalRabattProzent =
                PositionenNetto.globalRabattProzent(json);
        return new FreigabePositionsAnsicht(positionen, basisNetto, basisBrutto, mwstProzent,
                DokumentSteuer.angenommen(steuerart, mwst, dok).hinweis(), hatAlternativen, globalRabattProzent);
    }

    /**
     * Kundensichere Positions-Ansicht inkl. Basisbeträge, MwSt-Satz und Steuerhinweis
     * (Kleinunternehmer, § 13b UStG; sonst {@code null}) für die Freigabe-Seite.
     */
    public record FreigabePositionsAnsicht(List<FreigabePositionDto> positionen, BigDecimal basisNetto,
                                           BigDecimal basisBrutto, BigDecimal mwstProzent, String steuerHinweis,
                                           boolean hatAlternativen, BigDecimal globalRabattProzent) {}

    /**
     * Wenn die akzeptierte Freigabe zu einem AusgangsGeschaeftsDokument vom Typ ANGEBOT gehört
     * und noch keine Auftragsbestätigung als Nachfolger existiert, wird automatisch eine
     * Auftragsbestätigung als Folgedokument erstellt. Inhalt, Positionen, Kunde und Projekt
     * werden vom Angebot geerbt; Standard-Textbausteine werden beim Typwechsel ausgetauscht.
     *
     * <p>Hängt das Angebot noch an einer Anfrage (kein Projekt), wird die Anfrage VOR der
     * AB-Erzeugung in ein neues Projekt überführt — analog zu „Von Anfrage übernehmen" im
     * ProjektEditor. Damit ist die {@code PROJEKTNUMMER} bei der AB-Erzeugung bereits
     * verfügbar und wird in PDF- und E-Mail-Platzhaltern korrekt aufgelöst.</p>
     */
    private void erzeugeAutoAuftragsbestaetigungWennAngebot(DokumentFreigabe freigabe, Set<String> ausgewaehlteAlternativen)
    {
        if (freigabe.getQuellTyp() != FreigabeQuellTyp.AUSGANGS_DOKUMENT) return;
        Long angebotId = freigabe.getQuellDokumentId();
        if (angebotId == null) return;

        AusgangsGeschaeftsDokument angebot = ausgangsGeschaeftsDokumentRepository.findById(angebotId).orElse(null);
        if (angebot == null) return;
        // Angebot UND Nachtragsangebot lösen bei digitaler Annahme dieselbe Folgekette aus
        // (digitalAngenommen + automatische Auftragsbestätigung als Nachfolger).
        if (angebot.getTyp() != AusgangsGeschaeftsDokumentTyp.ANGEBOT
                && angebot.getTyp() != AusgangsGeschaeftsDokumentTyp.NACHTRAGSANGEBOT) return;

        // Angebot wird mit der Annahme verbindlich → sperren.
        if (!angebot.isDigitalAngenommen())
        {
            angebot.setDigitalAngenommen(true);
            angebot = ausgangsGeschaeftsDokumentRepository.save(angebot);
            // GoBD-Audit: rechtsverbindlicher Akt — Hash-Kette schützt das Annahmedatum.
            ausgangsGeschaeftsDokumentAuditService.protokolliereDigitaleAnnahme(angebot, freigabe.getAkzeptiertIp(),
                    annahmeNachweisFuerVerlauf(freigabe, false, mitbeauftragteAlternativen(freigabe)));
        }

        // Kein doppeltes Erzeugen: Hat das Angebot bereits eine Auftragsbestätigung als Nachfolger,
        // tun wir nichts.
        if (angebot.getNachfolger() != null && angebot.getNachfolger().stream()
                .anyMatch(n -> n.getTyp() == AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG && !n.isStorniert()))
        {
            return;
        }

        // Auto-Projekt anlegen, BEVOR die AB erzeugt wird. Sonst wäre {{PROJEKTNUMMER}}
        // im PDF und in der E-Mail leer/„—". Das Angebot wird dabei vom Anfrage- aufs
        // Projekt-Konto migriert (siehe AusgangsGeschaeftsDokumentService.migrateFromAnfrageToProjekt),
        // wodurch die anschließend erzeugte AB das Projekt automatisch vom Vorgänger erbt.
        if (angebot.getAnfrage() != null && angebot.getProjekt() == null)
        {
            Long anfrageId = angebot.getAnfrage().getId();
            erzeugeAutoProjektAusAnfrage(anfrageId);
            // Reload: Angebot ist nun am Projekt, Anfrage gelöscht.
            angebot = ausgangsGeschaeftsDokumentRepository.findById(angebotId).orElse(angebot);
        }

        // Zweiter, frischer Blick auf die Nachfolger: Der Check oben liest die
        // Lazy-Relation, die den Stand vor dem Reload abbilden kann. erstellen()
        // lehnt eine zweite aktive AB inzwischen mit IllegalStateException ab —
        // die würde hier die ganze Transaktion zurückrollen und damit die eben
        // gespeicherte digitale Annahme des Kunden mitreißen. Lieber still
        // aussteigen: Die AB, um die es geht, existiert ja bereits.
        boolean abBereitsVorhanden = ausgangsGeschaeftsDokumentRepository
                .findByVorgaengerIdOrderByErstelltAmAsc(angebotId).stream()
                .anyMatch(n -> n.getTyp() == AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG
                        && !n.isStorniert());
        if (abBereitsVorhanden)
        {
            return;
        }

        AusgangsGeschaeftsDokumentErstellenDto dto = new AusgangsGeschaeftsDokumentErstellenDto();
        dto.setTyp(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG);
        dto.setVorgaengerId(angebotId);
        // Datum/Betreff/Inhalt werden vom Service aus dem Vorgänger geerbt.
        // Standard-Textbausteine werden beim Typwechsel auf AB getauscht.

        // Hat der Kunde Alternativen mitbeauftragt, werden sie in der AB zu festen Positionen:
        // wir reichen ein explizit aufbereitetes positionenJson + den neuen Betrag mit. Basis
        // ist der Freigabe-Snapshot (NICHT das ggf. zwischenzeitlich bearbeitete Live-Angebot),
        // sodass die AB genau das abbildet, was der Kunde gesehen und angenommen hat. Ohne
        // Alternativen bleibt alles wie bisher (Service erbt Positionen/Textbausteine selbst).
        String snapshotJson = freigabe.getPositionenSnapshot() != null
                ? freigabe.getPositionenSnapshot() : angebot.getPositionenJson();
        // Auch ohne gewählte Alternativen aufbereiten: abgelehnte Zusatzpositionen
        // dürfen nicht in die verbindliche AB durchrutschen.
        boolean hatWahlpositionen = snapshotJson != null
                && !ausgangsGeschaeftsDokumentService.sammleOptionaleAlternativIds(snapshotJson).isEmpty();
        if (hatWahlpositionen)
        {
            Set<String> gewaehlt = ausgewaehlteAlternativen != null ? ausgewaehlteAlternativen : Set.of();
            String basisJson = ausgangsGeschaeftsDokumentService.bereitePositionenFuerTypwechsel(snapshotJson);
            String mergedJson = ausgangsGeschaeftsDokumentService
                    .markiereAlternativenAlsBeauftragt(basisJson, gewaehlt);
            dto.setPositionenJson(mergedJson);

            BigDecimal basisNetto = freigabe.getBasisNetto() != null ? freigabe.getBasisNetto()
                    : (angebot.getBetragNetto() != null ? angebot.getBetragNetto() : BigDecimal.ZERO);
            BigDecimal deltaNetto = ausgangsGeschaeftsDokumentService
                    .summeAusgewaehlterAlternativenNetto(snapshotJson, gewaehlt);
            dto.setBetragNetto(basisNetto.add(deltaNetto));
        }
        else
        {
            // Ohne Wahlpositionen erbt die AB die Positionen des Angebots – den Betrag aber nicht.
            // Ohne ihn stünde im GoBD-Verlauf der Annahme kein Betrag („–“), und der Auftragspreis
            // des Projekts zählte die AB als 0. Bewusst der Betrag des aktuellen Angebots (nicht
            // freigabe.getBasisNetto()): erstellen() übernimmt auch dessen aktuelle Positionen.
            BigDecimal netto = angebot.getBetragNetto() != null ? angebot.getBetragNetto()
                    : PositionenNetto.ausJson(angebot.getPositionenJson());
            dto.setBetragNetto(netto);
        }

        AusgangsGeschaeftsDokument ab = ausgangsGeschaeftsDokumentService.erstelleZuAngenommenemPreis(dto,
                DokumentSteuer.angenommen(freigabe.getSteuerart(), freigabe.getMwstSatz(), angebot));

        // Standard-Vor-/Nachtexte des Angebots gegen die der Auftragsbestätigung
        // tauschen. Der Typwechsel in erstellen() hat die Angebots-Texte nur
        // entfernt; das Nachladen übernimmt sonst der DocumentEditor beim Öffnen —
        // was hier nie passiert, weil die AB gleich darunter digital angenommen
        // und damit gesperrt wird. Ohne diesen Schritt bestünde die AB dauerhaft
        // nur aus Leistungen (kein Anschreiben, keine Schlussformel).
        // Muss VOR dem Sperren laufen und ist bewusst synchron: das Dokument soll
        // auch dann vollständig sein, wenn der Mailversand später scheitert.
        if (ab != null)
        {
            autoAuftragsbestaetigungVersandService.materialisiereStandardtexte(ab.getId());
        }

        // Auftragsbestätigung ist das verbindliche Folgedokument der Annahme — direkt sperren.
        if (ab != null && !ab.isDigitalAngenommen())
        {
            ab.setDigitalAngenommen(true);
            ab = ausgangsGeschaeftsDokumentRepository.save(ab);
            // GoBD-Audit: AB ist rechtlich Folge der Angebotsannahme; spiegeln wir
            // im Audit, damit Prüfer den vollständigen Annahme-Vorgang nachvollziehen kann.
            ausgangsGeschaeftsDokumentAuditService.protokolliereDigitaleAnnahme(ab, freigabe.getAkzeptiertIp(),
                    annahmeNachweisFuerVerlauf(freigabe, true, mitbeauftragteAlternativen(freigabe)));
        }

        // Auto-Versand der AB als PDF-Mail an den Kunden (Issue #55) — asynchron
        // NACH dem Commit der Annahme-Transaktion. Gruende: (a) SMTP-Latenz darf
        // die Antwort an den annehmenden Kunden nicht blockieren, (b) die
        // Archivierung der Mail im E-Mail-Center schreibt in die email-Tabelle,
        // auf der der parallel laufende IMAP-Import-Job Locks halten kann
        // (Lock wait timeout, gleiches Muster wie beim Webseiten-Funnel in
        // AnfrageFunnelService) — das darf die bereits gespeicherte Annahme nie
        // kippen. versendeNachAnnahme laedt AB + Freigabe frisch, weil die
        // Entities dieses Requests nach dem Commit detached sind. Empfaenger
        // kommt bevorzugt aus der Freigabe, sonst aus der Kundentabelle
        // (siehe ermittleAutoVersandEmpfaenger).
        if (ab != null)
        {
            String empfaenger = ermittleAutoVersandEmpfaenger(freigabe, ab);
            if (empfaenger != null && !empfaenger.isBlank()
                    && TransactionSynchronizationManager.isSynchronizationActive())
            {
                final Long abId = ab.getId();
                final String freigabeUuid = freigabe.getUuid();
                final String empfaengerFinal = empfaenger;
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization()
                {
                    @Override
                    public void afterCommit()
                    {
                        try
                        {
                            taskExecutor.execute(() ->
                            {
                                try
                                {
                                    autoAuftragsbestaetigungVersandService
                                            .versendeNachAnnahme(abId, empfaengerFinal, freigabeUuid);
                                }
                                catch (Exception e)
                                {
                                    // Letzte Verteidigungslinie im Hintergrund-Thread — sonst
                                    // verschwindet der Fehler im Default-Handler des Executors.
                                    log.error("Auto-AB-Versand nach Annahme fehlgeschlagen (abId={}): {}",
                                            abId, e.getMessage(), e);
                                }
                            });
                        }
                        catch (Exception e)
                        {
                            // z.B. RejectedExecutionException bei voller Executor-Queue:
                            // darf nicht aus afterCommit propagieren, sonst sieht der
                            // Kunde einen Fehler, obwohl seine Annahme laengst committed ist.
                            log.error("Auto-AB-Versand-Task konnte nicht gestartet werden (abId={}): {}",
                                    abId, e.getMessage(), e);
                        }
                    }
                });
            }
            else if (empfaenger != null && !empfaenger.isBlank())
            {
                // Kein TX-Kontext (im Annahme-Flow eigentlich unmoeglich) —
                // synchron versenden, damit die Mail nicht stillschweigend entfaellt.
                log.warn("Auto-AB-Versand ohne aktive TX-Synchronisation — versende synchron (abId={})", ab.getId());
                try
                {
                    autoAuftragsbestaetigungVersandService.versende(ab, empfaenger, freigabe);
                }
                catch (Exception ignored) { /* Versand-Fehler werden im Service geloggt */ }
            }
            else
            {
                // Weder die Freigabe noch die Kundentabelle (Fallback, siehe
                // ermittleAutoVersandEmpfaenger) liefern eine Adresse. Die AB existiert
                // bereits (siehe oben) und bleibt ohne manuelles Zutun unversendet liegen —
                // das muss sichtbar sein, sonst faellt es erst auf, wenn der Kunde nach der
                // AB fragt (Issue: Auto-AB-Versand ohne jedes Log verschwunden, weil weder
                // Freigabe noch Kunde eine E-Mail-Adresse hatten).
                log.warn("Auto-AB-Versand übersprungen: keine Adresse in Freigabe UND Kunde "
                        + "hinterlegt für AB {}", ab.getDokumentNummer());
            }
        }
    }

    /**
     * Ermittelt die Empfänger-Adresse für den automatischen AB-Versand. Bevorzugt die in der
     * Freigabe hinterlegte Adresse. Die stammt aus dem "An:"-Feld, das beim Öffnen des
     * Versand-Dialogs mit der zu diesem Zeitpunkt in Anfrage/Projekt/Kunde hinterlegten Adresse
     * vorbelegt wird ({@link #erstelleFreigabeBlockFuerDokument} übernimmt diesen Wert 1:1) —
     * wurde dort keine Adresse eingetragen (weil Anfrage/Projekt/Kunde beim Versand keine E-Mail
     * hatten), bleibt die Freigabe leer. Fällt in diesem Fall auf den am Dokument verknüpften
     * Kunden zurück (jedes AusgangsGeschaeftsDokument hat einen, siehe
     * {@link AusgangsGeschaeftsDokument#getKunde()} — "Adresse kommt immer aus Kunde, nicht aus
     * Projekt/Anfrage"), damit die bereits erzeugte AB nicht lautlos ohne Versand liegen bleibt.
     * Hat der Anwender den Vorschlag im Dialog auf eine andere Adresse geändert, steht nach dem
     * Versand die tatsächlich verwendete in der Freigabe ({@link FreigabeEmpfaengerService}).
     */
    private String ermittleAutoVersandEmpfaenger(DokumentFreigabe freigabe, AusgangsGeschaeftsDokument ab)
    {
        String empfaenger = freigabe.getKundeEmail();
        if (empfaenger != null && !empfaenger.isBlank())
        {
            return empfaenger;
        }
        if (ab.getKunde() != null && ab.getKunde().getKundenEmails() != null)
        {
            return ab.getKunde().getKundenEmails().stream()
                    .filter(e -> e != null && !e.isBlank())
                    .findFirst()
                    .orElse(null);
        }
        return null;
    }

    /**
     * Legt analog zum „Von Anfrage übernehmen"-Flow im ProjektEditor automatisch ein Projekt
     * aus einer Anfrage an, wenn der Kunde das Angebot digital angenommen hat.
     *
     * <p>Übernommen werden:
     * <ul>
     *   <li>Bauvorhaben, Kunde, Kundennummer (aus der Anfrage)</li>
     *   <li>Projekt-Adresse aus {@code Anfrage.projektStrasse/Plz/Ort}</li>
     *   <li>Produktkategorien-Mapping aus den Leistungen des Angebots/der AB
     *       (siehe {@link AusgangsGeschaeftsDokumentService#berechneKategorieVorschlagFuerAnfrage})</li>
     *   <li>Alle Anfrage-Dokumente, Notizen, E-Mails und das Angebot selbst
     *       (über {@link ProjektManagementService#erstelleProjekt})</li>
     * </ul>
     * Auftragsnummer wird automatisch vergeben, Projektart standardmäßig {@code PAUSCHAL}.
     */
    private void erzeugeAutoProjektAusAnfrage(Long anfrageId)
    {
        if (anfrageId == null) return;
        Anfrage anfrage = anfrageRepository.findById(anfrageId).orElse(null);
        if (anfrage == null) return;

        ProjektErstellenDto dto = new ProjektErstellenDto();
        dto.setAnfrageIds(List.of(anfrageId));
        LocalDate heute = LocalDate.now();
        dto.setAnlegedatum(heute);
        // Auftragsnummer nach der Einstellung des Betriebs. Ist nach eigenem Muster gerade keine möglich,
        // gilt die mitgelieferte: Die Annahme des Kunden darf nie an der Nummer scheitern.
        if (auftragsNummern.automatischMoeglich(heute, NummernKunde.von(anfrage.getKunde()))) {
            dto.setAuftragsnummerAutomatisch(true);
        } else {
            Long kundeIdFuerNummer = anfrage.getKunde() != null ? anfrage.getKunde().getId() : null;
            dto.setAuftragsnummer(auftragsNummern.standard(heute, kundeIdFuerNummer).auftragsnummer());
        }
        dto.setProjektArt("PAUSCHAL");

        // Produktkategorien-Mapping aus Angebot/AB ableiten — gleiche Logik wie
        // /api/anfragen/{id}/produktkategorien-vorschlag im ProjektErstellenModal.
        List<KategorieVorschlagDto> vorschlaege =
                ausgangsGeschaeftsDokumentService.berechneKategorieVorschlagFuerAnfrage(anfrageId);
        if (vorschlaege != null && !vorschlaege.isEmpty())
        {
            List<ProjektProduktkategorieErfassenDto> kategorien = new ArrayList<>();
            for (KategorieVorschlagDto v : vorschlaege)
            {
                ProjektProduktkategorieErfassenDto pp = new ProjektProduktkategorieErfassenDto();
                pp.setProduktkategorieID(v.getKategorieId());
                pp.setMenge(v.getMenge());
                kategorien.add(pp);
            }
            dto.setProduktkategorien(kategorien);
        }

        try
        {
            projektManagementService.erstelleProjekt(
                    dto,
                    anfrage.getProjektStrasse(),
                    anfrage.getProjektPlz(),
                    anfrage.getProjektOrt(),
                    null, null, null);
        }
        catch (Exception e)
        {
            // Stacktrace mitloggen, damit z.B. DataIntegrityViolationException bei einer
            // Auftragsnummer-Race-Kollision (UNIQUE-Constraint) sichtbar wird und nicht
            // stillschweigend untergeht.
            log.warn("Auto-Projektanlage aus Anfrage {} fehlgeschlagen", anfrageId, e);
        }
    }

    /**
     * Lädt den Audit-Trail einer akzeptierten Freigabe für ein einzelnes Quell-Dokument.
     * Wird vom Frontend on-demand beim Klick auf den „Angenommen"-Badge geladen, damit
     * die rechtlich relevanten Beweisdaten (E-Mail, IP, Zeitstempel, Hash) nicht in
     * der Listenansicht mitgeladen werden müssen.
     *
     * <p>Liefert {@link Optional#empty()} wenn keine Freigabe existiert.</p>
     */
    @Transactional(readOnly = true)
    public Optional<FreigabeAuditDto> findAuditByQuelle(FreigabeQuellTyp typ, Long quellDokumentId)
    {
        if (quellDokumentId == null) return Optional.empty();
        Map<Long, DokumentFreigabe> map = findJuengsteProQuelle(typ, List.of(quellDokumentId));
        DokumentFreigabe f = map.get(quellDokumentId);
        if (f == null) return Optional.empty();
        return Optional.of(toAuditDto(f, mitbeauftragteAlternativen(f)));
    }

    /**
     * Annahme-Nachweis eines Ausgangsdokuments. Hat das Dokument keine eigene Freigabe, ist aber
     * digital angenommen (die automatisch erzeugte Auftragsbestätigung), gilt der Nachweis des
     * angenommenen Vorgängers – die AB ist rechtlich nur die Folge dieser Annahme. Der Nachweis
     * nennt dann Art und Nummer des Angebots.
     */
    @Transactional(readOnly = true)
    public Optional<FreigabeAuditDto> findAuditFuerAusgangsDokument(Long dokumentId)
    {
        Optional<FreigabeAuditDto> eigene = findAuditByQuelle(FreigabeQuellTyp.AUSGANGS_DOKUMENT, dokumentId);
        if (eigene.isPresent() || dokumentId == null) return eigene;

        AusgangsGeschaeftsDokument dokument = ausgangsGeschaeftsDokumentRepository.findById(dokumentId).orElse(null);
        if (dokument == null || !dokument.isDigitalAngenommen()) return Optional.empty();
        AusgangsGeschaeftsDokument vorgaenger = dokument.getVorgaenger();
        if (vorgaenger == null || !vorgaenger.isDigitalAngenommen()) return Optional.empty();

        DokumentFreigabe f = findJuengsteProQuelle(FreigabeQuellTyp.AUSGANGS_DOKUMENT, List.of(vorgaenger.getId()))
                .get(vorgaenger.getId());
        if (f == null || f.getStatus() != FreigabeStatus.ACCEPTED) return Optional.empty();
        return Optional.of(toAuditDto(f, mitbeauftragteAlternativen(f)));
    }

    /**
     * Bezeichnungen der mitbeauftragten Wahlpositionen („3.2 Geländer Edelstahl“), aufgelöst gegen
     * den Positionen-Stand, den der Kunde gesehen hat (Snapshot; Altbestand: Live-Dokument).
     * Leer, wenn keine gewählt wurden oder sich nichts auflösen lässt.
     */
    List<String> mitbeauftragteAlternativen(DokumentFreigabe f)
    {
        String gewaehltJson = f.getAkzeptierteAlternativen();
        if (gewaehltJson == null || gewaehltJson.isBlank()) return List.of();
        Set<String> ids;
        try
        {
            ids = new HashSet<>(OBJECT_MAPPER.readValue(gewaehltJson,
                    OBJECT_MAPPER.getTypeFactory().constructCollectionType(List.class, String.class)));
        }
        catch (JacksonException e)
        {
            log.warn("Mitbeauftragte Wahlpositionen der Freigabe zu {} nicht lesbar", f.getDokumentNummer());
            return List.of();
        }
        if (ids.isEmpty()) return List.of();

        String positionenJson = f.getPositionenSnapshot();
        if (positionenJson == null && f.getQuellTyp() == FreigabeQuellTyp.AUSGANGS_DOKUMENT
                && f.getQuellDokumentId() != null)
        {
            positionenJson = ausgangsGeschaeftsDokumentRepository.findById(f.getQuellDokumentId())
                    .map(AusgangsGeschaeftsDokument::getPositionenJson).orElse(null);
        }
        if (positionenJson == null) return List.of();
        // null bei leerem oder unlesbarem JSON – der Nachweis soll trotzdem laden.
        List<FreigabePositionDto> positionen = ausgangsGeschaeftsDokumentService.baueKundenPositionen(positionenJson);
        if (positionen == null) return List.of();
        return positionen.stream()
                .filter(p -> p.getBlockId() != null && ids.contains(p.getBlockId()))
                .map(p -> ((p.getPos() == null ? "" : p.getPos() + " ")
                        + (p.getBezeichnung() == null ? "" : p.getBezeichnung())).trim())
                .filter(text -> !text.isEmpty())
                .toList();
    }

    private static FreigabeAuditDto toAuditDto(DokumentFreigabe f, List<String> alternativen)
    {
        return FreigabeAuditDto.builder()
                .status(f.getStatus().name())
                .dokumentArt(f.getDokumentArt())
                .dokumentNummer(f.getDokumentNummer())
                .erstelltAm(f.getErstelltAm())
                .ablaufDatum(f.getAblaufDatum())
                .akzeptiertAm(f.getAkzeptiertAm())
                .akzeptiertEmail(f.getAkzeptiertEmail())
                .akzeptiertIp(f.getAkzeptiertIp())
                .akzeptiertUserAgent(f.getAkzeptiertUserAgent())
                .unterzeichnerVorname(f.getUnterzeichnerVorname())
                .unterzeichnerNachname(f.getUnterzeichnerNachname())
                .unterzeichnerName(f.getUnterzeichnerName())
                .hashOriginal(f.getHashOriginal())
                .hashAcceptance(f.getHashAcceptance())
                .codeBestaetigtAm(f.getCodeBestaetigtAm())
                .codeBestaetigtEmail(f.getCodeBestaetigtEmail())
                .vorzeitigerBeginn(f.getVorzeitigerBeginn())
                .widerrufStand(f.getWiderrufStand())
                .datenschutzStand(f.getDatenschutzStand())
                .bestaetigungText(f.getBestaetigungText())
                .knopfText(f.getKnopfText())
                .vorzeitigerBeginnText(f.getVorzeitigerBeginnText())
                .akzeptierterBetrag(f.getAkzeptierterBetrag())
                .mitbeauftragteAlternativen(alternativen)
                .build();
    }

    /**
     * Lädt für eine Liste von Quell-Dokument-IDs jeweils die jüngste Freigabe
     * (bevorzugt ACCEPTED, sonst aktuellste). Wird für Status-Badges in
     * Anfrage- bzw. Projekt-Übersichten genutzt.
     */
    @Transactional(readOnly = true)
    public Map<Long, DokumentFreigabe> findJuengsteProQuelle(FreigabeQuellTyp typ, List<Long> quellDokumentIds)
    {
        if (quellDokumentIds == null || quellDokumentIds.isEmpty())
        {
            return Map.of();
        }
        List<DokumentFreigabe> alle = repository.findByQuelle(typ, quellDokumentIds);
        return alle.stream().collect(Collectors.toMap(
                DokumentFreigabe::getQuellDokumentId,
                f -> f,
                DokumentFreigabeService::pickRelevant
        ));
    }

    /**
     * Findet pro Anfrage-ID die relevanteste Freigabe (akzeptiert &gt; pending &gt; abgelaufen,
     * sonst aktuellste). Joint die Anfrage-Geschäftsdokumente, weil DokumentFreigabe nur
     * die Quell-Dokument-ID kennt, nicht die Container-Anfrage.
     */
    @Transactional(readOnly = true)
    public Map<Long, DokumentFreigabe> findJuengsteProAnfrage(List<Long> anfrageIds)
    {
        if (anfrageIds == null || anfrageIds.isEmpty())
        {
            return Map.of();
        }
        // Altes System (AnfrageGeschaeftsdokument) — Quelltyp ANFRAGE
        List<Object[]> mappingAlt = anfrageDokumentRepository.findGeschaeftsdokumentIdMappingByAnfrageIds(anfrageIds);
        Map<Long, DokumentFreigabe> alteFreigaben = aggregiereProContainer(FreigabeQuellTyp.ANFRAGE, mappingAlt);

        // Neues System (AusgangsGeschaeftsDokument an Anfrage) — Quelltyp AUSGANGS_DOKUMENT
        List<Object[]> mappingNeu = ausgangsGeschaeftsDokumentRepository.findIdAnfrageIdMappingByAnfrageIds(anfrageIds);
        Map<Long, DokumentFreigabe> neueFreigaben = aggregiereProContainer(FreigabeQuellTyp.AUSGANGS_DOKUMENT, mappingNeu);

        return mergeFreigabenProContainer(alteFreigaben, neueFreigaben);
    }

    /**
     * Pendant zu {@link #findJuengsteProAnfrage} für Projekte.
     */
    @Transactional(readOnly = true)
    public Map<Long, DokumentFreigabe> findJuengsteProProjekt(List<Long> projektIds)
    {
        if (projektIds == null || projektIds.isEmpty())
        {
            return Map.of();
        }
        // Altes System (ProjektGeschaeftsdokument) — Quelltyp PROJEKT
        List<Object[]> mappingAlt = projektDokumentRepository.findGeschaeftsdokumentIdMappingByProjektIds(projektIds);
        Map<Long, DokumentFreigabe> alteFreigaben = aggregiereProContainer(FreigabeQuellTyp.PROJEKT, mappingAlt);

        // Neues System (AusgangsGeschaeftsDokument an Projekt) — Quelltyp AUSGANGS_DOKUMENT
        List<Object[]> mappingNeu = ausgangsGeschaeftsDokumentRepository.findIdProjektIdMappingByProjektIds(projektIds);
        Map<Long, DokumentFreigabe> neueFreigaben = aggregiereProContainer(FreigabeQuellTyp.AUSGANGS_DOKUMENT, mappingNeu);

        return mergeFreigabenProContainer(alteFreigaben, neueFreigaben);
    }

    private static Map<Long, DokumentFreigabe> mergeFreigabenProContainer(
            Map<Long, DokumentFreigabe> a, Map<Long, DokumentFreigabe> b)
    {
        Map<Long, DokumentFreigabe> result = new java.util.HashMap<>(a);
        b.forEach((containerId, freigabe) -> result.merge(containerId, freigabe, DokumentFreigabeService::pickRelevant));
        return result;
    }

    private Map<Long, DokumentFreigabe> aggregiereProContainer(FreigabeQuellTyp typ, List<Object[]> dokToContainerMapping)
    {
        if (dokToContainerMapping.isEmpty())
        {
            return Map.of();
        }
        Map<Long, Long> dokIdZuContainerId = new java.util.HashMap<>();
        for (Object[] row : dokToContainerMapping)
        {
            Long dokId = (Long) row[0];
            Long containerId = (Long) row[1];
            dokIdZuContainerId.put(dokId, containerId);
        }
        List<DokumentFreigabe> freigaben = repository.findByQuelle(typ, new java.util.ArrayList<>(dokIdZuContainerId.keySet()));
        Map<Long, DokumentFreigabe> result = new java.util.HashMap<>();
        for (DokumentFreigabe f : freigaben)
        {
            // EXPIRED-Update: Im Read-Path nicht persistieren – Wert ist trotzdem korrekt
            // (PENDING-Freigaben mit überschrittenem Ablauf werden vom GET-Endpoint
            // beim nächsten Abruf in der DB aktualisiert).
            FreigabeStatus effektiverStatus = f.getStatus() == FreigabeStatus.PENDING && f.istAbgelaufen()
                    ? FreigabeStatus.EXPIRED : f.getStatus();
            f.setStatus(effektiverStatus);
            Long containerId = dokIdZuContainerId.get(f.getQuellDokumentId());
            if (containerId == null) continue;
            result.merge(containerId, f, DokumentFreigabeService::pickRelevant);
        }
        return result;
    }

    private static DokumentFreigabe pickRelevant(DokumentFreigabe a, DokumentFreigabe b)
    {
        if (a.getStatus() == FreigabeStatus.ACCEPTED) return a;
        if (b.getStatus() == FreigabeStatus.ACCEPTED) return b;
        if (a.getStatus() == FreigabeStatus.PENDING && b.getStatus() != FreigabeStatus.PENDING) return a;
        if (b.getStatus() == FreigabeStatus.PENDING && a.getStatus() != FreigabeStatus.PENDING) return b;
        return a.getErstelltAm().isAfter(b.getErstelltAm()) ? a : b;
    }

    private DokumentFreigabe baseFreigabe(int gueltigkeitTage)
    {
        int tage = clampGueltigkeitTage(gueltigkeitTage);
        DokumentFreigabe freigabe = new DokumentFreigabe();
        freigabe.setUuid(UUID.randomUUID().toString());
        freigabe.setErstelltAm(LocalDateTime.now());
        freigabe.setAblaufDatum(LocalDateTime.now().plusDays(tage));
        freigabe.setStatus(FreigabeStatus.PENDING);
        return freigabe;
    }

    /**
     * Setzt alle noch ausstehenden (PENDING) Freigaben für dasselbe Quell-Dokument
     * auf REVOKED. Wird vor jeder Neu-Erstellung aufgerufen, damit nach einem erneuten
     * E-Mail-Versand (z.B. nach Rabatt-Verhandlung) der alte Link nicht mehr akzeptiert
     * werden kann und immer das aktuelle Angebot freigegeben wird.
     *
     * Bereits akzeptierte (ACCEPTED) oder abgelaufene (EXPIRED) Freigaben werden NICHT
     * verändert — die bleiben als historischer Beweis erhalten.
     */
    private void revokeAltePendingFreigaben(FreigabeQuellTyp quellTyp, Long quellDokumentId)
    {
        if (quellDokumentId == null) return;
        List<DokumentFreigabe> bestehende = repository.findByQuelle(quellTyp, List.of(quellDokumentId));
        LocalDateTime jetzt = LocalDateTime.now();
        for (DokumentFreigabe alt : bestehende)
        {
            if (alt.getStatus() == FreigabeStatus.PENDING)
            {
                // Bei Projekt-/Anfrage-Dokumenten ist die PDF dieselbe Datei wie beim neuen
                // Link – widerrufen() löst nur die Verknüpfung.
                alt.widerrufen(jetzt);
                repository.save(alt);
            }
        }
    }

    private String berechneHashOriginal(DokumentFreigabe f)
    {
        BigDecimal betrag = f.getDokumentBetrag();
        String input = String.join("|",
                f.getQuellTyp() == null ? "" : f.getQuellTyp().name(),
                String.valueOf(f.getQuellDokumentId()),
                f.getDokumentNummer() == null ? "" : f.getDokumentNummer(),
                f.getDokumentArt() == null ? "" : f.getDokumentArt(),
                betrag == null ? "" : betrag.toPlainString(),
                f.getKundeEmail() == null ? "" : f.getKundeEmail(),
                // Positions-Snapshot mitfingerabdrucken — macht den exakten versendeten
                // Stand tamper-evident. Alt-Freigaben ohne Snapshot tragen ein leeres
                // Segment (abwärtskompatibel, ändert deren bereits gespeicherten Hash nicht).
                f.getPositionenSnapshot() == null ? "" : f.getPositionenSnapshot(),
                hashSalt
        );
        // Steuerart (seit V475): nur angehängt, wenn eingefroren – so bleiben die Hashes älterer
        // Freigaben unverändert nachrechenbar.
        if (f.getSteuerart() != null)
        {
            input = String.join("|", input, f.getSteuerart().name());
        }
        return sha256Hex(input);
    }

    // Paketsichtbar für den Test, dass jede Angabe des Rechtsnachweises den Hash verändert.
    String berechneHashAcceptance(DokumentFreigabe freigabe, String ip, String email, LocalDateTime zeitpunkt)
    {
        String input = String.join("|",
                freigabe.getHashOriginal(),
                freigabe.getUuid(),
                ip == null ? "" : ip,
                email == null ? "" : email,
                zeitpunkt.toString(),
                // Unterzeichner-Name ist Teil der Beweissicherung — fließt damit in den
                // unveränderbaren Acceptance-Hash mit ein. Altdatensätze (vor V317) haben
                // keinen Namen — String.join behandelt null wie ein leeres Segment.
                freigabe.getUnterzeichnerName() == null ? "" : freigabe.getUnterzeichnerName(),
                // Mitbeauftragte Alternativen + daraus resultierender verbindlicher Betrag
                // sind ebenfalls beweisrelevant (was genau wurde zu welchem Preis beauftragt).
                // Altannahmen ohne Auswahl tragen leere Segmente — abwärtskompatibel.
                freigabe.getAkzeptierteAlternativen() == null ? "" : freigabe.getAkzeptierteAlternativen(),
                freigabe.getAkzeptierterBetrag() == null ? "" : freigabe.getAkzeptierterBetrag().toPlainString(),
                hashSalt
        );
        // Bestätigung per E-Mail-Code (seit V415): wann und an welche Adresse. Nur angehängt,
        // wenn vorhanden – so bleibt der Hash für Annahmen ohne Code unverändert.
        if (freigabe.getCodeBestaetigtAm() != null)
        {
            input = String.join("|", input, freigabe.getCodeBestaetigtAm().toString(),
                    freigabe.getCodeBestaetigtEmail() == null ? "" : freigabe.getCodeBestaetigtEmail());
        }
        // Rechtsnachweis (seit V423): Zustimmung zum vorzeitigen Beginn, Textstände und Wortlaut
        // von Häkchen und Knopf. Nur angehängt, wenn etwas davon vorliegt – so bleiben die Hashes
        // älterer Annahmen reproduzierbar.
        if (hatRechtsnachweis(freigabe))
        {
            input = String.join("|", input,
                    freigabe.getVorzeitigerBeginn() == null ? "" : freigabe.getVorzeitigerBeginn().toString(),
                    leerWennNull(freigabe.getWiderrufStand()),
                    leerWennNull(freigabe.getDatenschutzStand()),
                    leerWennNull(freigabe.getBestaetigungText()),
                    leerWennNull(freigabe.getKnopfText()));
        }
        // Wortlaut des freiwilligen Häkchens (seit V442). Eigener Block und nur bei Angabe, damit
        // die Hashes aller älteren Annahmen unverändert nachrechenbar bleiben.
        if (freigabe.getVorzeitigerBeginnText() != null)
        {
            input = String.join("|", input, freigabe.getVorzeitigerBeginnText());
        }
        return sha256Hex(input);
    }

    /**
     * Begründungstext für den GoBD-Verlauf der digitalen Annahme. Er liegt in der Hash-Kette und
     * hält dort lückenlos fest, wer mit welchem eingetragenen Namen angenommen hat, wie per Code
     * bestätigt wurde, welche Häkchen mit welchem Wortlaut gesetzt waren, welcher Knopf die Annahme
     * auslöste und welche Fassungen von Widerrufsbelehrung und Datenschutzerklärung galten. Der
     * Annahme-Hash am Ende ist derselbe, den der Kunde in seiner Bestätigungs-Mail bekommt.
     *
     * <p>Name und Code-Adresse stehen bewusst darin (Wunsch des Betriebs, lückenloser Nachweis).
     * Bei angenommenen Freigaben werden sie ohnehin dauerhaft aufbewahrt
     * ({@code KundeDatenschutzService} anonymisiert sie nur bei nie angenommenen Links).</p>
     *
     * @param folgedokument {@code true} für die automatisch erzeugte Auftragsbestätigung
     * @param alternativen  Bezeichnungen der mitbeauftragten Wahlpositionen (leer = keine)
     */
    static String annahmeNachweisFuerVerlauf(DokumentFreigabe f, boolean folgedokument, List<String> alternativen)
    {
        String dokument = ((f.getDokumentArt() == null ? "Angebot" : f.getDokumentArt()) + " "
                + (f.getDokumentNummer() == null ? "" : f.getDokumentNummer())).trim();
        StringBuilder text = new StringBuilder(folgedokument
                ? "Automatisch erstellt nach digitaler Annahme von " + dokument
                : "Digitale Annahme von " + dokument);
        if (f.getAkzeptiertAm() != null)
        {
            text.append(" am ").append(f.getAkzeptiertAm().format(NACHWEIS_ZEIT_FORMAT)).append(" Uhr");
        }
        text.append('.');
        if (f.getUnterzeichnerVorname() != null || f.getUnterzeichnerNachname() != null)
        {
            text.append(" Eingetragener Name: Vorname „").append(leerWennNull(f.getUnterzeichnerVorname()))
                    .append("“, Nachname „").append(leerWennNull(f.getUnterzeichnerNachname())).append("“.");
        }
        else if (f.getUnterzeichnerName() != null && !f.getUnterzeichnerName().isBlank())
        {
            text.append(" Eingetragener Name: „").append(f.getUnterzeichnerName()).append("“.");
        }
        if (f.getAkzeptiertEmail() != null && !f.getAkzeptiertEmail().equalsIgnoreCase(
                f.getCodeBestaetigtEmail() == null ? "" : f.getCodeBestaetigtEmail()))
        {
            text.append(" Angegebene E-Mail: ").append(f.getAkzeptiertEmail()).append('.');
        }
        if (f.getCodeBestaetigtAm() != null)
        {
            text.append(" Bestätigt per Einmal-Code an ")
                    .append(f.getCodeBestaetigtEmail() == null ? "unbekannte Adresse" : f.getCodeBestaetigtEmail())
                    .append(" am ").append(f.getCodeBestaetigtAm().format(NACHWEIS_ZEIT_FORMAT)).append(" Uhr.");
        }
        if (f.getBestaetigungText() != null)
        {
            text.append(" Pflicht-Häkchen gesetzt: ").append(zitatAlsSatz(f.getBestaetigungText()));
        }
        if (f.getVorzeitigerBeginn() != null)
        {
            text.append(f.getVorzeitigerBeginn()
                    ? " Freiwilliges Häkchen gesetzt"
                    : " Freiwilliges Häkchen nicht gesetzt");
            text.append(f.getVorzeitigerBeginnText() != null
                    ? ": " + zitatAlsSatz(f.getVorzeitigerBeginnText())
                    : " (Beginn vor Ablauf der Widerrufsfrist; Wortlaut nicht übermittelt).");
            text.append(' ').append(FreigabeArbeitsbeginn.hinweisFuersBuero(f));
        }
        else
        {
            text.append(" Keine Angabe zum Beginn vor Ablauf der Widerrufsfrist.");
        }
        if (f.getKnopfText() != null)
        {
            text.append(" Ausgelöst mit dem Knopf „").append(f.getKnopfText()).append("“.");
        }
        if (f.getWiderrufStand() != null || f.getDatenschutzStand() != null)
        {
            text.append(" Geltende Fassungen:");
            if (f.getWiderrufStand() != null)
            {
                text.append(" Widerrufsbelehrung Stand ")
                        .append(WiderrufsbelehrungPdfService.formatiereStand(f.getWiderrufStand()));
            }
            if (f.getDatenschutzStand() != null)
            {
                text.append(f.getWiderrufStand() != null ? "," : "").append(" Datenschutzerklärung Stand ")
                        .append(WiderrufsbelehrungPdfService.formatiereStand(f.getDatenschutzStand()));
            }
            text.append('.');
        }
        if (alternativen != null && !alternativen.isEmpty())
        {
            text.append(" Mitbeauftragte Wahlpositionen: ").append(String.join("; ", alternativen)).append('.');
        }
        if (f.getAkzeptierterBetrag() != null)
        {
            boolean mitSteuer = DokumentSteuer.angenommen(f.getSteuerart(), f.getMwstSatz(), null).weistSteuerAus();
            text.append(mitSteuer ? " Verbindlicher Betrag (brutto): " : " Verbindlicher Betrag: ")
                    .append(f.getAkzeptierterBetrag().setScale(2, RoundingMode.HALF_UP).toPlainString().replace('.', ','))
                    .append(" €.");
        }
        if (f.getHashAcceptance() != null)
        {
            text.append(" Annahme-Hash: ").append(f.getHashAcceptance()).append('.');
        }
        return text.toString();
    }

    /** „Wortlaut“ als eigener Satz – ohne doppelten Punkt, wenn der Wortlaut schon einen hat. */
    private static String zitatAlsSatz(String wortlaut)
    {
        String zitat = "„" + wortlaut + "“";
        char letztes = wortlaut.isEmpty() ? ' ' : wortlaut.charAt(wortlaut.length() - 1);
        return letztes == '.' || letztes == '!' || letztes == '?' ? zitat : zitat + ".";
    }

    /**
     * Der Häkchen-Wortlaut kommt von der Website, die ihn aus der angezeigten Dokument-Bezeichnung
     * baut. Nennt er nicht genau dieses Dokument („Angebot AN-2026-0001“), wurde er unterwegs
     * verändert – dann wird er nicht als Nachweis gespeichert.
     */
    private static String pruefeBestaetigungText(DokumentFreigabe freigabe, String text)
    {
        if (text == null) return null;
        String bezeichnung = ((freigabe.getDokumentArt() == null ? "" : freigabe.getDokumentArt()) + " "
                + (freigabe.getDokumentNummer() == null ? "" : freigabe.getDokumentNummer())).trim();
        if (bezeichnung.isEmpty() || !text.contains(bezeichnung))
        {
            // Dokumentnummer statt UUID loggen – die UUID ist zugleich der Zugang zum Freigabe-Link.
            log.warn("Bestätigungstext der Freigabe zu {} nennt nicht das freigegebene Dokument – nicht gespeichert",
                    freigabe.getDokumentNummer());
            return null;
        }
        return text;
    }

    private static boolean hatRechtsnachweis(DokumentFreigabe f)
    {
        return f.getVorzeitigerBeginn() != null || f.getWiderrufStand() != null || f.getDatenschutzStand() != null
                || f.getBestaetigungText() != null || f.getKnopfText() != null;
    }

    private static String leerWennNull(String s)
    {
        return s == null ? "" : s;
    }

    /**
     * Trimmt, kollabiert Whitespace und entfernt nicht-druckbare Steuerzeichen.
     * Liefert null, wenn der Eingang null oder nach Bereinigung leer ist.
     */
    private static String normalisiereName(String input)
    {
        if (input == null) return null;
        // Steuerzeichen (außer normalem Leerzeichen) raus, Tab/CR/LF zu Leerzeichen,
        // Mehrfach-Whitespace zu einem Leerzeichen, trimmen.
        String cleaned = input.replaceAll("[\\p{Cntrl}]", " ").replaceAll("\\s+", " ").trim();
        return cleaned.isEmpty() ? null : cleaned;
    }

    private static String sha256Hex(String input)
    {
        try
        {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        }
        catch (NoSuchAlgorithmException e)
        {
            throw new IllegalStateException("SHA-256 nicht verfügbar", e);
        }
    }
}
