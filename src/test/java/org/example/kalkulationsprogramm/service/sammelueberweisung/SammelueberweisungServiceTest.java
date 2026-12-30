package org.example.kalkulationsprogramm.service.sammelueberweisung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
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
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.dto.offeneposten.ZurueckgestelltDto;
import org.example.kalkulationsprogramm.service.wareneingang.RechnungsRueckstellung;
import org.example.kalkulationsprogramm.domain.Abteilung;
import org.example.kalkulationsprogramm.domain.BankverbindungQuelle;
import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.domain.LieferantBankverbindung;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.offeneposten.SammelueberweisungAnfrage;
import org.example.kalkulationsprogramm.dto.offeneposten.SammelueberweisungVorschauAnfrage;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.FrontendUserProfileService;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes;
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
    private AnmeldeCodes anmeldeCodes;
    private BankverbindungenJeLieferant verbindungen;
    private FirmeninformationRepository firma;
    private RechnungsRueckstellung rueckstellung;
    private SammelueberweisungService service;
    private Firmeninformation eigene;
    private Lieferanten lieferant;
    private LieferantBankverbindung konto;

    @BeforeEach
    void setUp() {
        repository = mock(LieferantGeschaeftsdokumentRepository.class);
        zugriff = mock(LieferantDokumentZugriffService.class);
        anmeldeCodes = mock(AnmeldeCodes.class);
        var recht = new RechnungsGenehmigungRecht(anmeldeCodes, mock(FrontendUserProfileService.class));
        rechte(true, false);
        verbindungen = mock(BankverbindungenJeLieferant.class);
        firma = mock(FirmeninformationRepository.class);
        Clock clock = Clock.fixed(HEUTE.atTime(10, 15).atZone(ZoneId.systemDefault()).toInstant(),
                ZoneId.systemDefault());
        rueckstellung = mock(RechnungsRueckstellung.class);
        service = new SammelueberweisungService(repository, zugriff, recht, verbindungen, rueckstellung, firma,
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

    /** Der Aufrufer (Token „t“) mit den Haken seiner Abteilung; das Recht selbst ist echt. */
    private void rechte(boolean genehmigen, boolean sehen) {
        var abteilung = new Abteilung();
        abteilung.setDarfRechnungenGenehmigen(genehmigen);
        abteilung.setDarfRechnungenSehen(sehen);
        var mitarbeiter = new Mitarbeiter();
        mitarbeiter.setVorname("Max");
        mitarbeiter.setNachname("Mustermann");
        mitarbeiter.getAbteilungen().add(abteilung);
        when(anmeldeCodes.findeAktiven("t")).thenReturn(Optional.of(mitarbeiter));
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
    void zurueckgestellteKommenNichtInDieDatei() {
        gibt(rechnung(1, "100.00"), rechnung(2, "50.00"));
        when(rueckstellung.fuer(any())).thenReturn(Map.of(2L, new ZurueckgestelltDto(
                ZurueckgestelltDto.Grund.REKLAMATION_OFFEN, "Reklamation offen (Lieferschein 4711).", 5L)));

        var vorschau = service.vorschau(new SammelueberweisungVorschauAnfrage(List.of(1L, 2L), HEUTE), "t", null);

        assertThat(vorschau.anzahl()).isEqualTo(1);
        assertThat(vorschau.summe()).isEqualByComparingTo("100.00");
        assertThat(vorschau.posten().get(1).sperrgrund()).isEqualTo("Zurückgestellt – Ware noch klären");
        assertThatThrownBy(() -> service.datei(dateiAnfrage(2L), "t", null))
                .hasMessageContaining(SammelueberweisungService.NICHTS_UEBERWEISBAR);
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
    void ohneSehenUndGenehmigenVerboten() {
        rechte(false, false);

        assertThatThrownBy(() -> service.vorschau(new SammelueberweisungVorschauAnfrage(List.of(1L), HEUTE), "t", null))
                .isInstanceOfSatisfying(ResponseStatusException.class, SammelueberweisungServiceTest::istOhneRecht);
        assertThatThrownBy(() -> service.datei(dateiAnfrage(1L), "t", null))
                .isInstanceOfSatisfying(ResponseStatusException.class, SammelueberweisungServiceTest::istOhneRecht);
        verifyNoInteractions(repository);
    }

    private static void istOhneRecht(ResponseStatusException e) {
        assertThat(e.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(e.getReason())
                .isEqualTo("Das dürfen nur Mitarbeiter, die Eingangsrechnungen sehen oder genehmigen dürfen.");
    }

    private static SammelueberweisungAnfrage dateiAnfrage(Long... ids) {
        return new SammelueberweisungAnfrage(HEUTE, Stream.of(ids)
                .map(id -> new SammelueberweisungAnfrage.Posten(id, null)).toList());
    }

    /** Buchhaltung: „Genehmigte Rechnungen sehen“ reicht – nicht genehmigte gibt es für sie nicht. */
    @Test
    void nurSehenBekommtGenehmigteAberKeineNichtGenehmigten() {
        rechte(false, true);
        var offen = rechnung(2, "50.00");
        offen.setGenehmigt(false);
        var unklar = rechnung(3, "60.00");
        unklar.setGenehmigt(null);
        gibt(rechnung(1, "100.00"), offen, unklar);

        var vorschau = service.vorschau(new SammelueberweisungVorschauAnfrage(List.of(1L, 2L, 3L), HEUTE), "t", null);
        String xml = new String(service.datei(dateiAnfrage(1L, 2L, 3L), "t", null).inhalt(), StandardCharsets.UTF_8);

        assertThat(vorschau.posten()).extracting(p -> p.id()).containsExactly(1L);
        assertThat(vorschau.anzahl()).isEqualTo(1);
        assertThat(vorschau.summe()).isEqualByComparingTo("100.00");
        assertThat(xml).contains("<NbOfTxs>1</NbOfTxs>").contains("RE-1").doesNotContain("RE-2", "RE-3");
    }

    @Test
    void nurSehenOhneGenehmigteRechnungErzeugtKeineDatei() {
        rechte(false, true);
        var offen = rechnung(2, "50.00");
        offen.setGenehmigt(false);
        gibt(offen);

        assertThatThrownBy(() -> service.datei(dateiAnfrage(2L), "t", null))
                .hasMessageContaining(SammelueberweisungService.NICHTS_UEBERWEISBAR);
    }

    @Test
    void nurSehenOhneDokumenttypRechtRechnungBekommtNichts() {
        rechte(false, true);
        when(zugriff.sichtbareTypen(any(), any())).thenReturn(Optional.of(EnumSet.of(LieferantDokumentTyp.LIEFERSCHEIN)));
        gibt(rechnung(1, "100.00"));

        var vorschau = service.vorschau(new SammelueberweisungVorschauAnfrage(List.of(1L), HEUTE), "t", null);

        assertThat(vorschau.posten()).isEmpty();
        assertThat(vorschau.anzahl()).isZero();
        assertThatThrownBy(() -> service.datei(dateiAnfrage(1L), "t", null))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(e.getReason()).isEqualTo(SammelueberweisungService.NICHTS_UEBERWEISBAR);
                });
    }

    @Test
    void nurSehenBekommtUnbestaetigteBankverbindungGesperrt() {
        rechte(false, true);
        konto.setBestaetigt(false);
        gibt(rechnung(1, "100.00"));

        var vorschau = service.vorschau(new SammelueberweisungVorschauAnfrage(List.of(1L), HEUTE), "t", null);

        assertThat(vorschau.posten().get(0).sperrgrund()).isNotNull();
        assertThatThrownBy(() -> service.datei(dateiAnfrage(1L), "t", null))
                .hasMessageContaining(SammelueberweisungService.NICHTS_UEBERWEISBAR);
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

    @Test
    void dateiOhneGenehmigungsrechtHoechstensRechnungsbetrag() {
        rechte(false, true);
        var nichtGenehmigt = rechnung(2, "50.00");
        nichtGenehmigt.setGenehmigt(false);
        gibt(rechnung(1, "100.00"), nichtGenehmigt);

        assertThatThrownBy(() -> service.datei(betraege("100.01", "50.00"), "t", null))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(e.getReason()).isEqualTo("Der Betrag darf nicht höher sein als der Rechnungsbetrag.");
                });

        // Rechnung 2 sieht der Aufrufer nicht: keine Meldung zu ihrem Betrag, sie fehlt nur in der Datei.
        assertThat(xml(betraege("100", "999.00"))).contains("<NbOfTxs>1</NbOfTxs>").contains(">100.00<");
    }

    @Test
    void dateiMitGenehmigungsrechtAuchMehrAlsRechnungsbetrag() {
        gibt(rechnung(1, "100.00"));

        assertThat(xml(betraege("100.01", null))).contains(">100.01<");
    }

    private String xml(SammelueberweisungAnfrage anfrage) {
        return new String(service.datei(anfrage, "t", null).inhalt(), StandardCharsets.UTF_8);
    }

    private static SammelueberweisungAnfrage betraege(String erster, String zweiter) {
        return new SammelueberweisungAnfrage(HEUTE, List.of(
                new SammelueberweisungAnfrage.Posten(1L, new BigDecimal(erster)),
                new SammelueberweisungAnfrage.Posten(2L, zweiter == null ? null : new BigDecimal(zweiter))));
    }
}
