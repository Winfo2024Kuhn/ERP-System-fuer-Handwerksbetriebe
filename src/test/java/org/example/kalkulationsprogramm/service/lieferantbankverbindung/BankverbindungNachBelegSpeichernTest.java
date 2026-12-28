package org.example.kalkulationsprogramm.service.lieferantbankverbindung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;

import org.example.kalkulationsprogramm.domain.BankverbindungQuelle;
import org.example.kalkulationsprogramm.domain.GelesenesBankkonto;
import org.example.kalkulationsprogramm.domain.LieferantBankverbindung;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.repository.LieferantBankverbindungRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** Bankabgleich nach dem Commit des Belegs, gegen eine echte (H2-)Datenbank ohne Test-Transaktion. Dummy-IBANs. */
@DataJpaTest(showSql = false)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@ExtendWith(OutputCaptureExtension.class)
@Import({ BankverbindungAbgleich.class, BankverbindungNachBelegSpeichern.class,
        BankverbindungNachBelegSpeichernTest.Konfiguration.class })
class BankverbindungNachBelegSpeichernTest {

    private static final String IBAN = "DE02120300000000202051";
    private static final GelesenesBankkonto KONTO =
            new GelesenesBankkonto(IBAN, null, "Max Mustermann", BankverbindungQuelle.ZUGFERD);

    @TestConfiguration
    static class Konfiguration {
        @Bean
        Clock clock() {
            return Clock.systemDefaultZone();
        }
    }

    @Autowired BankverbindungNachBelegSpeichern nachSpeichern;
    @Autowired LieferantDokumentRepository dokumente;
    @Autowired LieferantenRepository lieferanten;
    @Autowired LieferantBankverbindungRepository verbindungen;
    @Autowired PlatformTransactionManager transactionManager;
    @MockitoSpyBean BankverbindungAbgleich abgleich;

    private TransactionTemplate tx;

    @BeforeEach
    void setUp() {
        tx = new TransactionTemplate(transactionManager);
    }

    @AfterEach
    void aufraeumen() {
        dokumente.deleteAll();
        verbindungen.deleteAll();
        lieferanten.deleteAll();
    }

    private LieferantDokument rechnung() {
        Lieferanten lieferant = new Lieferanten();
        lieferant.setLieferantenname("Muster Stahl KG");
        LieferantDokument dokument = new LieferantDokument();
        dokument.setLieferant(lieferanten.save(lieferant));
        dokument.setTyp(LieferantDokumentTyp.RECHNUNG);
        dokument.setUploadDatum(LocalDateTime.of(2026, 12, 28, 8, 0));
        LieferantGeschaeftsdokument daten = new LieferantGeschaeftsdokument();
        daten.setDokument(dokument);
        daten.setDokumentNummer("RE-1");
        dokument.setGeschaeftsdaten(daten);
        return dokumente.saveAndFlush(dokument);
    }

    private LieferantBankverbindung kontoZu(Long dokumentId) {
        return tx.execute(s -> {
            var konto = dokumente.findById(dokumentId).orElseThrow().getGeschaeftsdaten().getBankverbindung();
            org.hibernate.Hibernate.initialize(konto);
            return konto;
        });
    }

    @Test
    void nachDemCommitZeigtDieRechnungAufDasUnbestaetigteKonto() {
        Long id = tx.execute(s -> {
            LieferantDokument dokument = rechnung();
            nachSpeichern.meldeAn(dokument, KONTO);
            // Vorher passiert nichts: Ein Fehler hier drin würde den Beleg mitreißen.
            verify(abgleich, never()).gleicheAb(any(), any(), any());
            return dokument.getId();
        });

        assertThat(kontoZu(id)).isNotNull().satisfies(konto -> {
            assertThat(konto.getIban()).isEqualTo(IBAN);
            assertThat(konto.isBestaetigt()).isFalse();
        });
    }

    @Test
    void fehlerLaesstDenBelegStehenUndNenntKeineIban(CapturedOutput ausgabe) {
        doThrow(new DataIntegrityViolationException("Schlüssel " + IBAN + " Max Mustermann"))
                .when(abgleich).gleicheAb(any(), any(), any());

        Long id = tx.execute(s -> {
            LieferantDokument dokument = rechnung();
            nachSpeichern.meldeAn(dokument, KONTO);
            return dokument.getId();
        });

        assertThat(dokumente.existsById(id)).isTrue();
        assertThat(kontoZu(id)).isNull();
        assertThat(ausgabe).contains("DataIntegrityViolationException").contains("Dokument " + id)
                .doesNotContain(IBAN).doesNotContain("Max Mustermann");
    }

    @Test
    void inzwischenGesetzterVerweisBleibt() {
        LieferantDokument dokument = tx.execute(s -> rechnung());
        Long vonHand = tx.execute(s -> {
            verbindungen.legeUnbestaetigtAn(dokument.getLieferant().getId(), "DE89370400440532013000", null,
                    null, "HAND", LocalDate.of(2026, 12, 28), LocalDateTime.of(2026, 12, 28, 9, 0));
            var konto = verbindungen.findByLieferantIdAndIban(dokument.getLieferant().getId(),
                    "DE89370400440532013000").orElseThrow();
            dokumente.findById(dokument.getId()).orElseThrow().getGeschaeftsdaten().setBankverbindung(konto);
            return konto.getId();
        });

        nachSpeichern.meldeAn(dokument, KONTO);

        assertThat(kontoZu(dokument.getId()).getId()).isEqualTo(vonHand);
        // Das gelesene Konto steht trotzdem unbestätigt beim Lieferanten zur Prüfung.
        assertThat(verbindungen.findByLieferantIdAndIban(dokument.getLieferant().getId(), IBAN)).isPresent();
    }

    @Test
    void rollbackOhneKontoUndGeloeschterBelegTunNichts() {
        tx.executeWithoutResult(s -> {
            nachSpeichern.meldeAn(rechnung(), KONTO);
            s.setRollbackOnly();
        });
        LieferantDokument dokument = tx.execute(s -> rechnung());
        nachSpeichern.meldeAn(dokument, null);
        dokumente.deleteById(dokument.getId());
        nachSpeichern.meldeAn(dokument, KONTO);

        verify(abgleich, never()).gleicheAb(any(), any(), any());
        assertThat(verbindungen.count()).isZero();
    }
}
