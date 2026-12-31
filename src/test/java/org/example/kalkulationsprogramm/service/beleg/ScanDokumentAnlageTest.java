package org.example.kalkulationsprogramm.service.beleg;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BankverbindungQuelle;
import org.example.kalkulationsprogramm.domain.GelesenesBankkonto;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.dto.BankkontoDto;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.LieferantVorauskasseAutoAssigner;
import org.example.kalkulationsprogramm.service.lieferantbankverbindung.BankverbindungNachBelegSpeichern;
import org.example.kalkulationsprogramm.service.wareneingang.LieferscheinPositionen;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/** Was aus Beleg und KI-Auslesung im Lieferanten-Dokument landet. */
@ExtendWith(MockitoExtension.class)
class ScanDokumentAnlageTest {

    @Mock private LieferantDokumentRepository dokumente;
    @Mock private LieferantGeschaeftsdokumentRepository geschaeftsdaten;
    @Mock private LieferantVorauskasseAutoAssigner vorauskasse;
    @Mock private BankverbindungNachBelegSpeichern bankverbindung;

    private final ObjectMapper objectMapper = JsonMapper.builderWithJackson2Defaults().findAndAddModules().build();
    private final ScanZahlstand zahlstand = new ScanZahlstand(objectMapper);
    private ScanDokumentAnlage anlage;

    @BeforeEach
    void setUp() {
        anlage = new ScanDokumentAnlage(dokumente, geschaeftsdaten, vorauskasse, bankverbindung,
                mock(LieferscheinPositionen.class), zahlstand);
        lenient().when(dokumente.save(any(LieferantDokument.class))).thenAnswer(i -> i.getArgument(0));
    }

    private static Beleg beleg(LieferantDokumentTyp typ) {
        Lieferanten lieferant = new Lieferanten();
        lieferant.setId(4L);
        lieferant.setLieferantenname("Muster GmbH");
        Beleg beleg = new Beleg();
        beleg.setId(7L);
        beleg.setDokumentTyp(typ);
        beleg.setLieferant(lieferant);
        beleg.setBelegNummer("LS-31000555");
        beleg.setBelegDatum(LocalDate.of(2026, 6, 2));
        beleg.setGespeicherterDateiname("muster-scan.jpg");
        return beleg;
    }

    private LieferantDokument legeAn(Beleg beleg, LieferantDokumentDto.AnalyzeResponse ki) {
        return anlage.legeAn(beleg, KettenStand.von(beleg), ki);
    }

    @Test
    void lieferscheinUebernimmtReferenzenUndIstNieBezahlt() {
        Beleg beleg = beleg(LieferantDokumentTyp.LIEFERSCHEIN);
        beleg.setKiZahlungsart("KARTE");
        LieferantDokument dokument = legeAn(beleg, LieferantDokumentDto.AnalyzeResponse.builder()
                .bestellnummer("47711111").referenzNummer("2299000001").bereitsGezahlt(true)
                .aiRawJson("{\"weitereReferenzen\":[\"AB-4711\"]}").build());

        assertThat(dokument.getBeleg()).isSameAs(beleg);
        assertThat(dokument.getGespeicherterDateiname()).isEqualTo("belege/muster-scan.jpg");
        LieferantGeschaeftsdokument daten = dokument.getGeschaeftsdaten();
        assertThat(daten.getBestellnummer()).isEqualTo("47711111");
        assertThat(daten.getReferenzNummer()).isEqualTo("2299000001");
        // Rohe KI-Antwort: die weiteren Referenzen braucht der Abgleich
        assertThat(daten.getAiRawJson()).contains("AB-4711");
        assertThat(daten.getBereitsGezahlt()).isNotEqualTo(Boolean.TRUE);
        assertThat(daten.getBezahlt()).isNotEqualTo(Boolean.TRUE);
        verify(geschaeftsdaten).save(daten);
        verify(vorauskasse).applyIfApplicable(dokument);
    }

    @Test
    void ohneRohantwortWirdDieAuslesungSelbstGespeichert() {
        LieferantDokument dokument = legeAn(beleg(LieferantDokumentTyp.RECHNUNG),
                LieferantDokumentDto.AnalyzeResponse.builder().dokumentTyp(LieferantDokumentTyp.RECHNUNG)
                        .bereitsGezahlt(true).build());

        assertThat(dokument.getGeschaeftsdaten().getBereitsGezahlt()).isTrue();
        assertThat(dokument.getGeschaeftsdaten().getAiRawJson()).contains("RECHNUNG");
    }

    @Test
    void skontoUndSchonBezahlt_wirdZumBestaetigenVorgemerkt() {
        Beleg beleg = beleg(LieferantDokumentTyp.RECHNUNG);
        beleg.setBetragBrutto(new BigDecimal("100.00"));

        LieferantGeschaeftsdokument daten = legeAn(beleg, LieferantDokumentDto.AnalyzeResponse.builder()
                .bereitsGezahlt(true).skontoTage(10).skontoProzent(new BigDecimal("2")).build()).getGeschaeftsdaten();

        // Skonto muss vor dem Bezahlt-Setzen stehen, sonst fehlt der Dialog-Hinweis.
        assertThat(daten.getTatsaechlichGezahlt()).isNotNull();
        assertThat(daten.getGezahltBestaetigen()).isTrue();
    }

    @ParameterizedTest
    @CsvSource({"19, 0.19", "7.00, 0.07", "0.19, 0.19", "0, 0"})
    void mwstSatzStehtAlsAnteil(String prozent, String anteil) {
        Beleg beleg = beleg(LieferantDokumentTyp.RECHNUNG);
        beleg.setMwstSatz(new BigDecimal(prozent));

        assertThat(legeAn(beleg, null).getGeschaeftsdaten().getMwstSatz()).isEqualByComparingTo(anteil);
        // Der Beleg selbst bleibt in Prozent.
        assertThat(beleg.getMwstSatz()).isEqualByComparingTo(prozent);
    }

    @Test
    void gespeicherteAuslesung_unbekannteFelderEgal_kaputtesOderFehlendesIstLeer() throws Exception {
        Beleg beleg = beleg(LieferantDokumentTyp.RECHNUNG);
        assertThat(zahlstand.gespeicherteKiAuslesung(beleg)).isNull();
        beleg.setKiExtraktionJson("{kaputt");
        assertThat(zahlstand.gespeicherteKiAuslesung(beleg)).isNull();
        beleg.setKiExtraktionJson("{\"referenzNummer\":\"LS-31000555\",\"unbekanntesFeld\":1}");
        assertThat(zahlstand.gespeicherteKiAuslesung(beleg).getReferenzNummer()).isEqualTo("LS-31000555");
    }

    @Test
    void bankkontoDerGesichertenAuslesungWirdZumAbgleichAngemeldet() throws Exception {
        Beleg beleg = beleg(LieferantDokumentTyp.RECHNUNG);
        beleg.setKiExtraktionJson(objectMapper.writeValueAsString(LieferantDokumentDto.AnalyzeResponse.builder()
                .bankkonto(new BankkontoDto("DE02120300000000202051", null, "Max Mustermann", "ZUGFERD")).build()));

        LieferantDokument dokument = legeAn(beleg, zahlstand.gespeicherteKiAuslesung(beleg));

        verify(bankverbindung).meldeAn(dokument, new GelesenesBankkonto(
                "DE02120300000000202051", null, "Max Mustermann", BankverbindungQuelle.ZUGFERD));
    }
}
