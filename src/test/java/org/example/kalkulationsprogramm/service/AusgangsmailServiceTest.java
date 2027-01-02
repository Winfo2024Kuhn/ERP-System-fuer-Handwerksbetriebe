package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import org.example.email.EmailService;
import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailAttachment;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.repository.AnfrageDokumentRepository;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.multipart.MultipartFile;

/** Gespeicherte Anhänge einer Ausgangsmail tragen nur bereinigte Typen (sie werden später weitergeleitet). */
@ExtendWith(MockitoExtension.class)
class AusgangsmailServiceTest {

    @Mock EmailRepository emailRepository;
    @Mock ProjektRepository projektRepository;
    @Mock AnfrageRepository anfrageRepository;
    @Mock LieferantenRepository lieferantenRepository;
    @Mock EmailLieferantVerknuepfungService verknuepfung;
    @Mock DateiSpeicherService dateiSpeicherService;
    @Mock ProjektDokumentRepository projektDokumentRepository;
    @Mock AnfrageDokumentRepository anfrageDokumentRepository;
    @InjectMocks AusgangsmailService service;

    @TempDir Path ablage;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "mailAttachmentDir", ablage.toString());
    }

    @Test
    void speichertNurBereinigteAnhangTypen() {
        when(dateiSpeicherService.ladeDokumentAlsResource("angebot_9.pdf"))
                .thenReturn(new ByteArrayResource(new byte[] { 1 }));
        var hochgeladen = new MockMultipartFile("attachments", "plan.pdf", "application/x-pdf", new byte[] { 2 });
        var weitergeleitet = new EmailService.Attachment(new byte[] { 3 }, "zeichnung.html", "text/html; charset=utf-8");
        var anhaenge = new AusgangsmailService.Anhaenge("angebot_9.pdf", "Angebot Max Mustermann.pdf",
                "binary/octet-stream", new MultipartFile[] { hochgeladen }, List.of(weitergeleitet));

        Email email = service.speichere(new AusgangsmailService.Ausgangsmail("<id@example.com>",
                "buero@example.com", " Musterbau\n GmbH ", null, "max@example.com", null, "Angebot", "<p>Hallo</p>",
                null, null, null, null, anhaenge));

        assertThat(email.getFromAddress()).isEqualTo("buero@example.com");
        assertThat(email.getFromAnzeigename()).isEqualTo("Musterbau GmbH");
        assertThat(email.getAttachments()).extracting(EmailAttachment::getMimeType)
                .containsExactly("application/pdf", "application/pdf", "application/octet-stream");
    }

    @Test
    void ablagenameOhneWindowsPfadUndOhneNullZeichen() {
        var mitPfad = new MockMultipartFile("attachments", "..\\plan.pdf", "application/pdf", new byte[] { 1 });
        var mitNull = new MockMultipartFile("attachments", "a\u0000b.pdf", "application/pdf", new byte[] { 2 });
        var anhaenge = new AusgangsmailService.Anhaenge(null, null, null, new MultipartFile[] { mitPfad, mitNull });

        Email email = service.speichere(new AusgangsmailService.Ausgangsmail("<id@example.com>",
                "buero@example.com", " Musterbau\n GmbH ", null, "max@example.com", null, "Plan", "<p>Hallo</p>",
                null, null, null, null, anhaenge));

        assertThat(email.getAttachments()).extracting(EmailAttachment::getStoredFilename)
                .satisfiesExactly(
                        n -> assertThat(n).endsWith("_plan.pdf").doesNotContain(".."),
                        n -> assertThat(n).endsWith("_a_b.pdf"));
        assertThat(ablage.toFile().list()).hasSize(2);
    }

    /** Von Hand gemailter Brief: Der Kunde hat jetzt ein Schreiben mit Frist, also läuft sie. */
    @Test
    void ungedruckterMahnbriefPerMailBekommtDieFristDieDaraufSteht() {
        LocalDate frist = LocalDate.of(2027, 1, 8);
        ProjektGeschaeftsdokument brief = new ProjektGeschaeftsdokument();
        brief.setPerPost(true);
        brief.setFristLautBrief(frist);

        service.vermerkeVersand(brief, null);

        assertThat(brief.getEmailVersandDatum()).isNotNull();
        assertThat(brief.getFaelligkeitsdatum()).isEqualTo(frist);
        assertThat(brief.getGedrucktAm()).isNull();
    }

    @Test
    void rechnungPerMailBehaeltIhreFaelligkeit() {
        LocalDate faellig = LocalDate.of(2027, 1, 8);
        ProjektGeschaeftsdokument rechnung = new ProjektGeschaeftsdokument();
        rechnung.setFaelligkeitsdatum(faellig);

        service.vermerkeVersand(rechnung, null);

        assertThat(rechnung.getFaelligkeitsdatum()).isEqualTo(faellig);
    }

    @Test
    void sichererZielpfadBleibtImOrdner() {
        assertThat(AusgangsmailService.sichererZielpfad(ablage, "../../etc/passwd").getParent()).isEqualTo(ablage);
        assertThat(AusgangsmailService.sichererZielpfad(ablage, null).getFileName().toString()).endsWith("_attachment");
    }
}
