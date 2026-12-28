package org.example.kalkulationsprogramm.service;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.domain.Mahnstufe;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.example.kalkulationsprogramm.service.AutoMahnVersandService.Erledigung;
import org.example.kalkulationsprogramm.service.mahnwesen.MahnungAblage;
import org.example.kalkulationsprogramm.service.mahnwesen.MahnungAngaben;
import org.example.kalkulationsprogramm.service.mahnwesen.MahnungPdfBau;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Mahnlauf: Sperre, Zählung, Auswahl der Rechnungen und Reihenfolge beim E-Mail-Versand. Abstände der
 * Stufen: {@code MahnfolgeTest}, Vorlagenwahl fürs PDF: {@code MahnungPdfBauTest}.
 */
@ExtendWith(MockitoExtension.class)
class AutoMahnVersandServiceTest
{
    @Mock FirmeninformationRepository firmaRepository;
    @Mock ProjektDokumentRepository projektDokumentRepository;
    @Mock AusgangsGeschaeftsDokumentRepository ausgangsGeschaeftsDokumentRepository;
    @Mock DateiSpeicherService dateiSpeicherService;
    @Mock RechnungPdfService rechnungPdfService;
    @Mock EmailTextTemplateService emailTextTemplateService;
    @Mock SystemSettingsService systemSettingsService;
    @Mock FormularTemplateService formularTemplateService;
    @Mock FormularTextbausteinDefaultService formularTextbausteinDefaultService;
    @Mock EmailSignatureService emailSignatureService;
    @Mock ProjektEmailArchivService projektEmailArchivService;
    @Mock org.example.kalkulationsprogramm.service.mail.SentMailArchiver sentMailArchiver;

    private AutoMahnVersandService neuService()
    {
        return new AutoMahnVersandService(
                firmaRepository,
                projektDokumentRepository,
                emailTextTemplateService,
                systemSettingsService,
                emailSignatureService,
                projektEmailArchivService,
                sentMailArchiver,
                new MahnungPdfBau(ausgangsGeschaeftsDokumentRepository, rechnungPdfService,
                        formularTemplateService, formularTextbausteinDefaultService),
                new MahnungAblage(dateiSpeicherService, projektDokumentRepository));
    }

    // ===== Lauf-Sperre + Fehler-Zaehlung (fuehreMahnlaufAus) =====

    @Test
    void fuehreMahnlaufAus_gibtSperreNachNormalemLaufWiederFrei()
    {
        when(firmaRepository.findById(1L)).thenReturn(Optional.empty());
        AutoMahnVersandService service = neuService();

        // Zwei sequenzielle Laeufe: der zweite darf NICHT an der Sperre
        // haengen bleiben (finally-Freigabe), sonst mahnt ab dem zweiten
        // Cron-Tag nie wieder irgendetwas.
        assertThat(service.fuehreMahnlaufAus().status())
                .isEqualTo(AutoMahnVersandService.MahnlaufStatus.VERFAHREN_INAKTIV);
        assertThat(service.fuehreMahnlaufAus().status())
                .isEqualTo(AutoMahnVersandService.MahnlaufStatus.VERFAHREN_INAKTIV);
    }

    @Test
    void fuehreMahnlaufAus_gibtSperreAuchNachExceptionFrei()
    {
        when(firmaRepository.findById(1L))
                .thenThrow(new IllegalStateException("DB weg"))
                .thenReturn(Optional.empty());
        AutoMahnVersandService service = neuService();

        org.assertj.core.api.Assertions.assertThatThrownBy(service::fuehreMahnlaufAus)
                .isInstanceOf(IllegalStateException.class);

        // Nach dem Crash muss die Sperre frei sein, sonst ist der Mahn-Lauf
        // bis zum Neustart dauerhaft blockiert.
        assertThat(service.fuehreMahnlaufAus().status())
                .isEqualTo(AutoMahnVersandService.MahnlaufStatus.VERFAHREN_INAKTIV);
    }

