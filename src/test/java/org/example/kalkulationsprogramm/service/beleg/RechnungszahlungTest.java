package org.example.kalkulationsprogramm.service.beleg;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentAuditAktion;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.KundenabzugArt;
import org.example.kalkulationsprogramm.domain.KundenzahlungProtokoll;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.dto.Projekt.KundenzahlungRequest;
import org.example.kalkulationsprogramm.mapper.BelegMapper;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.KundenzahlungProtokollRepository;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.example.kalkulationsprogramm.service.BelegAuditService;
import org.example.kalkulationsprogramm.service.BelegSplitService;
import org.example.kalkulationsprogramm.service.KasseSaldoService;
import org.example.kalkulationsprogramm.service.KassenbuchSchreibschutz;
import org.example.kalkulationsprogramm.service.kundenzahlung.KundenzahlungService;
import org.example.kalkulationsprogramm.service.kundenzahlung.TestKundenzahlung;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.server.ResponseStatusException;

/** Ein noch offener Kassenbeleg und die damit bezahlte Kundenrechnung bleiben beieinander (Issue #472). */
class RechnungszahlungTest {

    private static final LocalDate TAG = LocalDate.of(2026, 6, 10);

    private final ProjektDokumentRepository posten = mock(ProjektDokumentRepository.class);
    private final KundenzahlungProtokollRepository protokoll = mock(KundenzahlungProtokollRepository.class);
    private final BelegAuditService verlauf = mock(BelegAuditService.class);
    private final KundenzahlungService zahlungen = TestKundenzahlung.service(posten, protokoll);
    private final ProjektGeschaeftsdokument rechnung = new ProjektGeschaeftsdokument();
    private final Beleg beleg = new Beleg();
    private BelegBearbeitung bearbeitung;

    @BeforeEach
    void setUp() {
        BelegRepository belege = mock(BelegRepository.class);
        bearbeitung = new BelegBearbeitung(belege, null, null, mock(BelegSplitService.class),
                mock(KasseSaldoService.class), verlauf, mock(KassenbuchSchreibschutz.class), mock(BelegKette.class), null,
                new Rechnungszahlung(zahlungen), mock(ErzeugteQuittung.class), null, mock(BelegMapper.class, i -> new BelegDto.Response()));
        rechnung.setId(7L);
        rechnung.setDokumentid("RE-1");
        rechnung.setGeschaeftsdokumentart("Rechnung");
        rechnung.setRechnungsdatum(LocalDate.of(2026, 6, 1));
        rechnung.setBruttoBetrag(new BigDecimal("1190.00"));
        rechnung.setSkontoProzent(new BigDecimal("2"));
        rechnung.setSkontoTage(10);
        beleg.setId(13L);
        beleg.setStatus(BelegStatus.VALIDIERT);
        beleg.setBelegKategorie(BelegKategorie.KASSE_EINNAHME);
        beleg.setAusgangsrechnungId(7L);
        beleg.setBelegDatum(TAG);
        beleg.setBetragBrutto(new BigDecimal("1190.00"));
        when(belege.findByIdZumAendern(13L)).thenReturn(Optional.of(beleg));
        lenient().when(posten.findGeschaeftsdokumentByIdForUpdate(7L)).thenReturn(Optional.of(rechnung));
        zahlungen.bucheBar(rechnung, beleg, false, null);
    }

    private void aendere(LocalDate datum, String betrag) {
        BelegDto.UpdateRequest req = new BelegDto.UpdateRequest();
        req.setBelegDatum(datum);
        req.setBetragBrutto(betrag == null ? null : new BigDecimal(betrag));
        bearbeitung.aendern(13L, req, null);
    }

    private void status(BelegStatus status) {
        BelegDto.UpdateRequest req = new BelegDto.UpdateRequest();
        req.setStatus(status.name());
        bearbeitung.aendern(13L, req, null);
    }

    @Test
    void andererBetragZiehtZahlungAbzugUndProtokollMit() {
        aendere(null, "1166.20");

        assertThat(rechnung.getGezahltBrutto()).isEqualByComparingTo("1166.20");
        assertThat(rechnung.getAbzugArt()).isEqualTo(KundenabzugArt.SKONTO);
        ArgumentCaptor<KundenzahlungProtokoll> eintraege = ArgumentCaptor.forClass(KundenzahlungProtokoll.class);
        verify(protokoll, org.mockito.Mockito.times(2)).save(eintraege.capture());
        assertThat(eintraege.getAllValues().get(1).getAktion())
                .isEqualTo(AusgangsGeschaeftsDokumentAuditAktion.ZAHLUNG_GEAENDERT);
        verify(verlauf).protokolliereAenderung(eq(beleg), any(), contains("Kundenrechnung ID 7: Zahlung angepasst"),
                any());
    }

