package org.example.kalkulationsprogramm.service.offeneposten;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.LieferantBankverbindung;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Nach der Freigabe ändern nur Mitarbeiter mit „Rechnungen genehmigen“ die Rechnungsdaten. */
class FreigegebeneRechnungSperreTest {

    private static final LocalDate ZAHLTAG = LocalDate.of(2026, 12, 5);

    private final RechnungsGenehmigungRecht recht = mock(RechnungsGenehmigungRecht.class);
    private final FreigegebeneRechnungSperre sperre = new FreigegebeneRechnungSperre(recht);
    private LieferantDokument rechnung;

    @BeforeEach
    void setUp() {
        rechnung = new LieferantDokument();
        rechnung.setId(1L);
        rechnung.setTyp(LieferantDokumentTyp.RECHNUNG);
        rechnung.setLieferant(lieferant(7L));
        var gd = new LieferantGeschaeftsdokument();
        gd.setDokument(rechnung);
        gd.setGenehmigt(true);
        gd.setDokumentNummer("RE-1");
        gd.setDokumentDatum(LocalDate.of(2026, 12, 1));
        gd.setBetragNetto(new BigDecimal("100.00"));
        gd.setBetragBrutto(new BigDecimal("119.00"));
        gd.setMwstSatz(new BigDecimal("0.19"));
        gd.setZahlungsziel(LocalDate.of(2026, 12, 31));
        gd.setNettoTage(30);
        gd.setSkontoTage(8);
        gd.setSkontoProzent(new BigDecimal("2.00"));
        rechnung.setGeschaeftsdaten(gd);
        when(recht.darfGenehmigen(any(), any())).thenReturn(false);
    }

    private static Lieferanten lieferant(long id) {
        var lieferant = new Lieferanten();
        lieferant.setId(id);
        return lieferant;
    }

    private void aendere(Consumer<LieferantDokument> aenderung) {
        var vorher = sperre.merke(rechnung);
        aenderung.accept(rechnung);
        sperre.pruefeAenderung(vorher, rechnung, "t", null);
    }

    private void aendereDaten(Consumer<LieferantGeschaeftsdokument> aenderung) {
        aendere(d -> aenderung.accept(d.getGeschaeftsdaten()));
    }

    static Stream<Arguments> gesperrteAenderungen() {
        return Stream.of(
                daten("Nummer", g -> g.setDokumentNummer("RE-2")),
                daten("Datum", g -> g.setDokumentDatum(LocalDate.of(2026, 12, 2))),
                daten("Netto", g -> g.setBetragNetto(new BigDecimal("100.01"))),
                daten("Brutto", g -> g.setBetragBrutto(new BigDecimal("1190.00"))),
                daten("Zahlungsziel", g -> g.setZahlungsziel(null)),
                daten("Tage netto", g -> g.setNettoTage(14)),
                daten("Zahlungsart", g -> g.setZahlungsart("KREDITKARTE")),
                daten("Skonto-Tage", g -> g.setSkontoTage(null)),
                daten("Skonto-Prozent", g -> g.setSkontoProzent(new BigDecimal("3"))),
                daten("Bankverbindung", g -> {
                    var konto = new LieferantBankverbindung();
                    konto.setId(5L);
                    g.setBankverbindung(konto);
                }),
                dokument("Belegtyp", d -> d.setTyp(LieferantDokumentTyp.SONSTIG)),
                dokument("Lieferant", d -> d.setLieferant(lieferant(8L))));
    }

    private static Arguments daten(String name, Consumer<LieferantGeschaeftsdokument> aenderung) {
        return dokument(name, d -> aenderung.accept(d.getGeschaeftsdaten()));
    }