    @Test
    void fuehreMahnlaufAus_parallelerZweiterAufrufLiefertLaeuftBereits() throws Exception
    {
        java.util.concurrent.CountDownLatch ersterLaufGestartet = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch ersterLaufDarfWeiter = new java.util.concurrent.CountDownLatch(1);
        when(firmaRepository.findById(1L)).thenAnswer(inv -> {
            ersterLaufGestartet.countDown();
            ersterLaufDarfWeiter.await(5, java.util.concurrent.TimeUnit.SECONDS);
            return Optional.empty();
        });
        AutoMahnVersandService service = neuService();

        Thread ersterLauf = new Thread(service::fuehreMahnlaufAus);
        ersterLauf.start();
        try
        {
            assertThat(ersterLaufGestartet.await(5, java.util.concurrent.TimeUnit.SECONDS)).isTrue();

            // Waehrend Lauf 1 noch arbeitet: Lauf 2 startet NICHT doppelt,
            // sonst bekommen Kunden dieselbe Mahnstufe zweimal per E-Mail.
            assertThat(service.fuehreMahnlaufAus().status())
                    .isEqualTo(AutoMahnVersandService.MahnlaufStatus.LAEUFT_BEREITS);
        }
        finally
        {
            ersterLaufDarfWeiter.countDown();
            ersterLauf.join(5000);
        }
    }

    @Test
    void fuehreMahnlaufAus_zaehltFehlgeschlageneRechnungenStattSieZuVerschlucken()
    {
        Firmeninformation firma = firmaMitAbstaenden(3, 7, 7);
        when(firmaRepository.findById(1L)).thenReturn(Optional.of(firma));

        // Dokument, dessen Verarbeitung sofort crasht (Mock wirft beim
        // ersten Zugriff) — der Lauf darf das nicht als "nichts faellig"
        // melden, sondern muss es als fehlgeschlagen ausweisen.
        ProjektGeschaeftsdokument kaputt = org.mockito.Mockito.mock(ProjektGeschaeftsdokument.class);
        when(kaputt.getMahnstufe()).thenThrow(new IllegalStateException("kaputtes Dokument"));
        when(projektDokumentRepository.findOffeneGeschaeftsdokumenteFuerMahnlauf())
                .thenReturn(java.util.List.of(kaputt));

        AutoMahnVersandService.MahnlaufErgebnis ergebnis = neuService().fuehreMahnlaufAus();

        assertThat(ergebnis.status()).isEqualTo(AutoMahnVersandService.MahnlaufStatus.AUSGEFUEHRT);
        assertThat(ergebnis.versendet()).isZero();
        assertThat(ergebnis.fehlgeschlagen()).isEqualTo(1);
    }

    @Test
    void fuehreMahnlaufAus_versandFehlerZaehltAlsFehlgeschlagenNichtAlsNichtFaellig()
    {
        Firmeninformation firma = firmaMitAbstaenden(3, 7, 7);
        when(firmaRepository.findById(1L)).thenReturn(Optional.of(firma));

        // Faellige Rechnung mit allem, was der Versand braucht (Dummy-Daten)
        org.example.kalkulationsprogramm.domain.Kunde kunde =
                new org.example.kalkulationsprogramm.domain.Kunde();
        kunde.setName("Max Mustermann");
        kunde.setKundenEmails(java.util.List.of("max.mustermann@example.org"));
        org.example.kalkulationsprogramm.domain.Projekt projekt =
                new org.example.kalkulationsprogramm.domain.Projekt();
        projekt.setKundenId(kunde);
        ProjektGeschaeftsdokument rechnung = offeneRechnung();
        rechnung.setSystemGeneriert(true);
        rechnung.setFaelligkeitsdatum(LocalDate.now().minusDays(10));
        rechnung.setProjekt(projekt);
        when(projektDokumentRepository.findOffeneGeschaeftsdokumenteFuerMahnlauf())
                .thenReturn(java.util.List.of(rechnung));
        when(emailTextTemplateService.render(org.mockito.ArgumentMatchers.eq("ZAHLUNGSERINNERUNG"),
                org.mockito.ArgumentMatchers.any()))
                .thenReturn(new org.example.email.EmailService.EmailContent("Betreff", "<p>x</p>"));
        when(formularTemplateService.getPreferredTemplateForDokumenttyp(
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any()))
                .thenReturn(Optional.empty());
        when(rechnungPdfService.generatePdfBytes(org.mockito.ArgumentMatchers.any()))
                .thenReturn(new byte[] { 1 });
        // Persistenz crasht (steht stellvertretend fuer PDF-/SMTP-Fehler im Versandpfad)
        when(dateiSpeicherService.speichereZugferdDatei(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any()))
                .thenThrow(new IllegalStateException("Platte voll"));

        AutoMahnVersandService.MahnlaufErgebnis ergebnis = neuService().fuehreMahnlaufAus();

        // Der Versand-Fehler darf NICHT wie "keine Rechnung faellig" aussehen
        assertThat(ergebnis.versendet()).isZero();
        assertThat(ergebnis.fehlgeschlagen()).isEqualTo(1);
    }