    @Test
    void neuerRestOhneSkontoWirdAbgelehntUndNichtsAendertSich() {
        wirdAbgelehnt(() -> aendere(null, "1160.00"), "30,00 €");
        aendere(null, "1166.20");
        // Nach der Frist wäre derselbe Rest kein Skonto mehr
        wirdAbgelehnt(() -> aendere(TAG.plusDays(5), null), "23,80 €");

        assertThat(rechnung.getAbzugArt()).isEqualTo(KundenabzugArt.SKONTO);
        assertThat(rechnung.getBezahltAm()).isEqualTo(TAG);
        assertThat(rechnung.getGezahltBrutto()).isEqualByComparingTo("1166.20");
    }

    @Test
    void bestaetigterNachlassBleibtBestaetigtSolangeErNichtWaechst() {
        zahlungen.setze(7L, new KundenzahlungRequest(false, null, null, false), null, null);
        beleg.setBetragBrutto(new BigDecimal("1000.00"));
        zahlungen.bucheBar(rechnung, beleg, true, null);

        aendere(TAG.plusDays(5), null);
        aendere(null, "1100.00");
        assertThat(rechnung.getBezahltAm()).isEqualTo(TAG.plusDays(5));
        assertThat(rechnung.getAbzugArt()).isEqualTo(KundenabzugArt.NACHLASS);
        assertThat(rechnung.getAbzugBrutto()).isEqualByComparingTo("90.00");

        wirdAbgelehnt(() -> aendere(null, "1099.99"), "90,01 €");
        assertThat(rechnung.getGezahltBrutto()).isEqualByComparingTo("1100.00");
    }

    /** Beim Verwerfen ist die Zahlung samt bestätigtem Nachlass weg, der Rest wäre also neu. */
    @Test
    void zurueckholenMitRestOhneSkontoWirdAbgelehnt() {
        bearbeitung.verwerfen(13L, "Doppelt", null);
        beleg.setBetragBrutto(new BigDecimal("1160.00"));

        wirdAbgelehnt(() -> status(BelegStatus.VALIDIERT), "30,00 €", "Lass die Buchung verworfen");

        assertThat(rechnung.isBezahlt()).isFalse();
    }

    private static void wirdAbgelehnt(ThrowingCallable aufruf, String fehlt) {
        wirdAbgelehnt(aufruf, fehlt, "Verwirf die Buchung");
    }

    private static void wirdAbgelehnt(ThrowingCallable aufruf, String fehlt, String rat) {
        assertThatThrownBy(aufruf).isInstanceOfSatisfying(ResponseStatusException.class, e -> {
            assertThat(e.getStatusCode().value()).isEqualTo(400);
            assertThat(e.getReason()).isEqualTo("An der Rechnung RE-1 würden dann " + fehlt + " fehlen. " + rat
                    + " und trag sie unter „Geld eingenommen“ neu ein.");
        });
    }

    @Test
    void imBueroGeaendertesDatumBleibtWennNurDerBetragKorrigiertWird() {
        zahlungen.setze(7L, new KundenzahlungRequest(true, TAG.minusDays(1), new BigDecimal("1190.00"), false), null,
                null);

        aendere(null, "1166.20");

        assertThat(rechnung.getBezahltAm()).isEqualTo(TAG.minusDays(1));
        assertThat(rechnung.getGezahltBrutto()).isEqualByComparingTo("1166.20");
    }

    @Test
    void andereZahlungBleibtUnberuehrt() {
        zahlungen.setze(7L, new KundenzahlungRequest(false, null, null, false), null, null);
        zahlungen.setze(7L, new KundenzahlungRequest(true, TAG, new BigDecimal("1190.00"), false), null, null);

        aendere(TAG.plusDays(1), "500.00");
        bearbeitung.verwerfen(13L, "Doppelt", null);

        assertThat(rechnung.isBezahlt()).isTrue();
        assertThat(rechnung.getGezahltBrutto()).isEqualByComparingTo("1190.00");
        verify(verlauf).protokolliereVerwerfen(eq(beleg), any(), eq("Doppelt Die Rechnung RE-1 bleibt bezahlt, weil "
                + "dort eine andere Zahlung steht. Prüf sie in den Offenen Posten."), any());
    }

    @Test
    void verwerfenOeffnetDieRechnungUndZurueckholenBezahltSieWieder() {
        bearbeitung.verwerfen(13L, "Doppelt", null);
        assertThat(rechnung.isBezahlt()).isFalse();
        assertThat(rechnung.getGezahltBrutto()).isNull();

        status(BelegStatus.VALIDIERT);
        assertThat(rechnung.isBezahlt()).isTrue();
        assertThat(rechnung.getGezahltBrutto()).isEqualByComparingTo("1190.00");

        status(BelegStatus.VERWORFEN);
        assertThat(rechnung.isBezahlt()).isFalse();
    }

    @Test
    void ohneBetragsaenderungPassiertAnDerRechnungNichts() {
        BelegDto.UpdateRequest req = new BelegDto.UpdateRequest();
        req.setNotiz("Nachtrag");
        req.setBetragBrutto(new BigDecimal("1190.0"));
        bearbeitung.aendern(13L, req, null);

        verify(protokoll).save(any());
        verifyNoMoreInteractions(protokoll);
    }

    @Test
    void nullEuroLaesstSichNichtEintragen() {
        assertThatThrownBy(() -> aendere(null, "0")).isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode().value()).isEqualTo(400));
    }
}
