package org.example.kalkulationsprogramm.service.kundenzahlung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.KundenabzugArt;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Gutschrift und ihr Storno, nachdem der Kunde schon gezahlt hat. Ohne Zahlung: siehe die Gutschrift-Tests. */
class GutschriftverrechnungTest {

    private final ProjektDokumentRepository posten = mock(ProjektDokumentRepository.class);
    private final Gutschriftverrechnung verrechnung = TestKundenzahlung.gutschriften(posten,
            mock(AusgangsGeschaeftsDokumentRepository.class), mock(ProjektpreisService.class));
    private final ProjektGeschaeftsdokument rechnung = new ProjektGeschaeftsdokument();
    private final AusgangsGeschaeftsDokument gutschrift = new AusgangsGeschaeftsDokument();

    @BeforeEach
    void setUp() {
        rechnung.setId(7L);
        rechnung.setDokumentid("RE-1");
        rechnung.setRechnungsdatum(LocalDate.of(2026, 6, 1));
        rechnung.setBruttoBetrag(new BigDecimal("1190.00"));
        rechnung.setBezahlt(true);
        AusgangsGeschaeftsDokument original = new AusgangsGeschaeftsDokument();
        original.setDokumentNummer("RE-1");
        gutschrift.setTyp(AusgangsGeschaeftsDokumentTyp.GUTSCHRIFT);
        gutschrift.setVorgaenger(original);
        gutschrift.setBetragBrutto(new BigDecimal("-119.00"));
        when(posten.findGeschaeftsdokumenteByDokumentid("RE-1")).thenReturn(List.of(rechnung));
        lenient().when(posten.save(any())).thenAnswer(a -> a.getArgument(0));
    }

    private void gezahlt(String betrag, String abzug) {
        rechnung.setBezahltAm(LocalDate.of(2026, 6, 5));
        rechnung.setGezahltBrutto(new BigDecimal(betrag));
        rechnung.setAbzugBrutto(new BigDecimal(abzug));
        rechnung.setAbzugArt(KundenabzugArt.NACHLASS);
    }

    @Test
    void gutschriftUeberDenErlassenenRestZaehltNichtDoppelt() {
        gezahlt("1071.00", "119.00");

        assertThat(verrechnung.verrechne(gutschrift, false, null, null)).isNull();

        assertThat(rechnung.isBezahlt()).isTrue();
        assertThat(rechnung.getAbzugBrutto()).isNull();
        assertThat(rechnung.getAbzugNetto()).isNull();
        assertThat(rechnung.getAbzugArt()).isNull();
        assertThat(rechnung.getGezahltBrutto()).isEqualByComparingTo("1071.00");
    }

    @Test
    void stornoDerGutschriftOeffnetBezahlteRechnungNicht() {
        rechnung.setGutgeschrieben(new BigDecimal("119.00"));
        rechnung.setBezahltAm(LocalDate.of(2026, 6, 5));
        rechnung.setGezahltBrutto(new BigDecimal("1071.00"));

        assertThat(verrechnung.verrechne(gutschrift, true, null, null)).isEqualTo(
                "Die Rechnung RE-1 ist mit 119,00 € Nachlass bezahlt. Prüf sie in den Offenen Posten.");

        assertThat(rechnung.isBezahlt()).isTrue();
        assertThat(rechnung.getAbzugBrutto()).isEqualByComparingTo("119.00");
        assertThat(rechnung.getAbzugNetto()).isEqualByComparingTo("100.00");
        assertThat(rechnung.getAbzugArt()).isEqualTo(KundenabzugArt.NACHLASS);
    }

    @Test
    void hinweisAuchWennDerNachlassNurWaechst() {
        gezahlt("1000.00", "71.00");
        rechnung.setGutgeschrieben(new BigDecimal("119.00"));

        assertThat(verrechnung.verrechne(gutschrift, true, null, null)).contains("190,00 € Nachlass");
    }

    /** Kleiner gewordener Nachlass, Skonto und Rechnungen ohne erfasste Zahlung brauchen keinen Hinweis. */
    @Test
    void sonstKeinHinweis() {
        gezahlt("1000.00", "190.00");
        assertThat(verrechnung.verrechne(gutschrift, false, null, null)).isNull();
        assertThat(rechnung.getAbzugBrutto()).isEqualByComparingTo("71.00");

        rechnung.setSkontoProzent(new BigDecimal("2"));
        rechnung.setSkontoTage(10);
        rechnung.setGezahltBrutto(new BigDecimal("1166.20"));
        assertThat(verrechnung.verrechne(gutschrift, true, null, null)).isNull();
        assertThat(rechnung.getAbzugArt()).isEqualTo(KundenabzugArt.SKONTO);

        rechnung.setGezahltBrutto(null);
        assertThat(verrechnung.verrechne(gutschrift, true, null, null)).isNull();
        gutschrift.setVorgaenger(null);
        assertThat(verrechnung.verrechne(gutschrift, true, null, null)).isNull();
    }
}