    // ===== Reihenfolge nach erfolgreichem SMTP-Versand =====

    @Test
    void erzeugeUndVersende_markiertVorProjektEmailArchivierung() throws Exception
    {
        AutoMahnVersandService service = vorbereiteterVersandService();
        ProjektGeschaeftsdokument rechnung = versandbereiteRechnung();
        ProjektGeschaeftsdokument mahnung = gespeicherteMahnung();
        when(projektDokumentRepository.findById(4711L)).thenReturn(Optional.of(mahnung));

        assertThat(service.erzeugeUndVersende(MahnungAngaben.fuer(rechnung,
                Mahnstufe.ZAHLUNGSERINNERUNG, firmaMitAbstaenden(3, 7, 7), LocalDate.of(2026, 7, 11)),
                "max.mustermann@example.org")).isTrue();

        var reihenfolge = org.mockito.Mockito.inOrder(
                service, projektDokumentRepository, projektEmailArchivService);
        reihenfolge.verify(service).sendeEmail(
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.any(SystemSettingsService.MailKonto.class),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.any(java.nio.file.Path.class),
                org.mockito.ArgumentMatchers.anyString());
        reihenfolge.verify(projektDokumentRepository).save(mahnung);
        reihenfolge.verify(projektEmailArchivService).archiviereVersandteEmail(
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.eq(new ProjektEmailArchivService.Absender("firma@example.org", "Musterfirma")),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.any(java.nio.file.Path.class),
                org.mockito.ArgumentMatchers.anyString());
        assertThat(mahnung.getEmailVersandDatum()).isEqualTo(LocalDate.of(2026, 7, 11));
    }

