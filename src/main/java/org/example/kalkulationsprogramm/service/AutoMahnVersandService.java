package org.example.kalkulationsprogramm.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import org.example.email.EmailService;
import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.domain.Mahnstufe;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.example.kalkulationsprogramm.service.mahnwesen.Mahnfolge;
import org.example.kalkulationsprogramm.service.mahnwesen.MahnungAblage;
import org.example.kalkulationsprogramm.service.mahnwesen.MahnungAngaben;
import org.example.kalkulationsprogramm.service.mahnwesen.MahnungEntwurf;
import org.example.kalkulationsprogramm.service.mahnwesen.MahnungPdfBau;
import org.example.kalkulationsprogramm.service.mail.SentMailArchiver;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Erzeugt Mahnstufen (Zahlungserinnerung, 1./2. Mahnung) und versendet sie
 * automatisch per E-Mail, sobald eine Rechnung gemäss den globalen
 * Tage-Schwellen aus {@link Firmeninformation} ueberfaellig ist.
 *
 * <p>Hat der Kunde keine E-Mail-Adresse, liegt die Mahnung unter der Rechnung
 * zum Drucken bereit ({@code perPost}) und wird nicht verschickt. Drucken:
 * {@link org.example.kalkulationsprogramm.service.mahnwesen.MahnungDruckService}.</p>
 *
 * <p>Die Stufen eskalieren mit <strong>garantierten Abstaenden</strong>: nur
 * die Zahlungserinnerung haengt an der Faelligkeit der Original-Rechnung
 * ({@code tageBisZahlungserinnerung}); die 1. Mahnung folgt fruehestens
 * {@code tageBisErsteMahnung} Tage nach dem <em>Versand</em> der
 * Zahlungserinnerung, die 2. Mahnung fruehestens {@code tageBisZweiteMahnung}
 * Tage nach dem Versand der 1. Mahnung. Bei Mahnungen per Post zaehlt der
 * Druck; ungedruckt halten sie die naechste Stufe an ({@link Mahnfolge}). So folgen die Stufen auch bei einer
 * bereits lange ueberfaelligen Rechnung nicht im Tagesabstand aufeinander.</p>
 *
 * <p>Im Gegensatz zur ereignisgetriebenen Auto-Auftragsbestaetigung laeuft die
 * Mahnung zeit-getrieben: ein taeglicher Cron pruefst alle offenen Rechnungen
 * und legt fuer jede faellige Rechnung die naechste fehlende Mahnstufe an.
 * Mahnungen werden als regulaere {@link ProjektGeschaeftsdokument}-Eintraege
 * mit {@code geschaeftsdokumentart="Mahnung"} + {@code mahnstufe} gespeichert,
 * damit sie im OffenePostenEditor analog zu manuellen Mahnungen erscheinen.</p>
 *
 * <p>Eine Mahnung enthaelt bewusst <strong>keine Leistungspositionen</strong>
 * — sie verweist nur auf die offene Original-Rechnung. Die Position-Liste
 * hat der Kunde mit der urspruenglichen Rechnung schon bekommen (DATEV-/
 * Lexware-Konvention).</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AutoMahnVersandService
{
    private final FirmeninformationRepository firmaRepository;
    private final ProjektDokumentRepository projektDokumentRepository;
    private final EmailTextTemplateService emailTextTemplateService;
    private final SystemSettingsService systemSettingsService;
    private final EmailSignatureService emailSignatureService;
    private final ProjektEmailArchivService projektEmailArchivService;
    private final SentMailArchiver sentMailArchiver;
    private final MahnungPdfBau pdfBau;
    private final MahnungAblage ablage;

    /** Warum ein Mahn-Lauf wie ausgegangen ist — fuer den manuellen Trigger. */
    public enum MahnlaufStatus
    {
        /** Lauf wurde ausgefuehrt; {@code versendet} zaehlt die Mahnungen. */
        AUSGEFUEHRT,
        /** Mahnverfahren ist in den Einstellungen ausgeschaltet. */
        VERFAHREN_INAKTIV,
        /** Es lief bereits ein Lauf (Cron oder anderer Admin) — nichts gestartet. */
        LAEUFT_BEREITS
    }

    /**
     * Ergebnis eines Mahn-Laufs — fuer den manuellen Trigger im Frontend.
     * {@code versendet} zaehlt nur E-Mails, {@code zumDrucken} die abgelegten
     * Mahnungen an Kunden ohne E-Mail-Adresse.
     * {@code fehlgeschlagen} zaehlt Rechnungen, deren Verarbeitung mit einer
     * Exception abgebrochen ist (Details im Server-Log) — sonst wuerde
     * "0 versendet" faelschlich wie "nichts war faellig" aussehen.
     */
    public record MahnlaufErgebnis(MahnlaufStatus status, int versendet, int zumDrucken, int fehlgeschlagen) {}

    /** Was der Lauf mit einer Rechnung gemacht hat. */
    enum Erledigung { NICHTS, VERSENDET, ZUM_DRUCKEN }

    /**
     * Serialisiert Mahn-Laeufe: Cron und manueller Admin-Trigger duerfen nie
     * gleichzeitig laufen, sonst verarbeiten beide dieselbe offene Rechnung
     * aus dem noch mahnungsfreien Zustand und der Kunde bekommt die gleiche
     * Mahnstufe doppelt per E-Mail.
     */
    private final AtomicBoolean laufAktiv = new AtomicBoolean(false);

    /**
     * Taeglich um 09:00 — durchlaeuft offene Rechnungen, erzeugt fehlende
     * Mahnstufen gemaess Firmen-Konfiguration. Jede Rechnung wird in einer
     * eigenen Tx behandelt, damit ein Fehler bei einer Rechnung den Lauf nicht
     * abbricht.
     */
    @Scheduled(cron = "0 0 9 * * *")
    public void verarbeiteFaelligeMahnungen()
    {
        fuehreMahnlaufAus();
    }

    /**
     * Gemeinsamer Einstieg fuer den Cron und den manuellen Admin-Trigger
     * ({@code POST /api/mahnwesen/lauf}). Liefert, ob das Verfahren aktiv ist
     * und wie viele Mahnungen versendet wurden. Laeuft bereits ein Lauf,
     * wird sofort {@link MahnlaufStatus#LAEUFT_BEREITS} zurueckgegeben statt
     * einen zweiten (Doppel-Mahnungen!) zu starten.
     */
    public MahnlaufErgebnis fuehreMahnlaufAus()
    {
        if (!laufAktiv.compareAndSet(false, true))
        {
            log.info("Mahn-Lauf uebersprungen: es laeuft bereits einer");
            return new MahnlaufErgebnis(MahnlaufStatus.LAEUFT_BEREITS, 0, 0, 0);
        }
        try
        {
            return fuehreMahnlaufAusIntern();
        }
        finally
        {
            laufAktiv.set(false);
        }
    }

    private MahnlaufErgebnis fuehreMahnlaufAusIntern()
    {
        Firmeninformation firma = firmaRepository.findById(1L).orElse(null);
        if (firma == null || !firma.isMahnverfahrenAktiv())
        {
            return new MahnlaufErgebnis(MahnlaufStatus.VERFAHREN_INAKTIV, 0, 0, 0);
        }

        // Fetch-Variante der Offene-Posten-Query: der Scheduler-Thread hat
        // keine offene Hibernate-Session, die Entities sind detached — alle
        // lazy Beziehungen (mahnungen, projekt, kunde) muessen daher schon
        // beim Laden aufgeloest sein.
        List<ProjektGeschaeftsdokument> offene =
                projektDokumentRepository.findOffeneGeschaeftsdokumenteFuerMahnlauf();
        LocalDate heute = LocalDate.now();
        int versendet = 0;
        int zumDrucken = 0;
        int fehlgeschlagen = 0;
        for (ProjektGeschaeftsdokument dok : offene)
        {
            try
            {
                Erledigung erledigung = verarbeiteRechnung(dok, firma, heute);
                if (erledigung == Erledigung.VERSENDET) versendet++;
                if (erledigung == Erledigung.ZUM_DRUCKEN) zumDrucken++;
            }
            catch (Exception e)
            {
                fehlgeschlagen++;
                log.error("Auto-Mahn-Lauf fuer Dokument {} fehlgeschlagen: {}",
                        dok.getId(), e.getMessage(), e);
            }
        }
        if (versendet > 0 || zumDrucken > 0 || fehlgeschlagen > 0)
        {
            log.info("Auto-Mahn-Lauf abgeschlossen: {} Mahnung(en) versendet, {} zum Drucken, {} fehlgeschlagen",
                    versendet, zumDrucken, fehlgeschlagen);
        }
        return new MahnlaufErgebnis(MahnlaufStatus.AUSGEFUEHRT, versendet, zumDrucken, fehlgeschlagen);
    }

    /**
     * Pruefung + Mahnung fuer eine einzelne Rechnung: per E-Mail, ohne
     * hinterlegte Adresse als Brief zum Drucken.
     */
    Erledigung verarbeiteRechnung(ProjektGeschaeftsdokument dok, Firmeninformation firma, LocalDate heute)
    {
        if (!istOriginalRechnungOhneMahnstufe(dok)) return Erledigung.NICHTS;
        if (!dok.isSystemGeneriert()) return Erledigung.NICHTS;
        if (dok.isBezahlt()) return Erledigung.NICHTS;
        if (dok.getFaelligkeitsdatum() == null) return Erledigung.NICHTS;
        if (dok.getProjekt() == null) return Erledigung.NICHTS;

        long tageUeberfaellig = ChronoUnit.DAYS.between(dok.getFaelligkeitsdatum(), heute);
        if (tageUeberfaellig <= 0) return Erledigung.NICHTS;

        Mahnstufe naechsteStufe = Mahnfolge.naechsteStufe(dok, firma, tageUeberfaellig, heute);
        if (naechsteStufe == null) return Erledigung.NICHTS;

        if (dok.getProjekt().getKundenId() == null)
        {
            log.warn("Auto-Mahnung uebersprungen: kein Kunde am Projekt {} (Rechnung {})",
                    dok.getProjekt().getId(), dok.getDokumentid());
            return Erledigung.NICHTS;
        }

        MahnungAngaben angaben = MahnungAngaben.fuer(dok, naechsteStufe, firma, heute);
        String empfaenger = ermittleEmpfaenger(dok);
        if (empfaenger == null) return legeZumDruckenBereit(angaben.alsBrief());
        return erzeugeUndVersende(angaben, empfaenger) ? Erledigung.VERSENDET : Erledigung.NICHTS;
    }

    private static boolean istOriginalRechnungOhneMahnstufe(ProjektGeschaeftsdokument dok)
    {
        if (dok.getMahnstufe() != null) return false;
        return DateiSpeicherService.istMahnfaehigeRechnung(dok.getGeschaeftsdokumentart());
    }

    private static String ermittleEmpfaenger(ProjektGeschaeftsdokument rechnung)
    {
        List<String> mails = rechnung.getProjekt().getKundenId().getKundenEmails();
        if (mails == null || mails.isEmpty()) return null;
        for (String m : mails)
        {
            if (m != null && !m.isBlank()) return m.trim();
        }
        return null;
    }

    /** Kunde ohne E-Mail-Adresse: Mahnung unter der Rechnung ablegen, nichts verschicken. */
    private Erledigung legeZumDruckenBereit(MahnungAngaben brief)
    {
        Path tempPdf = null;
        try
        {
            tempPdf = Files.createTempFile("auto-mahnung-", ".pdf");
            Files.write(tempPdf, pdfBau.pdf(pdfBau.entwurf(brief)));
            ablage.speichere(brief, tempPdf);
        }
        catch (IOException e)
        {
            throw new UncheckedIOException("Mahnung zum Drucken konnte nicht abgelegt werden", e);
        }
        finally
        {
            loescheTempdatei(tempPdf);
        }
        log.info("Mahnung [{}] {} fuer Rechnung {} liegt zum Drucken bereit (keine E-Mail-Adresse)",
                brief.label(), brief.nummer(), brief.rechnung().getDokumentid());
        return Erledigung.ZUM_DRUCKEN;
    }

    private static void loescheTempdatei(Path datei)
    {
        if (datei == null) return;
        try { Files.deleteIfExists(datei); } catch (IOException ignored) {}
    }

    /**
     * Erzeugt PDF, persistiert das Mahn-Dokument via {@link DateiSpeicherService}
     * und versendet die E-Mail. Tempfile wird immer aufgeraeumt.
     */
    boolean erzeugeUndVersende(MahnungAngaben angaben, String empfaenger)
    {
        ProjektGeschaeftsdokument rechnung = angaben.rechnung();
        String typLabel = angaben.label();
        MahnungEntwurf entwurf = pdfBau.entwurf(angaben);

        EmailService.EmailContent mailInhalt = emailTextTemplateService.render(
                angaben.stufe().name(), entwurf.platzhalter());
        if (mailInhalt == null)
        {
            log.warn("Auto-Mahnung uebersprungen: keine aktive E-Mail-Vorlage fuer {} hinterlegt",
                    angaben.stufe().name());
            return false;
        }

        byte[] pdfBytes = pdfBau.pdf(entwurf);

        Path tempPdf = null;
        boolean smtpVersendet = false;
        boolean versandMarkiert = false;
        try
        {
            tempPdf = Files.createTempFile("auto-mahnung-", ".pdf");
            Files.write(tempPdf, pdfBytes);

            String dateiname = angaben.dateiname();
            ProjektGeschaeftsdokument gespeichert = ablage.speichere(angaben, tempPdf);

            String absender = ermittleAbsenderAdresse();
            String htmlMitSignatur = emailSignatureService
                    .appendSystemSignatureIfConfigured(mailInhalt.htmlBody());
            String messageId = sendeEmail(empfaenger, absender,
                    mailInhalt.subject(), htmlMitSignatur,
                    tempPdf, dateiname);
            smtpVersendet = true;

            ablage.markiereVersendet(gespeichert.getId(), angaben.datum());
            versandMarkiert = true;
            projektEmailArchivService.archiviereVersandteEmail(
                    rechnung.getProjekt(), empfaenger, absender,
                    mailInhalt.subject(), htmlMitSignatur, messageId, tempPdf, dateiname);

            log.info("Auto-Mahnung [{}] {} fuer Rechnung {} versendet",
                    typLabel, angaben.nummer(), rechnung.getDokumentid());
            return true;
        }
        catch (Exception e)
        {
            if (smtpVersendet)
            {
                String status = versandMarkiert
                        ? "Die Mahnstufe bleibt als versendet markiert und wird nicht erneut gesendet."
                        : "Die Versandmarkierung konnte nicht bestaetigt werden; manueller Eingriff ist erforderlich.";
                throw new IllegalStateException("E-Mail der Stufe " + typLabel
                        + " fuer Rechnung " + rechnung.getDokumentid()
                        + " wurde per SMTP versendet, aber nicht vollstaendig im ERP archiviert. "
                        + status, e);
            }
            // Nicht schlucken: PDF-/Persistenz-/SMTP-Fehler muessen im Lauf
            // als "fehlgeschlagen" gezaehlt werden (Zaehlung + Logging im
            // aeusseren catch) — sonst meldet der manuelle Trigger dem Admin
            // faelschlich "keine Rechnung faellig".
            throw new IllegalStateException("Versand der Stufe " + typLabel
                    + " fuer Rechnung " + rechnung.getDokumentid() + " fehlgeschlagen: "
                    + e.getMessage(), e);
        }
        finally
        {
            loescheTempdatei(tempPdf);
        }
    }

    /**
     * Separater SMTP-Abstraktionspunkt, damit die Nachversand-Schritte testbar sind.
     *
     * <p>Versendet ueber das Konto fuer Ausgangsgeschaeftsdokumente. Ist keins
     * eingerichtet, liefert {@code getDokumentMailKonto()} das Standard-Konto —
     * der Versand laeuft dann wie bisher.</p>
     */
    protected String sendeEmail(String empfaenger,
            String absender,
            String subject,
            String htmlBody,
            Path pdf,
            String dateiname) throws Exception
    {
        SystemSettingsService.MailKonto konto = systemSettingsService.getDokumentMailKonto();
        EmailService emailService = new EmailService(
                konto.host(), konto.port(), konto.username(), konto.password())
                .mitAbsenderName(konto.fromName())
                .mitSentKopie(sentMailArchiver.fuerDokumentKonto());
        return emailService.sendEmailAndReturnMessageId(empfaenger, null, absender,
                subject, htmlBody, pdf.toString(), dateiname);
    }

    /**
     * Sichtbare Absender-Adresse der Mahnung.
     *
     * <p>Kommt aus demselben Konto, ueber das auch versendet wird (siehe
     * {@link #sendeEmail}). Beides muss zusammenpassen: Eine Absender-Adresse
     * auf einer anderen Domain als das versendende Postfach laesst SPF und DKIM
     * beim Empfaenger fehlschlagen — die Mahnung landet dann sicher im Spam.</p>
     */
    private String ermittleAbsenderAdresse()
    {
        return systemSettingsService.getDokumentMailKonto().fromAddress();
    }
}
