package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Consumer;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegAufteilungsModus;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Die Rechnung kam schon per E-Mail, der Scan zeigt, dass sie bezahlt ist: Sie darf nicht offen bleiben, sonst bezahlt
 * sie jemand ein zweites Mal. Nur Dummy-Daten.
 */
@Import(KassenbuchAbschlussService.class)
class BelegKettenDoppelZahlungTest extends BelegKettenTestBasis {

    private static final LocalDate TAG = LocalDate.of(2026, 6, 10);

    @Autowired private KassenbuchAbschlussService abschluss;
    @MockitoBean private AusgangsGeschaeftsDokumentService ausgangsrechnungen;

    private Long lieferantId;
    private Long ausDerMail;

    @BeforeEach
    void rechnungPerMail() {
        lieferantId = lieferant("Muster GmbH");
        ausDerMail = dokument(lieferantId, LieferantDokumentTyp.RECHNUNG, "RE-1", TAG, "100.00", "119.00");
    }

    @ParameterizedTest(name = "{0} mit {1}, gewählt {2}")
    @CsvSource({"RECHNUNG, Bar, BEZAHLT", "RECHNUNG, Bar,", "RECHNUNG, EC-Karte, BEZAHLT", "BELEG, Bar,",
            "BELEG, EC-Karte,", "BELEG, Selbst angelegt,"})
    void geprueftUndBezahlt_vorhandeneRechnungIstBezahlt(LieferantDokumentTyp art, String zahlungsart, String wahl) {
        assertThat(offenePosten()).containsExactly("RE-1");
        Long scan = scan(b -> b.setDokumentTyp(art));

        String uebernahme = aendern(scan, r -> {
            r.setZahlungsart(zahlungsart);
            r.setZahlungsstatus(wahl);
        }).getUebernahme();

        assertThat(uebernahme).isEqualTo("SCHON_VORHANDEN");
        assertThat(offenePosten()).isEmpty();
        assertThat(rechnung()).returns(true, LieferantGeschaeftsdokument::getBezahlt)
                .returns(TAG, LieferantGeschaeftsdokument::getBezahltAm);
        verify(auditService).protokolliereAenderung(any(), any(),
                contains("Rechnung vom Lieferanten auf bezahlt gesetzt"), any());
    }

    @Test
    void gewaehltesZahldatumZaehlt() {
        aendern(scan(b -> { }), r -> {
            r.setZahlungsart("EC-Karte");
            r.setZahlungsstatus("BEZAHLT");
            r.setBezahltAm(LocalDate.of(2026, 6, 15));
        });

        assertThat(rechnung().getBezahltAm()).isEqualTo(LocalDate.of(2026, 6, 15));
    }

    @Test
    void nochNichtGeprueftOderNichtBezahlt_bleibtOffen() {
        Long scan = scan(b -> b.setBelegKategorie(BelegKategorie.KASSE_AUSGABE));
        speichern(scan, r -> r.setNotiz("kommt noch"));
        assertThat(offenePosten()).containsExactly("RE-1");

        Long zweiter = scan(b -> { });
        aendern(zweiter, r -> r.setZahlungsstatus("OFFEN"));
        assertThat(offenePosten()).containsExactly("RE-1");
    }

    @Test
    void mischbon_nurDerHinweis() {
        Long scan = scan(b -> {
            b.setBelegKategorie(BelegKategorie.KASSE_AUSGABE);
            b.setAufteilungsModus(BelegAufteilungsModus.TEILWEISE);
            b.setBetragFirmaBrutto(new BigDecimal("59.50"));
        });

        assertThat(aendern(scan, r -> { }).getUebernahme()).isEqualTo("SCHON_VORHANDEN");

        assertThat(offenePosten()).containsExactly("RE-1");
    }

    /** Ohne Betrag an der Rechnung erkennt nur das Datum das Doppel; bezahlt ist damit nichts belegt. */
    @Test
    void rechnungOhneBetrag_nurDerHinweis() {
        tx.executeWithoutResult(s -> geschaeftsdokumentRepository.findById(ausDerMail).orElseThrow()
                .setBetragBrutto(null));

        assertThat(aendern(scan(b -> { }), r -> r.setZahlungsstatus("BEZAHLT")).getUebernahme())
                .isEqualTo("SCHON_VORHANDEN");

        assertThat(rechnung().getBezahlt()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"BEZAHLT", "OFFEN"})
    void schonBezahlt_bleibtWieEsIst(String wahl) {
        LocalDate frueher = LocalDate.of(2026, 6, 1);
        tx.executeWithoutResult(s -> geschaeftsdokumentRepository.findById(ausDerMail).orElseThrow()
                .bezahleVonHand(new BigDecimal("115.43"), frueher));

        aendern(scan(b -> { }), r -> r.setZahlungsstatus(wahl));

        assertThat(rechnung()).returns(true, LieferantGeschaeftsdokument::getBezahlt)
                .returns(frueher, LieferantGeschaeftsdokument::getBezahltAm)
                .satisfies(g -> assertThat(g.getTatsaechlichGezahlt()).isEqualByComparingTo("115.43"));
        verify(auditService, never()).protokolliereAenderung(any(), any(), contains("auf bezahlt gesetzt"), any());
    }

