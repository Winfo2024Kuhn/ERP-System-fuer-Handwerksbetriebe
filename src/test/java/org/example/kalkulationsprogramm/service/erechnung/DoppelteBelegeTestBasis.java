package org.example.kalkulationsprogramm.service.erechnung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailAttachment;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.EmailAttachmentRepository;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentErsetzungRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentPositionRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentVerknuepfungSperreRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantReklamationRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.repository.LieferungRepository;
import org.example.kalkulationsprogramm.repository.ZeugnisAufteilungRepository;
import org.example.kalkulationsprogramm.repository.ZeugnisZeileRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.repository.WareneingangKontrolleRepository;
import org.example.kalkulationsprogramm.repository.WareneingangVerlaufRepository;
import org.example.kalkulationsprogramm.service.fassung.ErsetzungUmzug;
import org.example.kalkulationsprogramm.service.fassung.NummernPruefung;
import org.example.kalkulationsprogramm.service.LieferantDateiablage;
import org.example.kalkulationsprogramm.service.LieferantDokumentDateiService;
import org.example.kalkulationsprogramm.service.lieferantduplikat.DoppelZusammenfuehrung;
import org.example.kalkulationsprogramm.service.lieferantduplikat.NummernDoppelBereinigung;
import org.example.kalkulationsprogramm.service.offeneposten.FreigegebeneRechnungSperre;
import org.example.kalkulationsprogramm.service.wareneingang.WareneingangSchutz;
import org.example.kalkulationsprogramm.service.wareneingang.WareneingangVerlaufBuch;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Doppelte Belege mit echten Dateien und echter Datenbank. Ohne Test-Transaktion
 * ({@code NOT_SUPPORTED}), sonst gäbe es kein „nach dem Commit“.
 */
@DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
abstract class DoppelteBelegeTestBasis {

    static final String XML_A = "uuid_a.xml";
    static final String XML_B = "uuid_b.xml";
    static final String PDF = "uuid_lieferant.pdf";
    static final String LESE_A = "uuid_lese_a.pdf";
    static final String LESE_B = "uuid_lese_b.pdf";

    @Autowired LieferantDokumentRepository dokumentRepository;
    @Autowired LieferantGeschaeftsdokumentRepository geschaeftsdokumentRepository;
    @Autowired LieferantenRepository lieferantenRepository;
    @Autowired EmailAttachmentRepository anhangRepository;
    @Autowired EmailRepository emailRepository;
    @Autowired LieferantReklamationRepository reklamationRepository;
    @Autowired LieferantDokumentVerknuepfungSperreRepository sperreRepository;
    @Autowired LieferantDokumentPositionRepository positionRepository;
    @Autowired LieferantDokumentErsetzungRepository ersetzungen;
    @Autowired BelegRepository belegRepository;
    @Autowired WareneingangKontrolleRepository kontrollen;
    @Autowired WareneingangVerlaufRepository verlauf;
    @Autowired LieferungRepository lieferungen;
    @Autowired ZeugnisAufteilungRepository zeugnisse;
    @Autowired ZeugnisZeileRepository zeugnisZeilen;
    @Autowired MitarbeiterRepository mitarbeiterRepository;
    @Autowired PlatformTransactionManager transactionManager;
    @Autowired EntityManager em;

    @TempDir
    Path temp;

    Lieferanten lieferant;
    final ApplicationEventPublisher ereignisse = mock(ApplicationEventPublisher.class);
    LieferantDokumentDateiService dateien;
    ERechnungBelegDateien belegDateien;
    TransactionTemplate transaktion;

    @BeforeEach
    void setUp() throws Exception {
        lieferant = lieferant("Muster GmbH");
        String anhaenge = temp.resolve("attachments").toString();
        dateien = new LieferantDokumentDateiService(temp.toString(), temp.toString(), anhaenge,
                temp.resolve("attachments").resolve("lieferanten").toString(), anhangRepository);
        belegDateien = new ERechnungBelegDateien(mock(ERechnungLesefassung.class),
                new LieferantDateiablage(temp.toString()), geschaeftsdokumentRepository, dokumentRepository,
                dateien);
        transaktion = new TransactionTemplate(transactionManager);
        Files.createDirectories(datei(PDF).getParent());
        for (String name : new String[] { XML_A, XML_B, PDF, LESE_A, LESE_B }) {
            Files.writeString(datei(name), name.endsWith(".pdf") ? "%PDF-1.7 Dummy" : "Dummy");
        }
    }

    @AfterEach
    void aufraeumen() {
        transaktion.executeWithoutResult(s -> em.createQuery("DELETE FROM WareneingangVerlauf").executeUpdate());
        kontrollen.deleteAll();
        mitarbeiterRepository.deleteAll();
        reklamationRepository.deleteAll();
        positionRepository.deleteAll();
        sperreRepository.deleteAll();
        ersetzungen.deleteAll();
        transaktion.executeWithoutResult(status -> {
            anhangRepository.findAll().forEach(anhang -> anhang.setLieferantDokument(null));
            dokumentRepository.findAll().forEach(dokument -> dokument.getVerknuepfteDokumente().clear());
        });
        dokumentRepository.deleteAll();
        belegRepository.deleteAll();
        anhangRepository.deleteAll();
        emailRepository.deleteAll();
        lieferantenRepository.deleteAll();
    }

