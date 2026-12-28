package org.example.kalkulationsprogramm.service.lieferantbankverbindung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.BankverbindungQuelle;
import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.domain.GelesenesBankkonto;
import org.example.kalkulationsprogramm.domain.LieferantBankverbindung;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;
import org.example.kalkulationsprogramm.repository.LieferantBankverbindungRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Abgleich der IBAN einer eingelesenen Rechnung mit den Bankverbindungen des Lieferanten (Dummy-IBANs). */
class BankverbindungAbgleichTest {

    private static final String IBAN = "DE02120300000000202051";
    private static final String EIGENE_IBAN = "DE89370400440532013000";
    private static final LocalDate HEUTE = LocalDate.of(2026, 12, 20);

    private LieferantBankverbindungRepository repository;
    private FirmeninformationRepository firma;
    private BankverbindungAbgleich abgleich;
    private LieferantDokument dokument;
    private LieferantGeschaeftsdokument gd;

    @BeforeEach
    void setUp() {
        repository = mock(LieferantBankverbindungRepository.class);
        firma = mock(FirmeninformationRepository.class);
        Firmeninformation eigene = new Firmeninformation();
        eigene.setIban("de89 3704 0044 0532 0130 00");
        when(firma.findFirmeninformation()).thenReturn(Optional.of(eigene));
        Clock clock = Clock.fixed(HEUTE.atStartOfDay(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault());
        abgleich = new BankverbindungAbgleich(repository, firma, clock);

        Lieferanten lieferant = new Lieferanten();
        lieferant.setId(7L);
        dokument = new LieferantDokument();
        dokument.setId(11L);
        dokument.setTyp(LieferantDokumentTyp.RECHNUNG);
        dokument.setLieferant(lieferant);
        gd = new LieferantGeschaeftsdokument();
    }

    private static GelesenesBankkonto gelesen(String iban) {
        return new GelesenesBankkonto(iban, "BYLADEM1001", "Max Mustermann", BankverbindungQuelle.ZUGFERD);
    }

    @Test
    void bekannteIbanWirdVerknuepftUndZuletztGesehen() {
        LieferantBankverbindung bekannt = new LieferantBankverbindung();
        bekannt.setId(3L);
        bekannt.setZuletztGesehenAm(LocalDate.of(2026, 1, 1));
        when(repository.findByLieferantIdAndIban(7L, IBAN)).thenReturn(Optional.of(bekannt));

        abgleich.gleicheAb(gd, dokument, gelesen("DE02 1203 0000 0000 2020 51"));

        assertThat(gd.getBankverbindung()).isSameAs(bekannt);
        assertThat(bekannt.getZuletztGesehenAm()).isEqualTo(HEUTE);
        verify(repository, never()).legeUnbestaetigtAn(anyLong(), anyString(), any(), any(), any(), any(), any());
    }

    @Test
    void deaktivierteBekannteIbanWirdVerknuepftNichtNeuAngelegt() {
        LieferantBankverbindung alt = new LieferantBankverbindung();
        alt.setId(4L);
        alt.setAktiv(false);
        when(repository.findByLieferantIdAndIban(7L, IBAN)).thenReturn(Optional.of(alt));

        abgleich.gleicheAb(gd, dokument, gelesen(IBAN));

        assertThat(gd.getBankverbindung()).isSameAs(alt);
        assertThat(alt.isAktiv()).isFalse();
        verify(repository, never()).legeUnbestaetigtAn(anyLong(), anyString(), any(), any(), any(), any(), any());
    }

    /** PostgreSQL lehnt NUL in Texten ab; ein kaputter Name darf den Import nicht stoppen. */
    @Test
    void steuerzeichenImKontoinhaberFallenWeg() {
        abgleich.gleicheAb(gd, dokument, new GelesenesBankkonto(IBAN, null, "Max\u0000Muster\nmann ",
                BankverbindungQuelle.KI));

        verify(repository).legeUnbestaetigtAn(eq(7L), eq(IBAN), any(), eq("Max Muster mann"), eq("KI"), eq(HEUTE),
                any(LocalDateTime.class));
    }

    @Test
    void neueIbanWirdUnbestaetigtAngelegt() {
        LieferantBankverbindung neu = new LieferantBankverbindung();
        neu.setId(4L);
        when(repository.findByLieferantIdAndIban(7L, IBAN)).thenReturn(Optional.empty(), Optional.of(neu));
        when(repository.countByLieferantId(7L)).thenReturn(1L);

        abgleich.gleicheAb(gd, dokument, gelesen(IBAN));

        verify(repository).legeUnbestaetigtAn(eq(7L), eq(IBAN), eq("BYLADEM1001"), eq("Max Mustermann"),
                eq("ZUGFERD"), eq(HEUTE), any(LocalDateTime.class));
        assertThat(gd.getBankverbindung()).isSameAs(neu);
    }

    @Test
    void ungueltigerBicUndUeberlangerNameWerdenBereinigt() {
        when(repository.findByLieferantIdAndIban(7L, IBAN)).thenReturn(Optional.empty());
        GelesenesBankkonto konto = new GelesenesBankkonto(IBAN, "<script>", "x".repeat(500), BankverbindungQuelle.KI);

        abgleich.gleicheAb(gd, dokument, konto);

        verify(repository).legeUnbestaetigtAn(eq(7L), eq(IBAN), eq(null), eq("x".repeat(140)), eq("KI"), eq(HEUTE),
                any(LocalDateTime.class));
    }

    @Test
    void ungueltigeEigeneOderFehlendeIbanWirdIgnoriert() {
        abgleich.gleicheAb(gd, dokument, gelesen("DE02120300000000202052"));
        abgleich.gleicheAb(gd, dokument, gelesen(EIGENE_IBAN));
        abgleich.gleicheAb(gd, dokument, null);
        abgleich.gleicheAb(gd, dokument, gelesen("'; DROP TABLE x; --"));

        assertThat(gd.getBankverbindung()).isNull();
        verify(repository, never()).findByLieferantIdAndIban(anyLong(), anyString());
    }

    @Test
    void verbindungEinesAnderenLieferantenWirdBeimAbgleichEntfernt() {
        Lieferanten anderer = new Lieferanten();
        anderer.setId(9L);
        LieferantBankverbindung fremd = new LieferantBankverbindung();
        fremd.setId(5L);
        fremd.setLieferant(anderer);
        gd.setDokument(dokument);
        gd.setBankverbindung(fremd);

        abgleich.gleicheAb(gd, dokument, null);

        assertThat(gd.getBankverbindung()).isNull();
    }

    @Test
    void gutschriftBekommtKeinenAbgleich() {
        dokument.setTyp(LieferantDokumentTyp.GUTSCHRIFT);

        abgleich.gleicheAb(gd, dokument, gelesen(IBAN));

        verifyNoInteractions(repository);
        assertThat(gd.getBankverbindung()).isNull();
    }

    @Test
    void ohneLieferantKeinAbgleich() {
        dokument.setLieferant(null);
        abgleich.gleicheAb(gd, dokument, gelesen(IBAN));
        verifyNoInteractions(repository);
    }

    @Test
    void mehrAlsFuenfzigVerbindungenWerdenNichtAngelegt() {
        when(repository.findByLieferantIdAndIban(7L, IBAN)).thenReturn(Optional.empty());
        when(repository.countByLieferantId(7L)).thenReturn(50L);

        abgleich.gleicheAb(gd, dokument, gelesen(IBAN));

        verify(repository, never()).legeUnbestaetigtAn(anyLong(), anyString(), any(), any(), any(), any(), any());
        assertThat(gd.getBankverbindung()).isNull();
    }
}