    @Test
    void genehmigteRechnung_wirdBezahlt_undBehaeltIhreWerte() {
        tx.executeWithoutResult(s -> geschaeftsdokumentRepository.findById(ausDerMail).orElseThrow()
                .setGenehmigt(true));

        aendern(scan(b -> b.setBelegDatum(LocalDate.of(2026, 6, 12))), r -> r.setZahlungsstatus("BEZAHLT"));

        assertThat(rechnung()).returns(true, LieferantGeschaeftsdokument::getBezahlt)
                .returns(true, LieferantGeschaeftsdokument::getGenehmigt)
                .returns(TAG, LieferantGeschaeftsdokument::getDokumentDatum)
                .returns("RE-1", LieferantGeschaeftsdokument::getDokumentNummer)
                .satisfies(g -> assertThat(g.getBetragBrutto()).isEqualByComparingTo("119.00"));
    }

    /** Nimmt jemand den Haken später von Hand heraus, setzt ihn eine neue Notiz nicht wieder, auch mit „bezahlt“ dabei. */
    @ParameterizedTest(name = "{0}, {1}, mitgesendet {2}")
    @CsvSource({"KASSE_AUSGABE, Bar,", "KASSE_AUSGABE, Bar, BEZAHLT", "BANK, EC-Karte, BEZAHLT",
            "BANK, Überweisung, BEZAHLT", "BANK, Überweisung,"})
    void vonHandWiederGeoeffnet_notizAmBelegAendertNichts(BelegKategorie kategorie, String zahlungsart, String status) {
        Long scan = scan(b -> b.setBelegKategorie(kategorie));
        aendern(scan, r -> {
            r.setZahlungsart(zahlungsart);
            r.setZahlungsstatus("BEZAHLT");
        });
        assertThat(rechnung().getBezahlt()).isTrue();
        oeffneWieder();

        aendern(scan, r -> {
            r.setNotiz("Quittung im Ordner");
            r.setZahlungsart(zahlungsart);
            r.setZahlungsstatus(status);
        });

        assertThat(rechnung().getBezahlt()).isFalse();
    }

    @Test
    void erstOffenDannBezahlt_wirktAuchAmGeprueftenBeleg() {
        Long scan = scan(b -> b.setZahlungsart("Überweisung"));
        aendern(scan, r -> r.setZahlungsstatus("OFFEN"));
        assertThat(rechnung().getBezahlt()).isFalse();

        aendern(scan, r -> {
            r.setZahlungsstatus("BEZAHLT");
            r.setBezahltAm(LocalDate.of(2026, 6, 20));
        });

        assertThat(rechnung()).returns(true, LieferantGeschaeftsdokument::getBezahlt)
                .returns(LocalDate.of(2026, 6, 20), LieferantGeschaeftsdokument::getBezahltAm);
    }

    /** Nach dem Wiederöffnen sagt der Nutzer ausdrücklich noch einmal „noch nicht“ und dann „bezahlt“. */
    @Test
    void wiederGeoeffnet_echterWechselZahltErneut() {
        Long scan = scan(b -> b.setZahlungsart("Überweisung"));
        aendern(scan, r -> r.setZahlungsstatus("BEZAHLT"));
        oeffneWieder();

        aendern(scan, r -> r.setZahlungsstatus("OFFEN"));
        assertThat(rechnung().getBezahlt()).isFalse();
        aendern(scan, r -> r.setZahlungsstatus("BEZAHLT"));

        assertThat(rechnung().getBezahlt()).isTrue();
    }

