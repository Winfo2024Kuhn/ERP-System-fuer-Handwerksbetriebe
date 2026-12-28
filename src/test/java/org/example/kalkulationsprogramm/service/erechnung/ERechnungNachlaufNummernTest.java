package org.example.kalkulationsprogramm.service.erechnung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailAttachment;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.repository.EmailAttachmentRepository;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.service.LieferantDokumentDateiService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Nachlauf „alte Nummern“ mit echter Dateisuche und Datenbank; je Beleg eine eigene Transaktion. */
@DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@ExtendWith(OutputCaptureExtension.class)
class ERechnungNachlaufNummernTest {

    private static final String PROFIL = "urn:cen.eu:en16931:2017";

    @Autowired private LieferantDokumentRepository dokumentRepository;
    @Autowired private LieferantGeschaeftsdokumentRepository geschaeftsdokumentRepository;
    @Autowired private EmailAttachmentRepository anhangRepository;
    @Autowired private EmailRepository emailRepository;
    @Autowired private LieferantenRepository lieferantenRepository;
    @Autowired private PlatformTransactionManager transactionManager;

    @TempDir
    Path temp;

    private Lieferanten lieferant;
    private ERechnungNachlauf nachlauf;

    @BeforeEach
    void setUp() {
        lieferant = new Lieferanten();
        lieferant.setLieferantenname("Muster GmbH");
        lieferant = lieferantenRepository.saveAndFlush(lieferant);
        var dateien = new LieferantDokumentDateiService(temp.toString(), temp.toString(),
                temp.resolve("attachments").toString(), temp.resolve("attachments").resolve("lieferanten").toString(),
                anhangRepository);
        nachlauf = new ERechnungNachlauf(dokumentRepository, geschaeftsdokumentRepository, anhangRepository, dateien,
                mock(ERechnungBelegDateien.class), transactionManager);
    }

    @AfterEach
    void aufraeumen() {
        anhangRepository.deleteAll();
        dokumentRepository.deleteAll();
        emailRepository.deleteAll();
        lieferantenRepository.deleteAll();
    }

    @Test
    @DisplayName("Profilkennung wird durch die Nummer aus der XML ersetzt – auch bezahlt und genehmigt, sonst ändert sich nichts")
    void berichtigtNurDieNummer() throws Exception {
        LieferantDokument beleg = beleg("URN:cen.eu:en16931:2017", "uuid_1.xml");
        LieferantGeschaeftsdokument vorher = beleg.getGeschaeftsdaten();
        vorher.setBetragNetto(new BigDecimal("100.00"));
        vorher.setBetragBrutto(new BigDecimal("119.00"));
        vorher.setGenehmigt(true);
        vorher.setBezahlt(true);
        vorher.setBezahltAm(LocalDate.of(2026, 9, 1));
        dokumentRepository.saveAndFlush(beleg);
        schreibe(temp.resolve("uuid_1.xml"), cii(" RE-4711 "));

        // Rückgabe bleibt „Belege, die jetzt ein PDF zeigen“
        assertThat(nachlauf.stelleAltbestandUm(anhang -> null)).isZero();

        LieferantGeschaeftsdokument danach = daten(beleg);
        assertThat(danach.getDokumentNummer()).isEqualTo("RE-4711");
        assertThat(danach).usingRecursiveComparison()
                .withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
                .ignoringFields("dokument", "dokumentNummer", "ausDatenbankGeladen", "bankverbindung")
                .isEqualTo(vorher);
        assertThat(geschaeftsdokumentRepository.findByLieferantIdAndDokumentNummer(lieferant.getId(), "RE-4711"))
                .hasSize(1);

        // Zweiter Lauf: nichts mehr zu tun
        assertThat(dokumentRepository.findIdsMitProfilkennungAlsNummer(0L,
                org.springframework.data.domain.PageRequest.of(0, 50))).isEmpty();
        nachlauf.stelleAltbestandUm(anhang -> null);
        assertThat(daten(beleg).getDokumentNummer()).isEqualTo("RE-4711");
    }

    @Test
    @DisplayName("Datei fehlt, unlesbar, wieder urn: oder zu lang: unverändert, der nächste Beleg läuft weiter")
    void bleibtUnveraendert() throws Exception {
        LieferantDokument fehlt = beleg(PROFIL, "uuid_fehlt.xml");
        LieferantDokument kaputt = beleg(PROFIL, "uuid_kaputt.xml");
        schreibe(temp.resolve("uuid_kaputt.xml"), "<kein xml");
        LieferantDokument wiederUrn = beleg(PROFIL, "uuid_urn.xml");
        schreibe(temp.resolve("uuid_urn.xml"), cii("URN:uuid:1234"));
        LieferantDokument zuLang = beleg(PROFIL, "uuid_lang.xml");
        schreibe(temp.resolve("uuid_lang.xml"), cii("R".repeat(51)));
        LieferantDokument gut = beleg(PROFIL, "uuid_gut.xml");
        schreibe(temp.resolve("uuid_gut.xml"), cii("R".repeat(50)));

        nachlauf.stelleAltbestandUm(anhang -> null);

        for (LieferantDokument unveraendert : new LieferantDokument[] { fehlt, kaputt, wiederUrn, zuLang }) {
            assertThat(daten(unveraendert).getDokumentNummer()).isEqualTo(PROFIL);
        }
        assertThat(daten(gut).getDokumentNummer()).isEqualTo("R".repeat(50));
    }

