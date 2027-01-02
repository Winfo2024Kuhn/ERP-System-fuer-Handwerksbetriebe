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

        verrechnung.verrechne(gutschrift, false, null, null);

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

        verrechnung.verrechne(gutschrift, true, null, null);

        assertThat(rechnung.isBezahlt()).isTrue();
        assertThat(rechnung.getAbzugBrutto()).isEqualByComparingTo("119.00");
        assertThat(rechnung.getAbzugNetto()).isEqualByComparingTo("100.00");
        assertThat(rechnung.getAbzugArt()).isEqualTo(KundenabzugArt.NACHLASS);
    }
}