    /** Vor dem Prüfen gewählt, danach nur noch geprüft: Die Wahl gilt weiter, ob das Papier schon da war oder nicht. */
    @ParameterizedTest
    @ValueSource(strings = {"RE-1", "RE-2"})
    void wahlVorDemPruefen_zaehltBeimPruefen(String nummer) {
        Long scan = scan(b -> {
            b.setZahlungsart("Überweisung");
            b.setBelegNummer(nummer);
        });
        speichern(scan, r -> {
            r.setZahlungsstatus("BEZAHLT");
            r.setBezahltAm(LocalDate.of(2026, 6, 13));
        });
        assertThat(rechnung().getBezahlt()).isFalse();

        aendern(scan, r -> { });

        LieferantGeschaeftsdokument ziel = "RE-1".equals(nummer) ? rechnung() : datenZu(scan);
        assertThat(ziel).returns(true, LieferantGeschaeftsdokument::getBezahlt)
                .returns(LocalDate.of(2026, 6, 13), LieferantGeschaeftsdokument::getBezahltAm);
    }

    /** Erst wenn der ganze Betrag auf die Firma geht, ist die Zahlung der ganzen Rechnung belegt. */
    @Test
    void aufteilungKorrigiert_zahlungGehtMit() {
        Long scan = scan(b -> {
            b.setAufteilungsModus(BelegAufteilungsModus.TEILWEISE);
            b.setBetragFirmaBrutto(new BigDecimal("59.50"));
            b.setZahlungsart("EC-Karte");
        });
        aendern(scan, r -> r.setZahlungsstatus("BEZAHLT"));
        assertThat(rechnung().getBezahlt()).isFalse();

        aendern(scan, r -> r.setAufteilungsModus("VOLLSTAENDIG"));

        assertThat(rechnung().getBezahlt()).isTrue();
    }

    /** Dokument ohne erkannte Art: Es steht nie in den Offenen Posten und kann nicht bezahlt werden. */
    @ParameterizedTest
    @ValueSource(strings = {"SONSTIG", "BELEG"})
    void vorhandenesOhneZahlbareArt_keinVerlaufseintrag(LieferantDokumentTyp art) {
        tx.executeWithoutResult(s -> dokumentRepository.findById(ausDerMail).orElseThrow().setTyp(art));

        assertThat(aendern(scan(b -> b.setZahlungsart("EC-Karte")), r -> r.setZahlungsstatus("BEZAHLT"))
                .getUebernahme()).isEqualTo("SCHON_VORHANDEN");

        assertThat(rechnung().getBezahlt()).isFalse();
        verify(auditService, never()).protokolliereAenderung(any(), any(), contains("auf bezahlt gesetzt"), any());
    }

    /** Wie in den Offenen Posten: Ohne gezahlten Betrag rechnete die Erfolgsanalyse mit dem vollen Rechnungsbetrag. */
    @ParameterizedTest(name = "{0}, gezahlt am {1}: {2}, bestätigen {3}")
    @CsvSource({"Überweisung, 2026-06-15, 115.43, true", "Überweisung, 2026-07-15, 119.00, true",
            "Bar, 2026-06-10, 119.00, false"})
    void skonto_gezahlterBetragStehtAnDerRechnung(String zahlungsart, LocalDate am, BigDecimal gezahlt,
                                                  boolean bestaetigen) {
        mitSkonto(ausDerMail);

        aendern(scan(b -> { }), r -> {
            r.setZahlungsart(zahlungsart);
            r.setZahlungsstatus("BEZAHLT");
            r.setBezahltAm(am);
        });

        assertThat(rechnung()).returns(bestaetigen, LieferantGeschaeftsdokument::getGezahltBestaetigen)
                .returns(gezahlt.compareTo(new BigDecimal("119.00")) < 0, LieferantGeschaeftsdokument::getMitSkonto)
                .satisfies(g -> assertThat(g.getTatsaechlichGezahlt()).isEqualByComparingTo(gezahlt));
    }

    /** Was am eigenen Dokument schon von Hand eingetragen war, bleibt beim Umzug erhalten. */
    @Test
    void eigenesDokumentWeicht_gezahlterBetragGehtMit() {
        Long scan = scan(b -> b.setBelegNummer("RE-9"));
        aendern(scan, r -> r.setZahlungsstatus("OFFEN"));
        Long eigenes = datenZu(scan).getId();
        tx.executeWithoutResult(s -> geschaeftsdokumentRepository.findById(eigenes).orElseThrow()
                .bezahleVonHand(new BigDecimal("116.62"), LocalDate.of(2026, 6, 16)));
        nochUngeprueft(scan);

        assertThat(aendern(scan, r -> r.setBelegNummer("RE-1")).getUebernahme()).isEqualTo("SCHON_VORHANDEN");

        assertThat(rechnung()).returns(LocalDate.of(2026, 6, 16), LieferantGeschaeftsdokument::getBezahltAm)
                .returns(false, LieferantGeschaeftsdokument::getGezahltBestaetigen)
                .satisfies(g -> assertThat(g.getTatsaechlichGezahlt()).isEqualByComparingTo("116.62"));
    }

