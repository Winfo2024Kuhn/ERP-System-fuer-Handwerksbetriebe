package org.example.kalkulationsprogramm.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.AusgelesenePosition;
import org.example.kalkulationsprogramm.domain.BankverbindungQuelle;
import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailAttachment;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.GelesenesBankkonto;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.PositionsArt;
import org.example.kalkulationsprogramm.repository.EmailAttachmentRepository;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungBelegDateien;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungLesefassung;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungNachlauf;
import org.example.kalkulationsprogramm.service.lieferantbankverbindung.BankverbindungNachBelegSpeichern;
import org.example.kalkulationsprogramm.service.preisuebernahme.PreisUebernahmeNachBelegSpeichern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Mail-Weg der Lieferanten-Belege: Nach dem Speichern wird die Preisübernahme angemeldet und der Abgleich
 * des gelesenen Bankkontos angemeldet. Früher lief die
 * Analyse hier nur im Speicher ({@code analyzeAndReturnData} ohne Dokument) und die Preisübernahme hing an
 * einem gespeicherten Dokument – Belege per Mail haben nie einen Preis aktualisiert.
 */
@ExtendWith(MockitoExtension.class)
class EmailAttachmentPreisUebernahmeTest {

    @Mock private EmailRepository emailRepository;
    @Mock private EmailAttachmentRepository emailAttachmentRepository;
    @Mock private LieferantDokumentRepository lieferantDokumentRepository;
    @Mock private LieferantenRepository lieferantenRepository;
    @Mock private LieferantGeschaeftsdokumentRepository geschaeftsdokumentRepository;
    @Mock private DokumentAnalyseService dokumentAnalyseService;
    @Mock private LieferantStandardKostenstelleAutoAssigner standardKostenstelleAutoAssigner;
    @Mock private LieferantVorauskasseAutoAssigner vorauskasseAutoAssigner;
    @Mock private BelegZuordnungService belegZuordnungService;
    @Mock private LieferantDokumentPositionService positionService;
    @Mock private ERechnungLesefassung lesefassung;
    @Mock private ERechnungNachlauf nachlauf;
    @Mock private PreisUebernahmeNachBelegSpeichern preisUebernahme;
    @Mock private BankverbindungNachBelegSpeichern bankverbindung;

    @TempDir
    Path tempDir;

    private EmailAttachmentProcessingService service;
    private Lieferanten lieferant;
    private Email email;

    @BeforeEach
    void setUp() throws IOException {
        var belegDateien = new ERechnungBelegDateien(lesefassung, new LieferantDateiablage(tempDir.resolve("uploads").toString()),
                        geschaeftsdokumentRepository, lieferantDokumentRepository,
                        org.mockito.Mockito.mock(LieferantDokumentDateiService.class));
        service = new EmailAttachmentProcessingService(emailRepository, emailAttachmentRepository,
                lieferantDokumentRepository, lieferantenRepository, EmailTestBausteine.doppel(geschaeftsdokumentRepository, belegDateien, lieferantDokumentRepository, belegZuordnungService),
                dokumentAnalyseService, standardKostenstelleAutoAssigner, vorauskasseAutoAssigner,
                belegZuordnungService, positionService,
                belegDateien,
                nachlauf, preisUebernahme, bankverbindung);
        ReflectionTestUtils.setField(service, "attachmentDir", tempDir.toString());

        lieferant = new Lieferanten();
        lieferant.setId(10L);
        lieferant.setLieferantenname("Muster Stahl KG");
        email = new Email();
        email.setId(1L);
        email.setFromAddress("rechnung@musterstahl.example");
        email.setDirection(EmailDirection.IN);
        email.assignToLieferant(lieferant);
        email.setAttachments(new ArrayList<>());
        EmailAttachment pdf = new EmailAttachment();
        pdf.setId(2L);
        pdf.setOriginalFilename("rechnung.pdf");
        pdf.setStoredFilename("uuid_rechnung.pdf");
        pdf.setInlineAttachment(false);
        pdf.setAiProcessed(false);
        pdf.setEmail(email);
        email.getAttachments().add(pdf);
        Files.write(tempDir.resolve(pdf.getStoredFilename()), new byte[] { 0x25, 0x50, 0x44, 0x46 });
        when(emailRepository.findById(1L)).thenReturn(Optional.of(email));
    }

