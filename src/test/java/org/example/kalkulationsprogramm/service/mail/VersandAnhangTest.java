package org.example.kalkulationsprogramm.service.mail;

import static org.assertj.core.api.Assertions.assertThat;

import org.example.email.EmailService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockMultipartFile;

class VersandAnhangTest {

    @Test
    void hochgeladeneDateiBekommtBereinigtenNamenUndTypAusDerEndung() throws Exception {
        var datei = new MockMultipartFile("attachments", "../../Angebot Max Mustermann.pdf", "application/x-pdf",
                new byte[] { 1, 2, 3 });

        EmailService.Attachment anhang = VersandAnhang.aus(datei);

        assertThat(anhang.filename()).isEqualTo("Angebot Max Mustermann.pdf");
        assertThat(anhang.mimeType()).isEqualTo("application/pdf");
        assertThat(anhang.data()).containsExactly(1, 2, 3);
        assertThat(anhang.file()).isNull();
    }

    @Test
    void weitergeleiteteHtmlDateiGehtNieAlsHtmlHinaus() throws Exception {
        var datei = new MockMultipartFile("attachments", "zeichnung.html", "text/html; charset=utf-8", new byte[] { 1 });

        assertThat(VersandAnhang.aus(datei).mimeType()).isEqualTo("application/octet-stream");
    }

    @Test
    void ohneNamenRueckfallAttachmentUndErlaubterClientTyp() throws Exception {
        var datei = new MockMultipartFile("attachments", null, "Image/PNG; name=foto", new byte[] { 1 });

        EmailService.Attachment anhang = VersandAnhang.aus(datei);

        assertThat(anhang.filename()).isEqualTo("attachment");
        assertThat(anhang.mimeType()).isEqualTo("image/png");
    }

    @Test
    void gespeicherteBytesMitGeratenemTyp() {
        EmailService.Attachment anhang = VersandAnhang.aus(new byte[] { 7 }, "C:\\Ablage\\plan<1>.pdf",
                "binary/octet-stream");

        assertThat(anhang.filename()).isEqualTo("plan_1_.pdf");
        assertThat(anhang.mimeType()).isEqualTo("application/pdf");
        assertThat(anhang.data()).containsExactly(7);
    }

    @Test
    void ohneTypUndOhneEndungNeutral() {
        assertThat(VersandAnhang.aus(new byte[0], "LIESMICH", null).mimeType()).isEqualTo("application/octet-stream");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "NULL", value = {
            "Angebot.pdf|Angebot.pdf",
            "../../etc/passwd|passwd",
            "..\\..\\etc/pass:wd?.pdf|pass_wd_.pdf",
            "a*b\"c<d>e:f.pdf|a_b_c_d_e_f.pdf",
            "ordner/|anhang",
            "'   '|anhang",
            "NULL|anhang"
    })
    void sichererNameOhnePfadUndVerboteneZeichen(String roh, String erwartet) {
        assertThat(VersandAnhang.sichererName(roh, "anhang")).isEqualTo(erwartet);
    }

    @Test
    void nullZeichenUndSenkrechterStrichWerdenErsetzt() {
        assertThat(VersandAnhang.sichererName("a\u0000b|c.pdf", "anhang")).isEqualTo("a_b_c.pdf");
    }
}
