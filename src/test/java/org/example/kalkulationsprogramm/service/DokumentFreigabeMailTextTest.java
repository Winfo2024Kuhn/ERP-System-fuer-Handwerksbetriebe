package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.example.email.MailAufbau;
import org.junit.jupiter.api.Test;

import jakarta.mail.internet.MimeMultipart;

/** Der Freigabe-Block, wie ihn Empfänger ohne HTML-Ansicht lesen. */
class DokumentFreigabeMailTextTest {

    /** In der mitgeschickten Textfassung steht die Adresse hinter dem Button und noch einmal allein. */
    @Test
    void freigabeBlock_inDerTextfassungDerMail() throws Exception {
        String url = "https://example.test/freigabe/abc?quelle=mail&lang=de";
        MimeMultipart mixed = new MimeMultipart("mixed");

        MailAufbau.fuegeInhaltHinzu(mixed,
                DokumentFreigabeService.buildFreigabeBlockHtml(url, "Angebot", 14, null));

        var alternative = (MimeMultipart) mixed.getBodyPart(0).getContent();
        assertThat(alternative.getBodyPart(0).getContent()).isEqualTo("""
                Angebot digital prüfen und annehmen

                Sie können dieses Angebot bequem online ansehen und mit einem Klick verbindlich annehmen.

                Jetzt ansehen und annehmen: %1$s

                Falls der Button nicht funktioniert, öffnen Sie diese Adresse im Browser:

                %1$s

                Der Link ist 14 Tage gültig.""".formatted(url));
    }
}
