package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Consumer;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegAufteilungsModus;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.dto.BelegDto.VorhandenesDokument;
import org.example.kalkulationsprogramm.mapper.BelegMapper;
import org.example.kalkulationsprogramm.service.beleg.BelegAbfrage;
import org.example.kalkulationsprogramm.service.beleg.BelegZusatzLader;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Was das Prüf-Fenster über das Papier erfährt, das beim Lieferanten schon da war, und über den Zahlstand eines Belegs
 * ohne eigenes Dokument. Nur Dummy-Daten.
 */
class BelegKettenVorhandenesDokumentTest extends BelegKettenTestBasis {

    private static final LocalDate TAG = LocalDate.of(2026, 6, 10);
    private static final LocalDate GEZAHLT = LocalDate.of(2026, 6, 18);

    @Autowired private BelegAbfrage abfrage;
    @Autowired private BelegMapper mapper;
    @Autowired private BelegZusatzLader zusatzLader;

    private Long lieferantId;
    private Long ausDerMail;

    @BeforeEach
    void rechnungPerMail() {
        lieferantId = lieferant("Muster GmbH");
        ausDerMail = dokument(lieferantId, LieferantDokumentTyp.RECHNUNG, "RE-1", TAG, "100.00", "119.00");
    }

    @Test
    void bezahltUebernommen_stehtInAntwortUndEinzelsicht_nichtInListen() {
        Long scan = scan(b -> { });
        VorhandenesDokument bezahlt = new VorhandenesDokument("RECHNUNG", "RE-1", true, GEZAHLT, null);

        assertThat(aendern(scan, this::bezahlt).getVorhandenesDokument()).isEqualTo(bezahlt);

        assertThat(einzeln(scan).getVorhandenesDokument()).isEqualTo(bezahlt);
        assertThat(inListe(scan).getVorhandenesDokument()).isNull();
    }

    @Test
    void keinDoppel_null() {
        Long scan = scan(b -> b.setBelegNummer("RE-2"));

        assertThat(aendern(scan, this::bezahlt).getVorhandenesDokument()).isNull();
        assertThat(einzeln(scan)).returns(null, BelegDto.Response::getVorhandenesDokument)
                .returns(true, BelegDto.Response::getEingangsrechnungBezahlt);
    }

    @ParameterizedTest
    @EnumSource(value = LieferantDokumentTyp.class,
            names = {"LIEFERSCHEIN", "ANGEBOT", "AUFTRAGSBESTAETIGUNG", "WERKSTOFFZEUGNIS"})
    void artOhneZahlung_bezahltNull(LieferantDokumentTyp art) {
        dokument(lieferantId, art, "D-1", TAG, null, null);
        Long scan = scan(b -> {
            b.setDokumentTyp(art);
            b.setBelegNummer("D-1");
            b.setZahlungsart("EC-Karte");
        });

        assertThat(aendern(scan, r -> { }).getVorhandenesDokument())
                .isEqualTo(new VorhandenesDokument(art.name(), "D-1", null, null, null));
        assertThat(einzeln(scan).getEingangsrechnungBezahlt()).isNull();
    }

    /** Die Korrektur am Beleg setzt die Rechnung nicht zurück, das Fenster erfährt aber ihren Stand. */
    @Test
    void korrekturAufOffen_rechnungBleibtBezahlt() {
        Long scan = scan(b -> { });
        aendern(scan, this::bezahlt);

        BelegDto.Response antwort = aendern(scan, r -> r.setZahlungsstatus("OFFEN"));

        assertThat(antwort.getVorhandenesDokument())
                .isEqualTo(new VorhandenesDokument("RECHNUNG", "RE-1", true, GEZAHLT, null));
        assertThat(antwort).returns(false, BelegDto.Response::getEingangsrechnungBezahlt)
                .returns(null, BelegDto.Response::getEingangsrechnungBezahltAm);
        assertThat(offenePosten()).isEmpty();
    }

    @Test
    void erneutGeoeffnet_liefertDenGespeichertenZahlstandDesBelegs() {
        Long scan = scan(b -> { });
        aendern(scan, this::bezahlt);
        oeffneRechnung();
        aendern(scan, r -> r.setNotiz("ohne Zahlstand gesendet"));

        assertThat(einzeln(scan)).returns(null, BelegDto.Response::getEingangsrechnungId)
                .returns(true, BelegDto.Response::getEingangsrechnungBezahlt)
                .returns(GEZAHLT, BelegDto.Response::getEingangsrechnungBezahltAm)
                .returns(new VorhandenesDokument("RECHNUNG", "RE-1", false, null, "WIEDER_GEOEFFNET"),
                        BelegDto.Response::getVorhandenesDokument);
    }