    DoppelZusammenfuehrung zusammenfuehrung() {
        return new DoppelZusammenfuehrung(dokumentRepository, anhangRepository, reklamationRepository,
                sperreRepository, belegDateien,
                new WareneingangSchutz(kontrollen, geschaeftsdokumentRepository, lieferungen,
                        new WareneingangVerlaufBuch(verlauf)),
                new ErsetzungUmzug(ersetzungen), zeugnisse, zeugnisZeilen, ereignisse);
    }

    /** Der Dienst hinter {@code /duplicates}, mit seinen echten {@code @Transactional}-Grenzen. */
    NummernDoppelBereinigung nummernDoppel(FreigegebeneRechnungSperre freigabeSperre) {
        var fabrik = new ProxyFactory(new NummernDoppelBereinigung(geschaeftsdokumentRepository,
                dokumentRepository, zusammenfuehrung(), freigabeSperre,
                new NummernPruefung(geschaeftsdokumentRepository, positionRepository,
                        org.mockito.Mockito.mock(org.example.kalkulationsprogramm.service.beleg.DoppelSuche.class))));
        fabrik.setProxyTargetClass(true);
        fabrik.addAdvice(new TransactionInterceptor(transactionManager, new AnnotationTransactionAttributeSource()));
        return (NummernDoppelBereinigung) fabrik.getProxy();
    }

    /** Ohne Freigabe-Sperre: Der Aufrufer darf genehmigen. */
    NummernDoppelBereinigung nummernDoppel() {
        return nummernDoppel(mock(FreigegebeneRechnungSperre.class));
    }

    /** Macht den Beleg zum „von Hand gepflegten“: Er bleibt, egal wie alt er ist. */
    void bezahle(LieferantDokument beleg) {
        transaktion.executeWithoutResult(status -> lade(beleg).getGeschaeftsdaten().setBezahlt(true));
    }

    /** Wie die Aufrufer: Dateien übernehmen, dann das Doppel löschen – in einer Transaktion. */
    void fuehreZusammen(LieferantDokument bleibt, LieferantDokument doppel) {
        transaktion.executeWithoutResult(status -> {
            LieferantDokument weg = lade(doppel);
            belegDateien.uebernimmVomDoppel(lade(bleibt), weg);
            dokumentRepository.delete(weg);
        });
        assertThat(dokumentRepository.findById(doppel.getId())).isEmpty();
    }

    void pruefe(LieferantDokument beleg, String anzeige, String xml, boolean lesefassung) {
        LieferantDokument stand = lade(beleg);
        assertThat(stand.getGespeicherterDateiname()).isEqualTo(anzeige);
        assertThat(stand.getOriginalXmlDateiname()).isEqualTo(xml);
        assertThat(stand.isLesefassung()).isEqualTo(lesefassung);
    }

    LieferantDokument lade(LieferantDokument beleg) {
        return dokumentRepository.findById(beleg.getId()).orElseThrow();
    }

    /** Wie Vorschau und Download suchen; in einer Transaktion, weil der Mail-Anhang nachgeladen wird. */
    Optional<Path> findeDatei(LieferantDokument beleg) {
        return transaktion.execute(status -> dateien.findeDatei(lade(beleg)));
    }

    /** Mail-Anhang dieses Lieferanten, noch ohne Beleg. */
    EmailAttachment anhang(String name) {
        Email email = new Email();
        email.setMessageId("msg-" + name + "@example.com");
        email.setDirection(EmailDirection.IN);
        email.assignToLieferant(lieferant);
        EmailAttachment anhang = new EmailAttachment();
        anhang.setEmail(emailRepository.saveAndFlush(email));
        anhang.setOriginalFilename(name);
        anhang.setStoredFilename("uuid_mail_" + name);
        return anhangRepository.saveAndFlush(anhang);
    }

    /** Alter Ort eines Mail-Anhangs: {@code attachments/<emailId>/}. */
    Path imMailOrdner(EmailAttachment anhang, String inhalt) throws Exception {
        Path pfad = temp.resolve("attachments").resolve(anhang.getEmail().getId().toString())
                .resolve(anhang.getStoredFilename());
        Files.createDirectories(pfad.getParent());
        Files.writeString(pfad, inhalt);
        return pfad;
    }

    Path datei(String name) {
        return temp.resolve("lieferanten").resolve(lieferant.getId().toString()).resolve(name);
    }

    Lieferanten lieferant(String name) {
        Lieferanten neu = new Lieferanten();
        neu.setLieferantenname(name);
        return lieferantenRepository.saveAndFlush(neu);
    }

    LieferantDokument beleg(String anzeige, String xml, boolean lesefassung) {
        return beleg(LieferantDokumentTyp.RECHNUNG, "RE-4711", anzeige, xml, lesefassung);
    }

    LieferantDokument beleg(LieferantDokumentTyp typ, String nummer, String anzeige, String xml,
            boolean lesefassung) {
        LieferantDokument dokument = new LieferantDokument();
        dokument.setLieferant(lieferant);
        dokument.setTyp(typ);
        dokument.setGespeicherterDateiname(anzeige);
        dokument.setOriginalDateiname("Anzeige " + anzeige);
        dokument.setOriginalXmlDateiname(xml);
        dokument.setLesefassung(lesefassung);
        LieferantGeschaeftsdokument daten = new LieferantGeschaeftsdokument();
        daten.setDokument(dokument);
        daten.setDokumentNummer(nummer);
        dokument.setGeschaeftsdaten(daten);
        return dokumentRepository.saveAndFlush(dokument);
    }
}
