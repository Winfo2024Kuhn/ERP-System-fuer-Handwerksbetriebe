package org.example.kalkulationsprogramm.service.beleg;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.ScanAblehnung;
import org.example.kalkulationsprogramm.domain.BelegQuelle;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.mapper.BelegMapper;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.repository.SachkontoRepository;
import org.example.kalkulationsprogramm.service.BelegAuditService;
import org.example.kalkulationsprogramm.service.BelegSplitService;
import org.example.kalkulationsprogramm.service.KasseSaldoService;
import org.example.kalkulationsprogramm.service.KassenbuchSchreibschutz;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Prüf-Dialog: MwSt-Satz und Art. Lieferant und Bestellkette stehen in {@code BelegKettenPruefFensterTest}. */
@ExtendWith(MockitoExtension.class)
class BelegBearbeitungTest {

    @Mock private BelegRepository belegRepository;
    @Mock private LieferantenRepository lieferantenRepository;
    @Mock private SachkontoRepository sachkontoRepository;
    @Mock private BelegSplitService belegSplitService;
    @Mock private KasseSaldoService kasseSaldoService;
    @Mock private BelegAuditService auditService;
    @Mock private KassenbuchSchreibschutz schreibschutz;
    @Mock private BelegKette kette;
    @Mock private BelegAbfrage abfrage;
    @Mock private Rechnungszahlung rechnungszahlung;
    @Mock private ErzeugteQuittung quittung;
    @Mock private BelegMapper mapper;

    @InjectMocks private BelegBearbeitung bearbeitung;

    @BeforeEach
    void setUp() {
        lenient().when(rechnungszahlung.gleicheAb(any(), any(), any())).thenReturn("");
        lenient().when(mapper.toDto(any(Beleg.class))).thenReturn(new BelegDto.Response());
    }

    /** Unveränderbarkeit: Die Art gehört zum abgeschlossenen Beleg, dieselbe Art noch einmal zu senden schadet nicht. */
    @Test
    void festgeschriebenerBeleg_artIstGesperrt() {
        Beleg beleg = belegMitSatz("19", true);
        beleg.setDokumentTyp(LieferantDokumentTyp.RECHNUNG);
        var req = new BelegDto.UpdateRequest();
        req.setDokumentTyp("RECHNUNG");
        bearbeitung.aendern(13L, req, null);

        req.setDokumentTyp("LIEFERSCHEIN");
        assertThatThrownBy(() -> bearbeitung.aendern(13L, req, null)).hasMessageContaining("Art des Belegs");
        assertThat(beleg.getDokumentTyp()).isEqualTo(LieferantDokumentTyp.RECHNUNG);
    }

    /** Holt das Büro einen nicht angenommenen Scan zurück, zeigt das Handy ihn wieder als normalen Beleg. */
    @Test
    void zurueckgeholterScanGiltWiederAlsAngenommen() {
        Beleg beleg = belegMitSatz("19", false);
        beleg.setStatus(BelegStatus.VERWORFEN);
        beleg.setScanAblehnung(ScanAblehnung.OFFEN);
        var req = new BelegDto.UpdateRequest();
        req.setStatus("NEU");

        bearbeitung.aendern(13L, req, null);

        assertThat(beleg.getStatus()).isEqualTo(BelegStatus.NEU);
        assertThat(beleg.getScanAblehnung()).isNull();
    }

    @Test
    void alterDialogSchicktAnteil_stehtAlsProzentAmBelegUndImVerlauf() {
        Beleg beleg = belegMitSatz("7", false);

        bearbeitung.aendern(13L, satz("0.19"), null);

        assertThat(beleg.getMwstSatz()).isEqualByComparingTo("19");
        verify(auditService).protokolliereAenderung(eq(beleg), any(), eq("MwSt-Satz: 7 → 19.00"), any());
    }

