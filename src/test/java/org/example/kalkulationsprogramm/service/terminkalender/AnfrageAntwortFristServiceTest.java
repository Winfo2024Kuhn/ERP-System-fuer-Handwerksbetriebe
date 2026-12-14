package org.example.kalkulationsprogramm.service.terminkalender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.KalenderEintrag;
import org.example.kalkulationsprogramm.domain.KalenderEintragArt;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.KalenderEintragRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.service.KalenderService;
import org.example.kalkulationsprogramm.service.KalenderService.KalenderBetrachter;
import org.example.kalkulationsprogramm.service.KalenderService.TerminDaten;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;

/** Rückmelde-Termin zu Website-Anfragen. Dummy-Daten: Max Mustermann, Carport. */
@ExtendWith(MockitoExtension.class)
class AnfrageAntwortFristServiceTest {

    private static final LocalDate MONTAG = LocalDate.of(2026, 12, 14);
    private static final LocalDate FREITAG = LocalDate.of(2026, 12, 18);

    @Mock private AnfrageRepository anfrageRepository;
    @Mock private MitarbeiterRepository mitarbeiterRepository;
    @Mock private KalenderEintragRepository kalenderEintragRepository;
    @Mock private KalenderService kalenderService;
    @Mock private AnfrageAntwortFrist antwortFrist;
    @Mock private PlatformTransactionManager transactionManager;

    private AnfrageAntwortFristService service;
    private Anfrage anfrage;

    @BeforeEach
    void setUp() {
        service = new AnfrageAntwortFristService(anfrageRepository, mitarbeiterRepository, kalenderEintragRepository,
                kalenderService, antwortFrist, transactionManager);
        Kunde kunde = new Kunde();
        kunde.setId(7L);
        kunde.setName("Max Mustermann");
        anfrage = new Anfrage();
        anfrage.setId(42L);
        anfrage.setKunde(kunde);
        anfrage.setBauvorhaben("Carport");
        anfrage.setAnlegedatum(MONTAG);
    }

    private void aktiv() {
        when(antwortFrist.einstellung()).thenReturn(new AnfrageFristEinstellung(true, 3, 4));
        when(anfrageRepository.findById(42L)).thenReturn(Optional.of(anfrage));
        when(antwortFrist.datumFuer(MONTAG, 4)).thenReturn(FREITAG);
    }

    private TerminDaten angelegt(KalenderBetrachter[] betrachter) {
        ArgumentCaptor<TerminDaten> daten = ArgumentCaptor.forClass(TerminDaten.class);
        ArgumentCaptor<KalenderBetrachter> wer = ArgumentCaptor.forClass(KalenderBetrachter.class);
        verify(kalenderService).erstellen(daten.capture(), wer.capture(), eq(KalenderEintragArt.ANFRAGE_FRIST));
        betrachter[0] = wer.getValue();
        return daten.getValue();
    }

    @Test
    void legtGanztaegigenTerminAmLetztenFristtagAn_mitTeilnehmernAusDenAbteilungen() {
        aktiv();
        when(mitarbeiterRepository.findAktiveIdsMitWebseitenAnfragen()).thenReturn(List.of(3L, 5L));
        when(kalenderService.erstellen(any(), any(), any())).thenReturn(new KalenderEintrag());

        service.legeFristAn(42L);

        KalenderBetrachter[] wer = new KalenderBetrachter[1];
        TerminDaten d = angelegt(wer);
        assertThat(d.datum()).isEqualTo(FREITAG);
        assertThat(d.ganztaegig()).isTrue();
        assertThat(d.titel()).isEqualTo("Rückmeldung: Max Mustermann – Carport");
        assertThat(d.beschreibung()).isEqualTo("Website-Anfrage vom 14.12.2026. Spätestens heute zurückmelden.");
        assertThat(d.anfrageId()).isEqualTo(42L);
        assertThat(d.kundeId()).isEqualTo(7L);
        assertThat(d.farbe()).isNull();
        assertThat(d.teilnehmerIds()).containsExactly(3L, 5L);
        assertThat(wer[0].admin()).isTrue();
        assertThat(wer[0].mitarbeiterId()).isNull();
    }

    @Test
    void ohneAbteilungMitRecht_wirdEsEinFirmentermin() {
        aktiv();
        when(mitarbeiterRepository.findAktiveIdsMitWebseitenAnfragen()).thenReturn(List.of());

        service.legeFristAn(42L);

        assertThat(angelegt(new KalenderBetrachter[1]).teilnehmerIds()).isEmpty();
    }

    @Test
    void langerTitel_wirdGekuerzt_ohneBauvorhabenNurKunde() {
        aktiv();
        anfrage.setBauvorhaben("x".repeat(400));
        service.legeFristAn(42L);
        assertThat(angelegt(new KalenderBetrachter[1]).titel()).hasSize(255).startsWith("Rückmeldung: Max Mustermann – x");
    }

    @Test
    void ohneBauvorhaben_nurKunde() {
        aktiv();
        anfrage.setBauvorhaben("  ");
        service.legeFristAn(42L);
        assertThat(angelegt(new KalenderBetrachter[1]).titel()).isEqualTo("Rückmeldung: Max Mustermann");
    }

    @Test
    void schalterAus_keinTermin() {
        when(antwortFrist.einstellung()).thenReturn(new AnfrageFristEinstellung(false, 3, 4));
        service.legeFristAn(42L);
        verify(kalenderService, never()).erstellen(any(), any(), any());
    }

    @Test
    void schonVorhanden_keinZweiterTermin() {
        when(antwortFrist.einstellung()).thenReturn(new AnfrageFristEinstellung(true, 3, 4));
        when(kalenderEintragRepository.existsByAnfrageIdAndArt(42L, KalenderEintragArt.ANFRAGE_FRIST)).thenReturn(true);
        service.legeFristAn(42L);
        verify(kalenderService, never()).erstellen(any(), any(), any());
    }

    @Test
    void fehlerBeimAnlegen_wirdNurProtokolliert() {
        aktiv();
        when(kalenderService.erstellen(any(), any(), any())).thenThrow(new IllegalStateException("DB weg"));

        // Ohne aktive Transaktion läuft es sofort – und wirft trotzdem nicht.
        service.legeFristAnNachCommit(42L);

        verify(kalenderService).erstellen(any(), any(), any());
    }
}
