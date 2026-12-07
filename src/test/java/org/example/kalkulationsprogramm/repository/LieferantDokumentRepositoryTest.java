package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailAttachment;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Belegt u. a. die Nachlauf-Queries für E-Rechnungen
 * ({@link LieferantDokumentRepository#findIdsMitXmlAnzeigedatei} und
 * {@link EmailAttachmentRepository#findIdsXmlAnhaengeOhneVermerk}).
 * <p>
 * Hintergrund: Mail-Import-Dokumente setzen NICHT {@code LieferantDokument.attachment}
 * (FK attachment_id bleibt null) – sie sind nur über {@code EmailAttachment.lieferantDokument}
 * (Rück-FK) verknüpft und tragen die Datei in {@code gespeicherterDateiname}.
 */
@DataJpaTest
class LieferantDokumentRepositoryTest {

    @Autowired
    private LieferantDokumentRepository lieferantDokumentRepository;

    @Autowired
    private LieferantenRepository lieferantenRepository;

    @Autowired
    private EmailRepository emailRepository;

    @Autowired
    private EmailAttachmentRepository emailAttachmentRepository;

    @Test
    void findIdsMitXmlAnzeigedatei_findetNurBelegeDieNochDieXmlAnzeigen() {
        Lieferanten lieferant = new Lieferanten();
        lieferant.setLieferantenname("Musterlieferant GmbH");
        lieferant = lieferantenRepository.saveAndFlush(lieferant);

        // (1) Anzeige-Datei = .xml -> GEFUNDEN (auch großgeschrieben)
        LieferantDokument xmlDoc = neuesDokument(lieferant, "Rechnung2026-0814.xml");
        LieferantDokument xmlGross = neuesDokument(lieferant, "RECHNUNG2026-0815.XML");
        // (2) .pdf -> NICHT gefunden
        LieferantDokument pdfDoc = neuesDokument(lieferant, "ReNr. 2026-0814.pdf");
        // (3) ohne Datei -> NICHT gefunden
        LieferantDokument ohneDatei = neuesDokument(lieferant, null);
        // (4) Umwandlung schon versucht und als Lesefassung markiert -> NICHT gefunden
        LieferantDokument schonLesefassung = neuesDokument(lieferant, "merkwuerdig.xml");
        schonLesefassung.setLesefassung(true);
        lieferantDokumentRepository.saveAllAndFlush(List.of(xmlDoc, xmlGross, pdfDoc, ohneDatei, schonLesefassung));

        // (5) .xml ABER mit gesetztem LieferantDokument.attachment -> NICHT gefunden
        Email email = new Email();
        email.setMessageId("msg-1@example.com");
        email.setDirection(EmailDirection.IN);
        email = emailRepository.saveAndFlush(email);
        LieferantDokument mitAttachment = neuesDokument(lieferant, "mit_attachment.xml");
        mitAttachment.setAttachment(anhang(email, "beleg.xml"));
        lieferantDokumentRepository.saveAndFlush(mitAttachment);

        assertThat(lieferantDokumentRepository.findIdsMitXmlAnzeigedatei(0L, PageRequest.of(0, 50)))
                .containsExactly(xmlDoc.getId(), xmlGross.getId());
        // Blockweise: Seitengröße und „nach dieser ID“ greifen
        assertThat(lieferantDokumentRepository.findIdsMitXmlAnzeigedatei(0L, PageRequest.of(0, 1)))
                .containsExactly(xmlDoc.getId());
        assertThat(lieferantDokumentRepository.findIdsMitXmlAnzeigedatei(xmlDoc.getId(), PageRequest.of(0, 50)))
                .containsExactly(xmlGross.getId());
        assertThat(lieferantDokumentRepository.findIdsMitXmlAnzeigedatei(Long.MAX_VALUE, PageRequest.of(0, 50)))
                .isEmpty();
    }

    @Test
    void findIdsXmlAnhaengeOhneVermerk_findetNurXmlAnhaengeAnBelegenOhneOriginalXml() {
        Lieferanten lieferant = new Lieferanten();
        lieferant.setLieferantenname("Musterlieferant GmbH");
        lieferant = lieferantenRepository.saveAndFlush(lieferant);
        Email email = new Email();
        email.setMessageId("msg-paar@example.com");
        email.setDirection(EmailDirection.IN);
        email = emailRepository.saveAndFlush(email);

        // (1) altes PDF+XML-Paar: XML hängt am Beleg, ist aber nicht vermerkt -> GEFUNDEN
        LieferantDokument altesPaar = lieferantDokumentRepository.saveAndFlush(neuesDokument(lieferant, "uuid_re.pdf"));
        EmailAttachment xmlOhneVermerk = anhangAn(email, "re.xml", altesPaar);
        // die PDF desselben Belegs -> NICHT gefunden
        anhangAn(email, "re.pdf", altesPaar);
        // (2) XML schon vermerkt -> NICHT gefunden
        LieferantDokument vermerkt = neuesDokument(lieferant, "uuid_re2.pdf");
        vermerkt.setOriginalXmlDateiname("uuid_re2.xml");
        vermerkt = lieferantDokumentRepository.saveAndFlush(vermerkt);
        anhangAn(email, "re2.xml", vermerkt);
        // (3) XML ohne Beleg -> NICHT gefunden
        anhang(email, "lose.xml");

        assertThat(emailAttachmentRepository.findIdsXmlAnhaengeOhneVermerk(0L, PageRequest.of(0, 50)))
                .containsExactly(xmlOhneVermerk.getId());
        assertThat(emailAttachmentRepository.findIdsXmlAnhaengeOhneVermerk(xmlOhneVermerk.getId(),
                PageRequest.of(0, 50))).isEmpty();
    }

    @Test
    void findetBelegUeberDenNamenSeinerOriginalXml() {
        Lieferanten lieferant = new Lieferanten();
        lieferant.setLieferantenname("Musterlieferant GmbH");
        lieferant = lieferantenRepository.saveAndFlush(lieferant);
        LieferantDokument beleg = neuesDokument(lieferant, "uuid_re.pdf");
        beleg.setOriginalXmlDateiname("uuid_re.xml");
        beleg = lieferantDokumentRepository.saveAndFlush(beleg);

        assertThat(lieferantDokumentRepository
                .findFirstByLieferantIdAndOriginalXmlDateinameOrderByIdAsc(lieferant.getId(), "uuid_re.xml"))
                .map(LieferantDokument::getId).contains(beleg.getId());
        assertThat(lieferantDokumentRepository
                .findFirstByLieferantIdAndOriginalXmlDateinameOrderByIdAsc(lieferant.getId() + 1, "uuid_re.xml"))
                .isEmpty();
    }

    private EmailAttachment anhangAn(Email email, String dateiname, LieferantDokument dokument) {
        EmailAttachment att = anhang(email, dateiname);
        att.setLieferantDokument(dokument);
        return emailAttachmentRepository.saveAndFlush(att);
    }

    private LieferantDokument neuesDokument(Lieferanten lieferant, String gespeicherterDateiname) {
        LieferantDokument doc = new LieferantDokument();
        doc.setLieferant(lieferant);
        doc.setTyp(LieferantDokumentTyp.RECHNUNG);
        doc.setGespeicherterDateiname(gespeicherterDateiname);
        doc.setUploadDatum(LocalDateTime.now());
        return doc;
    }

    @Test
    void zaehltNurSichtbareDokumenttypenDesAngefragtenLieferanten() {
        Lieferanten lieferant = new Lieferanten();
        lieferant.setLieferantenname("Muster Lieferant GmbH");
        lieferant = lieferantenRepository.saveAndFlush(lieferant);
        Lieferanten andererLieferant = new Lieferanten();
        andererLieferant.setLieferantenname("Muster Metall GmbH");
        andererLieferant = lieferantenRepository.saveAndFlush(andererLieferant);

        LieferantDokument rechnung = neuesDokument(lieferant, "rechnung.pdf");
        LieferantDokument angebot = neuesDokument(lieferant, "angebot.pdf");
        angebot.setTyp(LieferantDokumentTyp.ANGEBOT);
        LieferantDokument fremdeRechnung = neuesDokument(andererLieferant, "fremde-rechnung.pdf");
        lieferantDokumentRepository.saveAllAndFlush(List.of(rechnung, angebot, fremdeRechnung));

        assertThat(lieferantDokumentRepository.zaehleByLieferantIdAndTypIn(lieferant.getId(),
                List.of(LieferantDokumentTyp.RECHNUNG))).isEqualTo(1);
        assertThat(lieferantDokumentRepository.zaehleByLieferantIdAndTypIn(lieferant.getId(),
                List.of(LieferantDokumentTyp.RECHNUNG, LieferantDokumentTyp.ANGEBOT))).isEqualTo(2);
        assertThat(lieferantDokumentRepository.zaehleByLieferantIdAndTypIn(lieferant.getId(),
                List.of(LieferantDokumentTyp.LIEFERSCHEIN))).isZero();
    }

    @Test
    void findetAnhaengeGesperrterDokumenttypenInBeidenVerknuepfungsrichtungen() {
        Lieferanten lieferant = new Lieferanten();
        lieferant.setLieferantenname("Muster Lieferant GmbH");
        lieferant = lieferantenRepository.saveAndFlush(lieferant);
        Email email = new Email();
        email.setMessageId("msg-rechte@example.com");
        email.setDirection(EmailDirection.IN);
        email = emailRepository.saveAndFlush(email);

        // (1) Bezug über LieferantDokument.attachment (RECHNUNG) -> gesperrt
        EmailAttachment ueberDokument = anhang(email, "rechnung-a.pdf");
        LieferantDokument rechnungA = neuesDokument(lieferant, "rechnung-a.pdf");
        rechnungA.setAttachment(ueberDokument);
        lieferantDokumentRepository.saveAndFlush(rechnungA);

        // (2) Mail-Import: nur Rück-FK EmailAttachment.lieferantDokument (RECHNUNG), attachment_id bleibt leer
        LieferantDokument rechnungB = lieferantDokumentRepository.saveAndFlush(neuesDokument(lieferant, "rechnung-b.pdf"));
        EmailAttachment ueberRueckFk = anhang(email, "rechnung-b.pdf");
        ueberRueckFk.setLieferantDokument(rechnungB);
        emailAttachmentRepository.saveAndFlush(ueberRueckFk);

        // (3) Lieferschein -> bei gesperrter RECHNUNG nicht betroffen
        EmailAttachment lieferschein = anhang(email, "ls.pdf");
        LieferantDokument ls = neuesDokument(lieferant, "ls.pdf");
        ls.setTyp(LieferantDokumentTyp.LIEFERSCHEIN);
        ls.setAttachment(lieferschein);
        lieferantDokumentRepository.saveAndFlush(ls);

        // (4) Anhang ohne jedes Dokument -> nicht betroffen
        EmailAttachment ohneDokument = anhang(email, "foto.jpg");

        var ids = List.of(ueberDokument.getId(), ueberRueckFk.getId(), lieferschein.getId(), ohneDokument.getId());

        assertThat(lieferantDokumentRepository.findAnhangIdsMitDokumentTyp(ids,
                List.of(LieferantDokumentTyp.RECHNUNG)))
                .containsExactlyInAnyOrder(ueberDokument.getId(), ueberRueckFk.getId());
        assertThat(lieferantDokumentRepository.findAnhangIdsMitDokumentTyp(ids,
                List.of(LieferantDokumentTyp.LIEFERSCHEIN))).containsExactly(lieferschein.getId());
        assertThat(lieferantDokumentRepository.findAnhangIdsMitDokumentTyp(ids,
                List.of(LieferantDokumentTyp.ANGEBOT))).isEmpty();
        assertThat(lieferantDokumentRepository.findAnhangIdsMitDokumentTyp(List.of(-1L, 0L, Long.MAX_VALUE),
                List.of(LieferantDokumentTyp.RECHNUNG))).isEmpty();
    }

    private EmailAttachment anhang(Email email, String dateiname) {
        EmailAttachment att = new EmailAttachment();
        att.setEmail(email);
        att.setOriginalFilename(dateiname);
        att.setStoredFilename("uuid_" + dateiname);
        return emailAttachmentRepository.saveAndFlush(att);
    }
}