    @Test
    @DisplayName("Mehr als ein Block; gibt es die Nummer beim Lieferanten schon, stört das nicht")
    void mehrereBloeckeUndVorhandeneNummer() throws Exception {
        beleg("RE-0", null);
        for (int i = 0; i < ERechnungNachlauf.BLOCK + 2; i++) {
            beleg(PROFIL, "uuid_" + i + ".xml");
            schreibe(temp.resolve("uuid_" + i + ".xml"), cii("RE-" + i));
        }

        nachlauf.stelleAltbestandUm(anhang -> null);

        assertThat(geschaeftsdokumentRepository.findByLieferantIdAndDokumentNummer(lieferant.getId(), "RE-0")).hasSize(2);
        assertThat(geschaeftsdokumentRepository.findByLieferantIdAndDokumentNummer(lieferant.getId(), "RE-51")).hasSize(1);
    }

    @Test
    @DisplayName("XML im alten <emailId>/-Ordner: im selben Lauf vermerkt und die Nummer berichtigt")
    void alterMailOrdnerInEinemLauf(CapturedOutput ausgabe) throws Exception {
        LieferantDokument beleg = beleg(PROFIL, null);
        Email email = new Email();
        email.setMessageId("msg-alt@example.com");
        email.setDirection(EmailDirection.IN);
        email = emailRepository.saveAndFlush(email);
        EmailAttachment xml = new EmailAttachment();
        xml.setEmail(email);
        xml.setOriginalFilename("xrechnung.xml");
        xml.setStoredFilename("uuid_xrechnung.xml");
        xml.setLieferantDokument(beleg);
        anhangRepository.saveAndFlush(xml);
        schreibe(temp.resolve("attachments").resolve(email.getId().toString()).resolve("uuid_xrechnung.xml"),
                cii("RE-4711"));

        nachlauf.stelleAltbestandUm(anhang -> null);

        assertThat(dokumentRepository.findById(beleg.getId()).orElseThrow().getOriginalXmlDateiname())
                .isEqualTo("uuid_xrechnung.xml");
        assertThat(daten(beleg).getDokumentNummer()).isEqualTo("RE-4711");
        // Nachvollziehbar je Beleg, aber ohne Nummer (DSGVO)
        assertThat(ausgabe.getAll()).contains("Dokumentnummer von Dokument " + beleg.getId() + " berichtigt")
                .doesNotContain("RE-4711");
    }

    private LieferantGeschaeftsdokument daten(LieferantDokument beleg) {
        return geschaeftsdokumentRepository.findById(beleg.getId()).orElseThrow();
    }

    private static void schreibe(Path pfad, String inhalt) throws Exception {
        Files.createDirectories(pfad.getParent());
        Files.writeString(pfad, inhalt);
    }

    /** CII-Rechnung: Die Profilkennung ist die erste {@code ID}, die Nummer steht dahinter. */
    private static String cii(String nummer) {
        return """
                <rsm:CrossIndustryInvoice xmlns:rsm="urn:un:unece:uncefact:data:standard:CrossIndustryInvoice:100"
                 xmlns:ram="urn:un:unece:uncefact:data:standard:ReusableAggregateBusinessInformationEntity:100">
                 <rsm:ExchangedDocumentContext><ram:GuidelineSpecifiedDocumentContextParameter>
                  <ram:ID>urn:cen.eu:en16931:2017</ram:ID>
                 </ram:GuidelineSpecifiedDocumentContextParameter></rsm:ExchangedDocumentContext>
                 <rsm:ExchangedDocument><ram:ID>%s</ram:ID></rsm:ExchangedDocument>
                </rsm:CrossIndustryInvoice>
                """.formatted(nummer);
    }

    private LieferantDokument beleg(String nummer, String xml) {
        LieferantDokument dokument = new LieferantDokument();
        dokument.setLieferant(lieferant);
        dokument.setTyp(LieferantDokumentTyp.RECHNUNG);
        dokument.setGespeicherterDateiname("uuid_re.pdf");
        dokument.setOriginalXmlDateiname(xml);
        LieferantGeschaeftsdokument daten = new LieferantGeschaeftsdokument();
        daten.setDokument(dokument);
        daten.setDokumentNummer(nummer);
        dokument.setGeschaeftsdaten(daten);
        return dokumentRepository.saveAndFlush(dokument);
    }
}