    @Test
    void alterDialogSchicktDenselbenSatzAlsAnteil_istKeineAenderung() {
        Beleg beleg = belegMitSatz("19", false);

        bearbeitung.aendern(13L, satz("0.19"), null);

        assertThat(beleg.getMwstSatz()).isEqualByComparingTo("19");
        verify(auditService, never()).protokolliereAenderung(any(), any(), any(), any());
    }

    @Test
    void festgeschriebenerAltbelegBehaeltSeinenSatz() {
        Beleg beleg = belegMitSatz("0.19", true);

        bearbeitung.aendern(13L, satz("0.19"), null);

        assertThat(beleg.getMwstSatz()).isEqualByComparingTo("0.19");
        verify(auditService, never()).protokolliereAenderung(any(), any(), any(), any());
    }

    /** Brutto korrigiert; das alte Netto schickt der Dialog unverändert mit. */
    @ParameterizedTest
    @CsvSource(nullValues = "-", value = {
            // altes Brutto, Netto, Satz; gesendet Brutto, Netto, Satz; Netto danach
            "337.03, 283.22, 19, 343.91, -, -, 289.00",
            "337.03, 283.22, 19, 343.91, 283.22, 19, 289.00",
            "119.00, 100.00, 19, -, -, 7, 111.21",
            "119.00, 100.00, 19, 214.00, 190.00, 19, 190.00",
            "119.00, 100.00, 19, 119.00, 105.00, 19, 105.00",
            "119.00, 100.00, 19, 50.00, 60.00, 19, 42.02",
            "119.00, 105.00, 19, 120.00, 105.00, 19, 105.00",
            "119.00, 105.00, 19, 119.00, 105.00, 19, 105.00",
            "119.00, 100.00, -, 120.00, -, -, 100.00",
            "-, -, -, 119.00, -, 19, 100.00" })
    void nettoFolgtBruttoUndSatz(String altBrutto, String altNetto, String altSatz, String brutto, String netto,
            String satz, String erwartet) {
        Beleg beleg = belegMitSatz("19", false);
        beleg.setBetragBrutto(zahl(altBrutto));
        beleg.setBetragNetto(zahl(altNetto));
        beleg.setMwstSatz(zahl(altSatz));

        bearbeitung.aendern(13L, betraege(brutto, netto, satz), null);

        assertThat(beleg.getBetragNetto()).isEqualByComparingTo(erwartet);
    }

    /** Eine Quittung vom Programm kennt nur einen Satz; ein schon falsches Netto zählt dort nicht als Mischsteuer. */
    @Test
    void falschesNettoAnDerQuittungHeiltBeimNaechstenBetrag() {
        Beleg beleg = belegMitSatz("19", false);
        beleg.setQuelle(BelegQuelle.QUITTUNG);
        beleg.setBetragBrutto(zahl("343.91"));
        beleg.setBetragNetto(zahl("283.22"));

        bearbeitung.aendern(13L, betraege("119.00", "283.22", "19"), null);

        assertThat(beleg.getBetragNetto()).isEqualByComparingTo("100.00");
    }

    private static BigDecimal zahl(String wert) {
        return wert == null ? null : new BigDecimal(wert);
    }

    private static BelegDto.UpdateRequest betraege(String brutto, String netto, String satz) {
        var req = new BelegDto.UpdateRequest();
        req.setBetragBrutto(zahl(brutto));
        req.setBetragNetto(zahl(netto));
        req.setMwstSatz(zahl(satz));
        return req;
    }

    private Beleg belegMitSatz(String satz, boolean festgeschrieben) {
        Beleg beleg = new Beleg();
        beleg.setId(13L);
        beleg.setMwstSatz(new BigDecimal(satz));
        beleg.setFestgeschrieben(festgeschrieben);
        when(belegRepository.findByIdZumAendern(13L)).thenReturn(Optional.of(beleg));
        return beleg;
    }

    private static BelegDto.UpdateRequest satz(String satz) {
        var req = new BelegDto.UpdateRequest();
        req.setMwstSatz(new BigDecimal(satz));
        return req;
    }
}
