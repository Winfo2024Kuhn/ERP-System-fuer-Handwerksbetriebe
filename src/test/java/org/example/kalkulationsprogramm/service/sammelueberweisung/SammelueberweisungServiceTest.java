package org.example.kalkulationsprogramm.service.sammelueberweisung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.BankverbindungQuelle;
import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.domain.LieferantBankverbindung;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.dto.offeneposten.SammelueberweisungAnfrage;
import org.example.kalkulationsprogramm.dto.offeneposten.SammelueberweisungVorschauAnfrage;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.example.kalkulationsprogramm.service.lieferantbankverbindung.BankverbindungenJeLieferant;
import org.example.kalkulationsprogramm.service.offeneposten.RechnungsGenehmigungRecht;
import org.example.kalkulationsprogramm.service.offeneposten.UeberweisungsPruefung;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class SammelueberweisungServiceTest {

    private static final LocalDate HEUTE = LocalDate.of(2026, 12, 20);
    private static final String IBAN_LIEFERANT = "DE02120300000000202051";
    private static final String IBAN_EIGEN = "DE89370400440532013000";

    private LieferantGeschaeftsdokumentRepository repository;
    private LieferantDokumentZugriffService zugriff;
    private RechnungsGenehmigungRecht recht;
    private BankverbindungenJeLieferant verbindungen;
    private FirmeninformationRepository firma;
    private SammelueberweisungService service;
    private Firmeninformation eigene;
    private Lieferanten lieferant;
    private LieferantBankverbindung konto;

    @BeforeEach
    void setUp() {
        repository = mock(LieferantGeschaeftsdokumentRepository.class);
        zugriff = mock(LieferantDokumentZugriffService.class);
        recht = mock(RechnungsGenehmigungRecht.class);
        verbindungen = mock(BankverbindungenJeLieferant.class);
        firma = mock(FirmeninformationRepository.class);
        Clock clock = Clock.fixed(HEUTE.atTime(10, 15).atZone(ZoneId.systemDefault()).toInstant(),
                ZoneId.systemDefault());
        service = new SammelueberweisungService(repository, zugriff, recht, verbindungen, firma,
                new SepaSchemaPruefung(), clock);

        eigene = new Firmeninformation();
        eigene.setFirmenname("Max Mustermann Metallbau");
        eigene.setIban("DE89 3704 0044 0532 0130 00");
        when(firma.findFirmeninformation()).thenReturn(Optional.of(eigene));
        when(zugriff.sichtbareTypen(any(), any()))
                .thenReturn(Optional.of(EnumSet.of(LieferantDokumentTyp.RECHNUNG, LieferantDokumentTyp.GUTSCHRIFT)));

        lieferant = new Lieferanten();
        lieferant.setId(7L);
        lieferant.setLieferantenname("Muster GmbH");
        lieferant.setEigeneKundennummer("4711");
        konto = new LieferantBankverbindung();
        konto.setId(3L);
        konto.setIban(IBAN_LIEFERANT);
        konto.setKontoinhaber("Muster GmbH Konto");
        konto.setBestaetigt(true);
        konto.setStandard(true);
        konto.setAktiv(true);
        konto.setQuelle(BankverbindungQuelle.HAND);
        when(verbindungen.fuer(anyCollection())).thenReturn(Map.of(7L, List.of(konto)));
    }

    private LieferantGeschaeftsdokument rechnung(long id, String brutto) {
        var gd = new LieferantGeschaeftsdokument();
        gd.setId(id);
        var dokument = new LieferantDokument();
        dokument.setId(id);
        dokument.setTyp(LieferantDokumentTyp.RECHNUNG);
        dokument.setLieferant(lieferant);
        gd.setDokument(dokument);
        gd.setDokumentNummer("RE-" + id);
        gd.setDokumentDatum(HEUTE.minusDays(5));
        gd.setBetragBrutto(new BigDecimal(brutto));
        gd.setGenehmigt(true);
        return gd;
    }

    private void gibt(LieferantGeschaeftsdokument... rechnungen) {
        when(repository.findAllById(any())).thenReturn(List.of(rechnungen));
    }

    @Test
    void vorschauRechnetSkontoNachAusfuehrungsdatumUndSperrtNichtGenehmigte() {
        var mitSkonto = rechnung(1, "1190.00");
        mitSkonto.setSkontoProzent(new BigDecimal("2"));
        mitSkonto.setSkontoTage(10);
        var offen = rechnung(2, "100.00");
        offen.setGenehmigt(false);
        gibt(mitSkonto, offen);

        var vorschau = service.vorschau(new SammelueberweisungVorschauAnfrage(List.of(1L, 2L), HEUTE.plusDays(2)),
                "t", null);

        assertThat(vorschau.anzahl()).isEqualTo(1);
        assertThat(vorschau.summe()).isEqualByComparingTo("1166.20");
        assertThat(vorschau.auftraggeberIban()).isEqualTo(IBAN_EIGEN);
        assertThat(vorschau.auftraggeberFehler()).isNull();
        var erster = vorschau.posten().get(0);
        assertThat(erster.betrag()).isEqualByComparingTo("1166.20");
        assertThat(erster.mitSkonto()).isTrue();
        assertThat(erster.skontoBetrag()).isEqualByComparingTo("1166.20");
        assertThat(erster.skontoFrist()).isEqualTo(HEUTE.plusDays(5));
        assertThat(erster.iban()).isEqualTo(IBAN_LIEFERANT);
        assertThat(erster.kontoinhaber()).isEqualTo("Muster GmbH Konto");
        assertThat(erster.verwendungszweck()).isEqualTo("RE-1 Kd-Nr 4711");
        assertThat(vorschau.posten().get(1).sperrgrund()).isEqualTo(UeberweisungsPruefung.NICHT_GENEHMIGT);
        assertThat(vorschau.posten().get(1).iban()).isNull();
    }

    @Test
    void nachDerSkontofristGiltDerVolleBetrag() {
        var gd = rechnung(1, "1190.00");
        gd.setSkontoProzent(new BigDecimal("2"));
        gd.setSkontoTage(10);
        gibt(gd);

        var vorschau = service.vorschau(new SammelueberweisungVorschauAnfrage(List.of(1L), HEUTE.plusDays(6)),
                "t", null);

        assertThat(vorschau.posten().get(0).betrag()).isEqualByComparingTo("1190.00");
        assertThat(vorschau.posten().get(0).mitSkonto()).isFalse();
        assertThat(vorschau.posten().get(0).skontoBetrag()).isEqualByComparingTo("1166.20");
    }

    @Test
    void nichtSichtbareRechnungenFehlen() {
        var gd = rechnung(1, "100.00");
        gd.getDokument().setTyp(LieferantDokumentTyp.LIEFERSCHEIN);
        gibt(gd);

        var vorschau = service.vorschau(new SammelueberweisungVorschauAnfrage(List.of(1L, 99L), HEUTE), "t", null);

        assertThat(vorschau.posten()).isEmpty();
        assertThat(vorschau.anzahl()).isZero();
    }

    @Test
    void fehlendeOderUngueltigeEigeneIbanWirdGemeldet() {
        gibt(rechnung(1, "100.00"));
        eigene.setIban(null);
        assertThat(service.vorschau(new SammelueberweisungVorschauAnfrage(List.of(1L), HEUTE), "t", null)
                .auftraggeberFehler()).isEqualTo(SammelueberweisungService.EIGENE_IBAN_FEHLT);

        eigene.setIban("DE00370400440532013000");
        assertThat(service.vorschau(new SammelueberweisungVorschauAnfrage(List.of(1L), HEUTE), "t", null)
                .auftraggeberFehler()).isEqualTo(SammelueberweisungService.EIGENE_IBAN_UNGUELTIG);
    }

    @Test
    void ohneRechtVerboten() {
        doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN, RechnungsGenehmigungRecht.KEIN_RECHT))
                .when(recht).pruefeGenehmigen(any(), any());

        assertThatThrownBy(() -> service.vorschau(new SammelueberweisungVorschauAnfrage(List.of(1L), HEUTE), "t", null))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    void ungueltigeAuswahlUndDatum() {
        List<Long> zuViele = new ArrayList<>();
        for (long i = 1; i <= 201; i++) {
            zuViele.add(i);
        }
        assertThatThrownBy(() -> service.vorschau(new SammelueberweisungVorschauAnfrage(zuViele, HEUTE), "t", null))
                .hasMessageContaining("Bitte wähle 1 bis 200 Rechnungen aus.");
        assertThatThrownBy(() -> service.vorschau(new SammelueberweisungVorschauAnfrage(List.of(), HEUTE), "t", null))
                .hasMessageContaining("Bitte wähle 1 bis 200 Rechnungen aus.");
        assertThatThrownBy(() -> service.vorschau(
                new SammelueberweisungVorschauAnfrage(List.of(1L), HEUTE.minusDays(1)), "t", null))
                .hasMessageContaining("Das Ausführungsdatum muss zwischen heute und in 90 Tagen liegen.");
        assertThatThrownBy(() -> service.vorschau(
                new SammelueberweisungVorschauAnfrage(List.of(1L), HEUTE.plusDays(91)), "t", null))
                .hasMessageContaining("90 Tagen");
        assertThatThrownBy(() -> service.vorschau(
                new SammelueberweisungVorschauAnfrage(List.of(0L), HEUTE), "t", null))
                .hasMessageContaining("Ungültige ID.");
        assertThat(service.vorschau(new SammelueberweisungVorschauAnfrage(List.of(Long.MAX_VALUE), HEUTE), "t", null)
                .posten()).isEmpty();
    }

    @Test
    void dateiMitGeaendertemBetragOhneGesperrteUndUnbestaetigte() {
        var gut = rechnung(1, "1190.00");
        var unbestaetigt = rechnung(2, "50.00");
        var fremd = new LieferantBankverbindung();
        fremd.setId(9L);
        fremd.setIban("DE75512108001245126199");
        fremd.setAktiv(true);
        fremd.setQuelle(BankverbindungQuelle.KI);
        unbestaetigt.setBankverbindung(fremd);
        when(verbindungen.fuer(anyCollection())).thenReturn(Map.of(7L, List.of(konto, fremd)));
        gibt(gut, unbestaetigt);

        var datei = service.datei(new SammelueberweisungAnfrage(HEUTE.plusDays(1), List.of(
                new SammelueberweisungAnfrage.Posten(1L, new BigDecimal("1000.5")),
                new SammelueberweisungAnfrage.Posten(2L, null))), "t", null);

        String xml = new String(datei.inhalt(), StandardCharsets.UTF_8);
        assertThat(datei.dateiname()).isEqualTo("Sammelueberweisung_2026-12-21.xml");
        assertThat(xml).contains("<NbOfTxs>1</NbOfTxs>").contains("<InstdAmt Ccy=\"EUR\">1000.50</InstdAmt>")
                .contains("<Nm>Muster GmbH Konto</Nm>").contains("<Ustrd>RE-1 Kd-Nr 4711</Ustrd>")
                .doesNotContain("DE75512108001245126199");
    }

    @Test
    void dateiOhneUeberweisbarePostenOderMitAuftraggeberFehler() {
        var bezahlt = rechnung(1, "100.00");
        bezahlt.setBezahlt(true);
        gibt(bezahlt);
        var anfrage = new SammelueberweisungAnfrage(HEUTE, List.of(new SammelueberweisungAnfrage.Posten(1L, null)));

        assertThatThrownBy(() -> service.datei(anfrage, "t", null))
                .hasMessageContaining(SammelueberweisungService.NICHTS_UEBERWEISBAR);

        gibt(rechnung(1, "100.00"));
        eigene.setIban(null);
        assertThatThrownBy(() -> service.datei(anfrage, "t", null))
                .hasMessageContaining(SammelueberweisungService.EIGENE_IBAN_FEHLT);
    }

    @Test
    void dateiMitUngueltigemBetrag() {
        gibt(rechnung(1, "100.00"));
        for (String betrag : new String[] { "0", "-1", "100000000.00", "1.234" }) {
            var anfrage = new SammelueberweisungAnfrage(HEUTE,
                    List.of(new SammelueberweisungAnfrage.Posten(1L, new BigDecimal(betrag))));
            assertThatThrownBy(() -> service.datei(anfrage, "t", null))
                    .hasMessageContaining("Bitte gib für jede Rechnung einen Betrag über 0 € ein.");
        }
    }

    @Test
    void gutschriftKommtNieInDieDatei() {
        var gutschrift = rechnung(1, "100.00");
        gutschrift.getDokument().setTyp(LieferantDokumentTyp.GUTSCHRIFT);
        gibt(gutschrift);

        var vorschau = service.vorschau(new SammelueberweisungVorschauAnfrage(List.of(1L), HEUTE), "t", null);

        assertThat(vorschau.posten().get(0).sperrgrund()).isEqualTo(UeberweisungsPruefung.GUTSCHRIFT);
    }
}