    /** Hat der Beleg ein eigenes Dokument, zählt nur dessen Zahlstand; am Beleg bleibt nichts liegen. */
    @Test
    void eigenesDokument_alleinigeWahrheit() {
        Long scan = scan(b -> b.setBelegNummer("RE-2"));
        aendern(scan, this::bezahlt);
        tx.executeWithoutResult(s -> dokumentRepository.findByBelegId(scan).orElseThrow().getGeschaeftsdaten()
                .nimmBezahltZurueck());

        assertThat(einzeln(scan).getEingangsrechnungBezahlt()).isFalse();
        assertThat(gespeichert(scan)).returns(null, Beleg::getBezahlt).returns(null, Beleg::getBezahltAm);
    }

    /** Die Rechnung lautet nur über den Firmenanteil: dasselbe Papier, aber nicht derselbe Betrag. */
    @Test
    void offenWeil_betragWeichtAb() {
        Long scan = scan(b -> {
            b.setAufteilungsModus(BelegAufteilungsModus.TEILWEISE);
            b.setBetragBrutto(new BigDecimal("178.50"));
            b.setBetragFirmaBrutto(new BigDecimal("119.00"));
        });

        assertThat(offenWeil(aendern(scan, this::bezahlt))).isEqualTo("BETRAG_WEICHT_AB");
    }

    @Test
    void offenWeil_teilsPrivat() {
        Long scan = scan(b -> {
            b.setBelegKategorie(BelegKategorie.KASSE_AUSGABE);
            b.setZahlungsart("Bar");
            b.setAufteilungsModus(BelegAufteilungsModus.TEILWEISE);
            b.setBetragFirmaBrutto(new BigDecimal("59.50"));
        });

        assertThat(offenWeil(aendern(scan, r -> { }))).isEqualTo("TEILS_PRIVAT");
    }

    @Test
    void offenWeil_wiederGeoeffnet_auchWennBezahltMitgesendetWird() {
        Long scan = scan(b -> { });
        aendern(scan, this::bezahlt);
        oeffneRechnung();

        assertThat(offenWeil(einzeln(scan))).isEqualTo("WIEDER_GEOEFFNET");
        assertThat(offenWeil(aendern(scan, this::bezahlt))).isEqualTo("WIEDER_GEOEFFNET");
    }

    /** Alte Belege (vor V492) und Rechnungen ohne Betrag: Der Grund ist nicht sicher, also keiner. */
    @Test
    void offenWeil_unsicher_null() {
        Long alt = scan(b -> {
            b.setZahlungsart("EC-Karte");
            b.setStatus(BelegStatus.VALIDIERT);
        });
        assertThat(einzeln(alt).getVorhandenesDokument())
                .isEqualTo(new VorhandenesDokument("RECHNUNG", "RE-1", false, null, null));

        tx.executeWithoutResult(s -> geschaeftsdokumentRepository.findById(ausDerMail).orElseThrow()
                .setBetragBrutto(null));
        assertThat(offenWeil(aendern(scan(b -> { }), this::bezahlt))).isNull();
    }

    @Test
    void ungeprueftOderNichtBezahlt_keinGrund() {
        Long scan = scan(b -> { });

        assertThat(offenWeil(speichern(scan, this::bezahlt))).isNull();
        assertThat(offenWeil(aendern(scan, r -> r.setZahlungsstatus("OFFEN")))).isNull();
    }

    private void bezahlt(BelegDto.UpdateRequest r) {
        r.setZahlungsstatus("BEZAHLT");
        r.setBezahltAm(GEZAHLT);
    }

    private static String offenWeil(BelegDto.Response antwort) {
        assertThat(antwort.getVorhandenesDokument()).isNotNull()
                .returns(false, VorhandenesDokument::bezahlt).returns(null, VorhandenesDokument::bezahltAm);
        return antwort.getVorhandenesDokument().offenWeil();
    }

    private BelegDto.Response einzeln(Long id) {
        return abfrage.beleg(id);
    }

    private BelegDto.Response inListe(Long id) {
        return tx.execute(s -> {
            Beleg beleg = belegRepository.findById(id).orElseThrow();
            return mapper.toListenDto(beleg, zusatzLader.lade(List.of(beleg)));
        });
    }

    private Beleg gespeichert(Long id) {
        return tx.execute(s -> belegRepository.findById(id).orElseThrow());
    }

    private void oeffneRechnung() {
        tx.executeWithoutResult(s -> geschaeftsdokumentRepository.findById(ausDerMail).orElseThrow()
                .nimmBezahltZurueck());
    }

    private Long scan(Consumer<Beleg> anpassen) {
        return rechnungsBeleg(b -> {
            b.setLieferant(lieferantenRepository.findById(lieferantId).orElseThrow());
            b.setZahlungsart("Überweisung");
            b.setSachkonto(konto());
            anpassen.accept(b);
        });
    }
}
