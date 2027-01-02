package org.example.kalkulationsprogramm.service.beleg;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegQuelle;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Sachkonto;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.example.kalkulationsprogramm.service.BelegPdfService;
import org.example.kalkulationsprogramm.service.BelegPdfService.ErzeugtesPdf;
import org.example.kalkulationsprogramm.service.BelegPdfService.QuittungDaten;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.test.util.ReflectionTestUtils;

class ErzeugteQuittungTest {

    private final BelegPdfService pdf = mock(BelegPdfService.class);
    private final ProjektDokumentRepository rechnungen = mock(ProjektDokumentRepository.class);
    private final ErzeugteQuittung quittung = new ErzeugteQuittung(pdf, rechnungen);
    private final Mitarbeiter max = new Mitarbeiter();
    private final Beleg beleg = new Beleg();

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(quittung, "uploadPath", "uploads");
        Sachkonto konto = new Sachkonto();
        konto.setNummer("8400");
        konto.setBezeichnung("Erlöse 19 %");
        beleg.setQuelle(BelegQuelle.QUITTUNG);
        beleg.setStatus(BelegStatus.VALIDIERT);
        beleg.setOriginalDateiname("Quittung-2026-06-05.pdf");
        beleg.setGespeicherterDateiname("alt_Quittung-2026-06-05.pdf");
        beleg.setDateiHash("alt");
        beleg.setBetragBrutto(new BigDecimal("337.03"));
        beleg.setMwstSatz(new BigDecimal("19.00"));
        beleg.setBelegDatum(LocalDate.of(2026, 6, 5));
        beleg.setGegenpartei("Max Mustermann");
        beleg.setBeschreibung("Tor");
        beleg.setSachkonto(konto);
        beleg.setAusgangsrechnungId(7L);
        ProjektGeschaeftsdokument rechnung = new ProjektGeschaeftsdokument();
        rechnung.setDokumentid("RE-1");
        lenient().when(rechnungen.findById(7L)).thenReturn(Optional.of(rechnung));
        lenient().when(pdf.erzeugeQuittung(any())).thenReturn(
                new ErzeugtesPdf("neu_Quittung-2026-06-06.pdf", "Quittung-2026-06-06.pdf", "application/pdf", "neu"));
    }

    private boolean nach(Consumer<Beleg> aenderung) {
        ErzeugteQuittung.Stand vorher = ErzeugteQuittung.Stand.von(beleg);
        aenderung.accept(beleg);
        return quittung.erneuere(beleg, vorher, max);
    }

    @Test
    void neuerBetragUndTagErgebenEineNeueQuittung() {
        assertThat(nach(b -> {
            b.setBetragBrutto(new BigDecimal("343.91"));
            b.setBelegDatum(LocalDate.of(2026, 6, 6));
        })).isTrue();

        verify(pdf).erzeugeQuittung(new QuittungDaten(new BigDecimal("343.91"), new BigDecimal("19.00"),
                LocalDate.of(2026, 6, 6), "Max Mustermann", "Tor", "8400 Erlöse 19 %", "RE-1", max));
        assertThat(beleg.getGespeicherterDateiname()).isEqualTo("neu_Quittung-2026-06-06.pdf");
        assertThat(beleg.getOriginalDateiname()).isEqualTo("Quittung-2026-06-06.pdf");
        assertThat(beleg.getDateiHash()).isEqualTo("neu");
    }

    static Stream<Consumer<Beleg>> bleibt() {
        Consumer<Beleg> teurer = b -> b.setBetragBrutto(BigDecimal.TEN);
        return Stream.of(
                b -> b.setBetragBrutto(new BigDecimal("337.030")),
                b -> b.setNotiz("Nachtrag"),
                teurer.andThen(b -> b.setQuelle(BelegQuelle.SCAN)),
                teurer.andThen(b -> b.setQuelle(BelegQuelle.EIGENBELEG)),
                teurer.andThen(b -> b.setOriginalDateiname("Lohnquittung-2026-06-05.pdf")),
                teurer.andThen(b -> b.setOriginalDateiname(null)),
                teurer.andThen(b -> b.setStatus(BelegStatus.VERWORFEN)),
                teurer.andThen(b -> b.setFestgeschrieben(true)));
    }

    /** Nichts Gedrucktes geändert, hochgeladen, eine andere Datei des Programms, verworfen oder festgeschrieben. */
    @ParameterizedTest
    @MethodSource
    void bleibt(Consumer<Beleg> aenderung) {
        assertThat(nach(aenderung)).isFalse();

        verifyNoInteractions(pdf);
        assertThat(beleg.getDateiHash()).isEqualTo("alt");
    }

    @Test
    void ohneRechnungUndOhneAngemeldetenSteht_werGebuchtHat() {
        beleg.setAusgangsrechnungId(null);
        beleg.setUploadedBy(max);
        ErzeugteQuittung.Stand vorher = ErzeugteQuittung.Stand.von(beleg);
        beleg.setBeschreibung("Zaun");

        quittung.erneuere(beleg, vorher, null);

        verify(pdf).erzeugeQuittung(new QuittungDaten(beleg.getBetragBrutto(), beleg.getMwstSatz(),
                beleg.getBelegDatum(), "Max Mustermann", "Zaun", "8400 Erlöse 19 %", null, max));
    }

    @Test
    void ohneFingerabdruckBleibtDieAlteQuittungAmBeleg() {
        when(pdf.erzeugeQuittung(any())).thenReturn(
                new ErzeugtesPdf("neu_Quittung-2026-06-06.pdf", "Quittung-2026-06-06.pdf", "application/pdf", " "));

        assertThatThrownBy(() -> nach(b -> b.setBetragBrutto(BigDecimal.TEN)))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("Fingerabdruck");

        assertThat(beleg.getDateiHash()).isEqualTo("alt");
        assertThat(beleg.getGespeicherterDateiname()).isEqualTo("alt_Quittung-2026-06-05.pdf");
    }
}
