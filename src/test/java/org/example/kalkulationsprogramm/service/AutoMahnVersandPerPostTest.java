package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.example.email.EmailService;
import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.Mahnstufe;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.Zugferd.ZugferdDaten;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.example.kalkulationsprogramm.service.AutoMahnVersandService.Erledigung;
import org.example.kalkulationsprogramm.service.mail.SentMailArchiver;
import org.example.kalkulationsprogramm.service.mahnwesen.MahnungAblage;
import org.example.kalkulationsprogramm.service.mahnwesen.MahnungPdfBau;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** Mahnlauf bei Kunden ohne E-Mail-Adresse: Mahnung ablegen statt überspringen, nichts verschicken. */
@ExtendWith({ MockitoExtension.class, OutputCaptureExtension.class })
class AutoMahnVersandPerPostTest
{
    private static final LocalDate HEUTE = LocalDate.of(2026, 12, 28);

    @Mock FirmeninformationRepository firmaRepository;
    @Mock ProjektDokumentRepository projektDokumentRepository;
    @Mock AusgangsGeschaeftsDokumentRepository ausgangsRepository;
    @Mock DateiSpeicherService dateiSpeicherService;
    @Mock RechnungPdfService rechnungPdfService;
    @Mock EmailTextTemplateService emailTextTemplateService;
    @Mock SystemSettingsService systemSettingsService;
    @Mock FormularTemplateService formularTemplateService;
    @Mock FormularTextbausteinDefaultService textbausteinDefaults;
    @Mock EmailSignatureService emailSignatureService;
    @Mock ProjektEmailArchivService projektEmailArchivService;
    @Mock SentMailArchiver sentMailArchiver;

    private final Firmeninformation firma = new Firmeninformation();
    private final Kunde kunde = new Kunde();
    private final ProjektGeschaeftsdokument rechnung = new ProjektGeschaeftsdokument();
    private final ProjektGeschaeftsdokument gespeichert = new ProjektGeschaeftsdokument();
    private AutoMahnVersandService service;

    @BeforeEach
    void setUp()
    {
        firma.setMahnverfahrenAktiv(true);
        firma.setTageBisZahlungserinnerung(7);
        firma.setTageBisErsteMahnung(10);
        firma.setTageBisZweiteMahnung(20);
        firma.setMahnverfahrenNeuesZahlungszielTage(30);
        kunde.setName("Max Mustermann");
        Projekt projekt = new Projekt();
        projekt.setId(42L);
        projekt.setKundenId(kunde);
        rechnung.setId(23L);
        rechnung.setDokumentid("RE-2026/12/0001");
        rechnung.setGeschaeftsdokumentart("Rechnung");
        rechnung.setSystemGeneriert(true);
        rechnung.setBruttoBetrag(new BigDecimal("119.00"));
        rechnung.setGutgeschrieben(new BigDecimal("19.00"));
        rechnung.setFaelligkeitsdatum(HEUTE.minusDays(10));
        rechnung.setProjekt(projekt);
        gespeichert.setId(4711L);

        lenient().when(rechnungPdfService.generatePdfBytes(any())).thenReturn(new byte[] { 1 });
        lenient().when(formularTemplateService.getPreferredTemplateForDokumenttyp(anyString(), any()))
                .thenReturn(Optional.empty());
        lenient().when(dateiSpeicherService.speichereZugferdDatei(any(), anyString(), anyLong(), any()))
                .thenReturn(gespeichert);
        service = spy(new AutoMahnVersandService(firmaRepository, projektDokumentRepository,
                emailTextTemplateService, systemSettingsService, emailSignatureService,
                projektEmailArchivService, sentMailArchiver,
                new MahnungPdfBau(ausgangsRepository, rechnungPdfService, formularTemplateService,
                        textbausteinDefaults),
                new MahnungAblage(dateiSpeicherService, projektDokumentRepository)));
    }

    private void nichtsVerschickt() throws Exception
    {
        verify(service, never()).sendeEmail(any(), any(), any(), any(), any(), any());
        // Auch keine E-Mail-Vorlage nötig.
        verifyNoInteractions(emailTextTemplateService, emailSignatureService, projektEmailArchivService);
    }