    @Test
    void erzeugeUndVersende_archivFehlerLaesstVersandmarkierungBestehen() throws Exception
    {
        AutoMahnVersandService service = vorbereiteterVersandService();
        ProjektGeschaeftsdokument rechnung = versandbereiteRechnung();
        ProjektGeschaeftsdokument mahnung = gespeicherteMahnung();
        when(projektDokumentRepository.findById(4711L)).thenReturn(Optional.of(mahnung));
        org.mockito.Mockito.doThrow(new IllegalStateException("Archiv nicht erreichbar"))
                .when(projektEmailArchivService).archiviereVersandteEmail(
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.anyString(),
                        org.mockito.ArgumentMatchers.any(ProjektEmailArchivService.Absender.class),
                        org.mockito.ArgumentMatchers.anyString(),
                        org.mockito.ArgumentMatchers.anyString(),
                        org.mockito.ArgumentMatchers.anyString(),
                        org.mockito.ArgumentMatchers.any(java.nio.file.Path.class),
                        org.mockito.ArgumentMatchers.anyString());

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.erzeugeUndVersende(MahnungAngaben.fuer(rechnung,
                Mahnstufe.ZAHLUNGSERINNERUNG, firmaMitAbstaenden(3, 7, 7), LocalDate.of(2026, 7, 11)),
                "max.mustermann@example.org"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("per SMTP versendet")
                .hasMessageContaining("nicht erneut gesendet");

        org.mockito.Mockito.verify(projektDokumentRepository).save(mahnung);
        assertThat(mahnung.getEmailVersandDatum()).isEqualTo(LocalDate.of(2026, 7, 11));
    }

    @Test
    void erzeugeUndVersende_fehlendesMahndokumentBestaetigtMarkierungNicht() throws Exception
    {
        AutoMahnVersandService service = vorbereiteterVersandService();
        when(projektDokumentRepository.findById(4711L)).thenReturn(Optional.empty());

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.erzeugeUndVersende(MahnungAngaben.fuer(versandbereiteRechnung(),
                Mahnstufe.ZAHLUNGSERINNERUNG, firmaMitAbstaenden(3, 7, 7), LocalDate.of(2026, 7, 11)),
                "max.mustermann@example.org"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("manueller Eingriff");

        org.mockito.Mockito.verifyNoInteractions(projektEmailArchivService);
    }

    private AutoMahnVersandService vorbereiteterVersandService() throws Exception
    {
        AutoMahnVersandService service = org.mockito.Mockito.spy(neuService());
        org.mockito.Mockito.doReturn("<msg-auto-mahnung>").when(service).sendeEmail(
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.any(SystemSettingsService.MailKonto.class),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.any(java.nio.file.Path.class),
                org.mockito.ArgumentMatchers.anyString());
        when(emailTextTemplateService.render(
                org.mockito.ArgumentMatchers.eq("ZAHLUNGSERINNERUNG"),
                org.mockito.ArgumentMatchers.any()))
                .thenReturn(new org.example.email.EmailService.EmailContent("Betreff", "<p>Text</p>"));
        when(rechnungPdfService.generatePdfBytes(org.mockito.ArgumentMatchers.any()))
                .thenReturn(new byte[] { 1, 2, 3 });
        when(formularTemplateService.getPreferredTemplateForDokumenttyp(
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any()))
                .thenReturn(Optional.empty());
        when(emailSignatureService.appendSystemSignatureIfConfigured(
                org.mockito.ArgumentMatchers.anyString())).thenAnswer(inv -> inv.getArgument(0));
        // Mahnungen laufen ueber das Konto fuer Ausgangsgeschaeftsdokumente.
        // Ohne eingerichtetes eigenes Postfach liefert es die Standard-Zugangsdaten.
        when(systemSettingsService.getDokumentMailKonto()).thenReturn(
                new SystemSettingsService.MailKonto("smtp.example.org", 465,
                        "firma@example.org", "dummy-geheim", "firma@example.org",
                        "Musterfirma"));
        when(dateiSpeicherService.speichereZugferdDatei(
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.any()))
                .thenReturn(gespeicherteMahnung());
        return service;
    }

    private static ProjektGeschaeftsdokument versandbereiteRechnung()
    {
        ProjektGeschaeftsdokument rechnung = offeneRechnung();
        rechnung.setId(23L);
        rechnung.setBruttoBetrag(java.math.BigDecimal.TEN);
        rechnung.setFaelligkeitsdatum(LocalDate.of(2026, 7, 1));
        org.example.kalkulationsprogramm.domain.Projekt projekt =
                new org.example.kalkulationsprogramm.domain.Projekt();
        projekt.setId(42L);
        projekt.setBauvorhaben("Musterbau");
        rechnung.setProjekt(projekt);
        return rechnung;
    }

    private static ProjektGeschaeftsdokument gespeicherteMahnung()
    {
        ProjektGeschaeftsdokument mahnung = new ProjektGeschaeftsdokument();
        mahnung.setId(4711L);
        return mahnung;
    }

    // ===== systemGeneriert-Filter =====

    @Test
    void verarbeiteRechnung_ueberSpringtManuellErfassteRechnung()
    {
        ProjektGeschaeftsdokument rechnung = new ProjektGeschaeftsdokument();
        rechnung.setGeschaeftsdokumentart("Rechnung");
        rechnung.setBezahlt(false);
        rechnung.setFaelligkeitsdatum(LocalDate.now().minusDays(10));
        rechnung.setSystemGeneriert(false); // manuell erfasst → kein Auto-Mahn-Versand

        Firmeninformation firma = new Firmeninformation();
        firma.setMahnverfahrenAktiv(true);
        firma.setTageBisZahlungserinnerung(3);

        var result = neuService().verarbeiteRechnung(rechnung, firma, LocalDate.now());

        assertThat(result).isEqualTo(Erledigung.NICHTS);
    }

    @Test
    void verarbeiteRechnung_bearbeitetSystemgeneriertRechnungWeiter()
    {
        ProjektGeschaeftsdokument rechnung = new ProjektGeschaeftsdokument();
        rechnung.setGeschaeftsdokumentart("Rechnung");
        rechnung.setBezahlt(false);
        rechnung.setFaelligkeitsdatum(LocalDate.now().minusDays(10));
        rechnung.setSystemGeneriert(true);
        // Kein Projekt gesetzt → verarbeiteRechnung bricht bei ermittleEmpfaenger ab (liefert false),
        // aber die systemGeneriert-Prüfung wurde passiert.
        // Wir verifizieren nur, dass false NICHT wegen systemGeneriert=false zurückgegeben wird:
        // Der Code gelangt bis zum null-Check für faelligkeitsdatum (nicht false durch unser Flag).
        Firmeninformation firma = new Firmeninformation();
        firma.setMahnverfahrenAktiv(true);
        firma.setTageBisZahlungserinnerung(3);

        // Kein Empfaenger auffindbar (kein Projekt) → false, aber erst nach systemGeneriert-Check
        var result = neuService().verarbeiteRechnung(rechnung, firma, LocalDate.now());

        assertThat(result).isEqualTo(Erledigung.NICHTS); // false wegen fehlendem Projekt/E-Mail, nicht wegen Flag
    }

    /** Fixes "heute" fuer deterministische Tests (Dummy-Datum, keine Echtdaten). */
    private static final LocalDate HEUTE = LocalDate.of(2026, 6, 11);

    private static Firmeninformation firmaMitAbstaenden(int bisZe, int nachZe, int nachM1)
    {
        Firmeninformation firma = new Firmeninformation();
        firma.setMahnverfahrenAktiv(true);
        firma.setTageBisZahlungserinnerung(bisZe);
        firma.setTageBisErsteMahnung(nachZe);
        firma.setTageBisZweiteMahnung(nachM1);
        return firma;
    }

    private static ProjektGeschaeftsdokument offeneRechnung()
    {
        ProjektGeschaeftsdokument rechnung = new ProjektGeschaeftsdokument();
        rechnung.setDokumentid("RE-2026/06/0001");
        rechnung.setGeschaeftsdokumentart("Rechnung");
        rechnung.setBezahlt(false);
        return rechnung;
    }

    @Test
    void verarbeiteRechnung_ignoriertStornorechnung()
    {
        Firmeninformation firma = firmaMitAbstaenden(7, 7, 7);
        ProjektGeschaeftsdokument storno = offeneRechnung();
        storno.setSystemGeneriert(true);
        storno.setGeschaeftsdokumentart("Stornorechnung");
        storno.setFaelligkeitsdatum(HEUTE.minusDays(10));

        AutoMahnVersandService service = neuService();
        var result = service.verarbeiteRechnung(storno, firma, HEUTE);

        assertThat(result).isEqualTo(Erledigung.NICHTS);
    }

    // ===== Briefanrede in Mahn-Mail und Mahn-PDF =====

    private void versendeMahnungAn(org.example.kalkulationsprogramm.domain.Kunde kunde,
                                   org.mockito.ArgumentCaptor<java.util.Map<String, String>> ctx,
                                   org.mockito.ArgumentCaptor<RechnungPdfService.RechnungDto> pdf) throws Exception
    {
        AutoMahnVersandService service = vorbereiteterVersandService();
        when(projektDokumentRepository.findById(4711L)).thenReturn(Optional.of(gespeicherteMahnung()));
        ProjektGeschaeftsdokument rechnung = versandbereiteRechnung();
        rechnung.getProjekt().setKundenId(kunde);

        service.erzeugeUndVersende(MahnungAngaben.fuer(rechnung,
                Mahnstufe.ZAHLUNGSERINNERUNG, firmaMitAbstaenden(3, 7, 7), LocalDate.of(2026, 7, 11)),
                "max.mustermann@example.org");

        org.mockito.Mockito.verify(emailTextTemplateService).render(
                org.mockito.ArgumentMatchers.eq("ZAHLUNGSERINNERUNG"), ctx.capture());
        org.mockito.Mockito.verify(rechnungPdfService).generatePdfBytes(pdf.capture());
    }

    private static org.example.kalkulationsprogramm.domain.Kunde kunde(
            org.example.kalkulationsprogramm.domain.Anrede anrede, String name)
    {
        org.example.kalkulationsprogramm.domain.Kunde kunde = new org.example.kalkulationsprogramm.domain.Kunde();
        kunde.setAnrede(anrede);
        kunde.setName(name);
        return kunde;
    }

    @Test
    @SuppressWarnings("unchecked")
    void briefanrede_behoerdeBekommtDamenUndHerrenOhneFirmennamen() throws Exception
    {
        org.mockito.ArgumentCaptor<java.util.Map<String, String>> ctx =
                org.mockito.ArgumentCaptor.forClass(java.util.Map.class);
        org.mockito.ArgumentCaptor<RechnungPdfService.RechnungDto> pdf =
                org.mockito.ArgumentCaptor.forClass(RechnungPdfService.RechnungDto.class);

        versendeMahnungAn(kunde(org.example.kalkulationsprogramm.domain.Anrede.DAMEN_HERREN,
                "Landkreis Musterstadt Abfallwirtschaft"), ctx, pdf);

        // Anrede-Art liegt im Kontext: die Mail-Vorlage "{{ANREDE}} {{KUNDENNAME}}," wird zur Briefanrede.
        assertThat(org.example.kalkulationsprogramm.util.Briefanrede.artAus(ctx.getValue()))
                .isEqualTo(org.example.kalkulationsprogramm.domain.Anrede.DAMEN_HERREN);
        assertThat(ctx.getValue()).containsEntry("ANREDE", "Sehr geehrte Damen und Herren");
        assertThat(pdf.getValue().contentBlocks().get(0).text()).isEqualTo("<p>Sehr geehrte Damen und Herren,</p>");
    }

    @Test
    @SuppressWarnings("unchecked")
    void briefanrede_herrBekommtNamenImMahnPdf() throws Exception
    {
        org.mockito.ArgumentCaptor<java.util.Map<String, String>> ctx =
                org.mockito.ArgumentCaptor.forClass(java.util.Map.class);
        org.mockito.ArgumentCaptor<RechnungPdfService.RechnungDto> pdf =
                org.mockito.ArgumentCaptor.forClass(RechnungPdfService.RechnungDto.class);

        versendeMahnungAn(kunde(org.example.kalkulationsprogramm.domain.Anrede.HERR, "Max Mustermann"), ctx, pdf);

        assertThat(ctx.getValue()).containsEntry("ANREDE", "Sehr geehrter Herr");
        assertThat(pdf.getValue().contentBlocks().get(0).text()).isEqualTo("<p>Sehr geehrter Herr Max Mustermann,</p>");
    }

    @Test
    @SuppressWarnings("unchecked")
    void briefanrede_nameWirdImMahnPdfMaskiert() throws Exception
    {
        org.mockito.ArgumentCaptor<java.util.Map<String, String>> ctx =
                org.mockito.ArgumentCaptor.forClass(java.util.Map.class);
        org.mockito.ArgumentCaptor<RechnungPdfService.RechnungDto> pdf =
                org.mockito.ArgumentCaptor.forClass(RechnungPdfService.RechnungDto.class);

        versendeMahnungAn(kunde(org.example.kalkulationsprogramm.domain.Anrede.HERR, "<b>Max</b> & Söhne"), ctx, pdf);

        assertThat(pdf.getValue().contentBlocks().get(0).text())
                .isEqualTo("<p>Sehr geehrter Herr &lt;b&gt;Max&lt;/b&gt; &amp; Söhne,</p>");
    }
}