    /** Während im Büro jemand dieselbe Rechnung bezahlt, wird der Beleg geprüft: Dessen Betrag bleibt stehen. */
    @Test
    void gleichzeitigInOffenePostenBezahlt_wirdNichtUeberschrieben() throws Exception {
        Long scan = scan(b -> b.setZahlungsart("EC-Karte"));
        CountDownLatch gesperrt = new CountDownLatch(1);
        CompletableFuture<Void> buero = CompletableFuture.runAsync(() -> tx.executeWithoutResult(s -> {
            geschaeftsdokumentRepository.sperreZumBereinigen(List.of(ausDerMail)).getFirst()
                    .bezahleVonHand(new BigDecimal("115.43"), LocalDate.of(2026, 6, 18));
            gesperrt.countDown();
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(800));
        }));
        assertThat(gesperrt.await(10, TimeUnit.SECONDS)).isTrue();

        aendern(scan, r -> r.setZahlungsstatus("BEZAHLT"));
        buero.get(10, TimeUnit.SECONDS);

        assertThat(rechnung()).returns(LocalDate.of(2026, 6, 18), LieferantGeschaeftsdokument::getBezahltAm)
                .satisfies(g -> assertThat(g.getTatsaechlichGezahlt()).isEqualByComparingTo("115.43"));
    }

    /** Erst die Korrektur des Betrags zeigt das Doppel: Das eigene, bezahlte Dokument weicht, die Zahlung bleibt. */
    @Test
    void eigenesBezahltesDokumentWeicht_zahlungGehtMit() {
        Long scan = scan(b -> b.setBetragBrutto(new BigDecimal("11.90")));
        aendern(scan, r -> {
            r.setZahlungsstatus("BEZAHLT");
            r.setBezahltAm(LocalDate.of(2026, 6, 14));
        });
        nochUngeprueft(scan);

        assertThat(aendern(scan, r -> r.setBetragBrutto(new BigDecimal("119.00"))).getUebernahme())
                .isEqualTo("SCHON_VORHANDEN");

        assertThat(dokumentRepository.count()).isEqualTo(1);
        assertThat(rechnung()).returns(true, LieferantGeschaeftsdokument::getBezahlt)
                .returns(LocalDate.of(2026, 6, 14), LieferantGeschaeftsdokument::getBezahltAm);
    }

    /** Wie bei jeder Rechnung, die auch per E-Mail kam: Das Storno des Belegs lässt sie stehen, samt Zahlstand. */
    @Test
    void stornoDanach_rechnungBleibtBezahlt_undDerVerlaufSagtEs() {
        Long scan = scan(b -> b.setBelegKategorie(BelegKategorie.KASSE_AUSGABE));
        aendern(scan, r -> { });
        tx.executeWithoutResult(s -> belegRepository.findById(scan).orElseThrow().setFestgeschrieben(true));

        abschluss.storniere(scan, "Falsch erfasst", null, null);

        assertThat(rechnung().getBezahlt()).isTrue();
        verify(auditService).protokolliereStornierung(any(), any(),
                contains("Die Rechnung beim Lieferanten steht weiter auf bezahlt."), any());
    }

    private Long scan(Consumer<Beleg> anpassen) {
        return rechnungsBeleg(b -> {
            b.setLieferant(lieferantenRepository.findById(lieferantId).orElseThrow());
            b.setSachkonto(konto());
            anpassen.accept(b);
        });
    }

    private void oeffneWieder() {
        tx.executeWithoutResult(s -> geschaeftsdokumentRepository.findById(ausDerMail).orElseThrow()
                .nimmBezahltZurueck());
    }

    /** 3 % innerhalb von 8 Tagen: 115,43 statt 119,00. */
    private void mitSkonto(Long dokumentId) {
        tx.executeWithoutResult(s -> {
            LieferantGeschaeftsdokument daten = geschaeftsdokumentRepository.findById(dokumentId).orElseThrow();
            daten.setSkontoProzent(new BigDecimal("3.00"));
            daten.setSkontoTage(8);
        });
    }

    private LieferantGeschaeftsdokument rechnung() {
        return tx.execute(s -> geschaeftsdokumentRepository.findById(ausDerMail).orElseThrow());
    }
}