    @Test
    void ohneEmailLiegtDieMahnungZumDruckenBereit() throws Exception
    {
        gespeichert.setFaelligkeitsdatum(HEUTE.plusDays(10));

        assertThat(service.verarbeiteRechnung(rechnung, firma, HEUTE)).isEqualTo(Erledigung.ZUM_DRUCKEN);

        ArgumentCaptor<ZugferdDaten> daten = ArgumentCaptor.forClass(ZugferdDaten.class);
        verify(dateiSpeicherService).speichereZugferdDatei(any(Path.class),
                eq("Mahnung_ZAHLUNGSERINNERUNG_RE-2026_12_0001-Z.pdf"), eq(42L), daten.capture());
        assertThat(daten.getValue().getRechnungsnummer()).isEqualTo("RE-2026/12/0001-Z");
        assertThat(daten.getValue().getMahnstufe()).isEqualTo("ZAHLUNGSERINNERUNG");
        assertThat(daten.getValue().getReferenzDokumentId()).isEqualTo(23L);
        assertThat(daten.getValue().getBetrag()).isEqualByComparingTo("100.00");
        assertThat(daten.getValue().getRechnungsdatum()).isEqualTo(HEUTE);
        assertThat(gespeichert.isPerPost()).isTrue();
        assertThat(gespeichert.getGedrucktAm()).isNull();
        // Die Frist läuft erst ab dem Druck.
        assertThat(gespeichert.getFaelligkeitsdatum()).isNull();
        assertThat(gespeichert.getFristLautBrief()).isEqualTo(HEUTE.plusDays(10));
        assertThat(gespeichert.getEmailVersandDatum()).isNull();
        nichtsVerschickt();
    }

    @Test
    void laufZaehltZumDruckenGetrenntVomVersand()
    {
        when(firmaRepository.findById(1L)).thenReturn(Optional.of(firma));
        rechnung.setFaelligkeitsdatum(LocalDate.now().minusDays(10));
        kunde.setKundenEmails(List.of("  "));
        when(projektDokumentRepository.findOffeneGeschaeftsdokumenteFuerMahnlauf()).thenReturn(List.of(rechnung));

        assertThat(service.fuehreMahnlaufAus()).isEqualTo(new AutoMahnVersandService.MahnlaufErgebnis(
                AutoMahnVersandService.MahnlaufStatus.AUSGEFUEHRT, 0, 1, 0));
    }

    @Test
    void dieselbeStufeWirdNieEinZweitesMalAngelegt()
    {
        gespeichert.setMahnstufe(Mahnstufe.ZAHLUNGSERINNERUNG);
        gespeichert.setPerPost(true);
        gespeichert.setRechnungsdatum(HEUTE.minusDays(90));
        rechnung.getMahnungen().add(gespeichert);

        assertThat(service.verarbeiteRechnung(rechnung, firma, HEUTE)).isEqualTo(Erledigung.NICHTS);
        verifyNoInteractions(dateiSpeicherService);
    }

    @Test
    void spaeterHinterlegteEmail_naechsteStufeGehtPerEmail(CapturedOutput ausgabe) throws Exception
    {
        ProjektGeschaeftsdokument gedruckt = new ProjektGeschaeftsdokument();
        gedruckt.setMahnstufe(Mahnstufe.ZAHLUNGSERINNERUNG);
        gedruckt.setPerPost(true);
        gedruckt.setGedrucktAm(HEUTE.minusDays(11));
        rechnung.getMahnungen().add(gedruckt);
        kunde.setKundenEmails(List.of("max.mustermann@example.org"));
        gespeichert.setFaelligkeitsdatum(HEUTE.plusDays(20));
        when(emailTextTemplateService.render(eq("ERSTE_MAHNUNG"), any()))
                .thenReturn(new EmailService.EmailContent("Betreff", "<p>Text</p>"));
        when(emailSignatureService.appendSystemSignatureIfConfigured(anyString())).thenAnswer(i -> i.getArgument(0));
        when(systemSettingsService.getDokumentMailKonto()).thenReturn(new SystemSettingsService.MailKonto(
                "smtp.example.org", 465, "firma@example.org", "dummy-geheim", "firma@example.org", "Musterfirma"));
        doReturn("<msg>").when(service).sendeEmail(any(), any(), any(), any(), any(), any());
        when(projektDokumentRepository.findById(4711L)).thenReturn(Optional.of(gespeichert));

        assertThat(service.verarbeiteRechnung(rechnung, firma, HEUTE)).isEqualTo(Erledigung.VERSENDET);

        // Die Adresse des Kunden gehört nicht ins Log (DSGVO), die Rechnungsnummer reicht.
        assertThat(ausgabe).contains("RE-2026/12/0001 versendet").doesNotContain("max.mustermann@example.org");
        assertThat(gespeichert.isPerPost()).isFalse();
        assertThat(gespeichert.getEmailVersandDatum()).isEqualTo(HEUTE);
        assertThat(gespeichert.getFaelligkeitsdatum()).isEqualTo(HEUTE.plusDays(20));
        assertThat(gespeichert.getFristLautBrief()).isNull();
        assertThat(gedruckt.isPerPost()).isTrue();
        assertThat(gedruckt.getGedrucktAm()).isEqualTo(HEUTE.minusDays(11));
    }

    @Test
    void ohneKundenGibtEsKeinenEmpfaengerUndKeinenBrief()
    {
        rechnung.getProjekt().setKundenId(null);

        assertThat(service.verarbeiteRechnung(rechnung, firma, HEUTE)).isEqualTo(Erledigung.NICHTS);
        verifyNoInteractions(dateiSpeicherService);
    }
}