    private static Arguments dokument(String name, Consumer<LieferantDokument> aenderung) {
        return Arguments.of(name, aenderung);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("gesperrteAenderungen")
    void ohneRechtGesperrt(String name, Consumer<LieferantDokument> aenderung) {
        assertThatThrownBy(() -> aendere(aenderung)).isInstanceOfSatisfying(ResponseStatusException.class, e -> {
            assertThat(e.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
            assertThat(e.getReason()).isEqualTo("Diese Rechnung ist schon freigegeben. Ändern dürfen sie nur"
                    + " Mitarbeiter, die Rechnungen genehmigen dürfen.");
        });
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("gesperrteAenderungen")
    void mitRechtErlaubt(String name, Consumer<LieferantDokument> aenderung) {
        when(recht.darfGenehmigen(any(), any())).thenReturn(true);
        assertThatCode(() -> aendere(aenderung)).doesNotThrowAnyException();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("gesperrteAenderungen")
    void ohneFreigabeErlaubt(String name, Consumer<LieferantDokument> aenderung) {
        rechnung.getGeschaeftsdaten().setGenehmigt(false);
        assertThatCode(() -> aendere(aenderung)).doesNotThrowAnyException();
    }

    @Test
    void gleicheWerteInAndererSchreibweiseSindKeineAenderung() {
        assertThatCode(() -> aendereDaten(gd -> {
            gd.setDokumentNummer("RE-1 ");
            gd.setBetragNetto(new BigDecimal("100.0"));
            gd.setBetragBrutto(new BigDecimal("119"));
            gd.setMwstSatz(new BigDecimal("0.190"));
            gd.setSkontoProzent(new BigDecimal("2"));
            gd.setZahlungsart(" ");
        })).doesNotThrowAnyException();
    }

    @Test
    void bezahltUndBestelldatenBleibenFrei() {
        assertThatCode(() -> aendereDaten(gd -> {
            gd.bezahleVonHand(new BigDecimal("116.62"), ZAHLTAG);
            gd.setLiefertermin(LocalDate.of(2026, 12, 3));
            gd.setBestellnummer("B-1");
            gd.setReferenzNummer("AB-1");
            gd.setLagerbestellung(true);
        })).doesNotThrowAnyException();
    }

    @Test
    void zahlungsartIstFreiWennDieRechnungAlsBezahltGespeichertWird() {
        assertThatCode(() -> aendereDaten(gd -> {
            gd.bezahleVonHand(new BigDecimal("119"), ZAHLTAG);
            gd.setZahlungsart("KREDITKARTE");
        })).doesNotThrowAnyException();
        assertThatCode(() -> aendereDaten(gd -> gd.setZahlungsart("BAR"))).doesNotThrowAnyException();

        assertThatThrownBy(() -> aendereDaten(gd -> {
            gd.nimmBezahltZurueck();
            gd.setZahlungsart(null);
        })).hasMessageContaining(FreigegebeneRechnungSperre.GESPERRT);
    }

    @Test
    void mwstSatzZaehltNurWennErNichtAusDenBetraegenFolgt() {
        // Der Dialog leitet den Satz ab: nichts angefasst, trotzdem anders als gespeichert.
        assertThatCode(() -> aendereDaten(gd -> gd.setMwstSatz(null))).doesNotThrowAnyException();
        rechnung.getGeschaeftsdaten().setBetragNetto(null);
        assertThatCode(() -> aendereDaten(gd -> gd.setMwstSatz(new BigDecimal("0.19")))).doesNotThrowAnyException();

        assertThatThrownBy(() -> aendereDaten(gd -> gd.setMwstSatz(new BigDecimal("0.07"))))
                .hasMessageContaining(FreigegebeneRechnungSperre.GESPERRT);
    }

    @Test
    void andererBelegMitFreigabeWirdNichtUeberDenTypZurFreigegebenenRechnung() {
        rechnung.setTyp(LieferantDokumentTyp.LIEFERSCHEIN);

        assertThatCode(() -> aendereDaten(gd -> gd.setBetragBrutto(BigDecimal.TEN))).doesNotThrowAnyException();
        assertThatThrownBy(() -> aendere(d -> d.setTyp(LieferantDokumentTyp.RECHNUNG)))
                .hasMessageContaining(FreigegebeneRechnungSperre.GESPERRT);
    }

    @Test
    void ohneGeschaeftsdatenGibtEsKeineFreigabe() {
        rechnung.setGeschaeftsdaten(null);

        assertThatCode(() -> aendere(d -> d.setTyp(LieferantDokumentTyp.SONSTIG))).doesNotThrowAnyException();
        assertThat(sperre.istGesperrt(rechnung, "t", null)).isFalse();
        assertThat(sperre.istGesperrt(null, "t", null)).isFalse();
    }

    @Test
    void austauschNurMitRechtOderOhneFreigabe() {
        assertThatThrownBy(() -> sperre.pruefeAustausch(rechnung, "t", null))
                .hasMessageContaining(FreigegebeneRechnungSperre.GESPERRT);

        when(recht.darfGenehmigen(any(), any())).thenReturn(true);
        assertThatCode(() -> sperre.pruefeAustausch(rechnung, "t", null)).doesNotThrowAnyException();

        when(recht.darfGenehmigen(any(), any())).thenReturn(false);
        rechnung.getGeschaeftsdaten().setGenehmigt(null);
        assertThatCode(() -> sperre.pruefeAustausch(rechnung, "t", null)).doesNotThrowAnyException();
    }
}