    private LieferantGeschaeftsdokument zugferdRechnung() {
        LieferantGeschaeftsdokument daten = new LieferantGeschaeftsdokument();
        daten.setDatenquelle("ZUGFERD");
        daten.setDokumentNummer("RE-2026-0815");
        daten.setDokumentDatum(LocalDate.of(2026, 11, 3));
        daten.setDetectedTyp(LieferantDokumentTyp.RECHNUNG);
        daten.setPreisTyp(LieferantDokumentTyp.RECHNUNG);
        daten.setAusgelesenePositionen(List.of(new AusgelesenePosition(PositionsArt.WARE, "4711",
                "Flachstahl 50x5", new BigDecimal("12"), "kg", new BigDecimal("2.50"), "1 kg",
                new BigDecimal("30.00"))));
        return daten;
    }

    @Test
    @DisplayName("Rechnung per Mail mit passender Artikelnummer: Preisübernahme wird nach dem Speichern angemeldet")
    void meldetPreisuebernahmeNachDemSpeichern() {
        LieferantGeschaeftsdokument daten = zugferdRechnung();
        when(dokumentAnalyseService.analyzeAndReturnData(any(Path.class), eq("rechnung.pdf"))).thenReturn(daten);
        when(lieferantenRepository.findById(10L)).thenReturn(Optional.of(lieferant));
        when(lieferantDokumentRepository.saveAndFlush(any(LieferantDokument.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        service.processLieferantAttachments(email);

        InOrder reihenfolge = inOrder(lieferantDokumentRepository, preisUebernahme);
        reihenfolge.verify(lieferantDokumentRepository).saveAndFlush(any(LieferantDokument.class));
        reihenfolge.verify(preisUebernahme).meldeAn(any(LieferantDokument.class), same(daten));
    }

    @Test
    @DisplayName("Duplikat (Nummer schon da): kein neuer Beleg, keine zweite Preisübernahme")
    void duplikatMeldetNichts() {
        LieferantGeschaeftsdokument daten = zugferdRechnung();
        when(dokumentAnalyseService.analyzeAndReturnData(any(Path.class), eq("rechnung.pdf"))).thenReturn(daten);
        when(lieferantenRepository.findById(10L)).thenReturn(Optional.of(lieferant));
        when(geschaeftsdokumentRepository.existsByLieferantIdAndDokumentNummer(anyLong(), eq("RE-2026-0815")))
                .thenReturn(true);

        service.processLieferantAttachments(email);

        verify(preisUebernahme, never()).meldeAn(any(), any());
    }

    @ParameterizedTest
    @EnumSource(value = BankverbindungQuelle.class, names = { "ZUGFERD", "XRECHNUNG", "KI" })
    @DisplayName("Bankkonto der Mail-Rechnung wird nach dem Speichern zum Abgleich angemeldet")
    void meldetBankkontoAn(BankverbindungQuelle quelle) {
        var konto = new GelesenesBankkonto("DE02120300000000202051", null, "Muster Stahl KG", quelle);
        LieferantGeschaeftsdokument daten = zugferdRechnung();
        daten.setGelesenesBankkonto(konto);
        when(dokumentAnalyseService.analyzeAndReturnData(any(Path.class), eq("rechnung.pdf"))).thenReturn(daten);
        when(lieferantenRepository.findById(10L)).thenReturn(Optional.of(lieferant));
        // Wie bei einem JPA-merge: gespeichert wird eine andere Instanz ohne das nicht gespeicherte Feld.
        LieferantGeschaeftsdokument gespeichert = new LieferantGeschaeftsdokument();
        when(lieferantDokumentRepository.saveAndFlush(any(LieferantDokument.class))).thenAnswer(inv -> {
            LieferantDokument dokument = inv.getArgument(0);
            dokument.setGeschaeftsdaten(gespeichert);
            return dokument;
        });
        service.processLieferantAttachments(email);

        InOrder reihenfolge = inOrder(lieferantDokumentRepository, bankverbindung);
        reihenfolge.verify(lieferantDokumentRepository).saveAndFlush(any(LieferantDokument.class));
        // Das Konto kommt von den Analyse-Daten, Typ und Lieferant stehen schon am Dokument.
        reihenfolge.verify(bankverbindung).meldeAn(argThat(d -> d.getTyp() == LieferantDokumentTyp.RECHNUNG
                && d.getLieferant() == lieferant && d.getGeschaeftsdaten() == gespeichert), eq(konto));
    }
}
