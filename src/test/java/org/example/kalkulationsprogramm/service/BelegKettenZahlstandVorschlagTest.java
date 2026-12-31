package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.function.Consumer;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.dto.BelegDto.ZahlstandVorschlag;
import org.example.kalkulationsprogramm.mapper.BelegMapper;
import org.example.kalkulationsprogramm.service.beleg.BelegAbfrage;
import org.example.kalkulationsprogramm.service.beleg.BelegZusatzLader;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;

/** Womit das Prüf-Fenster eine Rechnung vorbelegt, damit „Zahlung im Voraus“ und „bereits gezahlt“ nicht verloren gehen. */
class BelegKettenZahlstandVorschlagTest extends BelegKettenTestBasis {

    private static final ZahlstandVorschlag VORAUSKASSE = new ZahlstandVorschlag(true, "VORAUSKASSE");
    private static final ZahlstandVorschlag LAUT_RECHNUNG = new ZahlstandVorschlag(true, "LAUT_RECHNUNG");

    @Autowired private BelegAbfrage abfrage;
    @Autowired private BelegMapper mapper;
    @Autowired private BelegZusatzLader zusatzLader;

    private Long imVoraus;
    private Long normal;

    @BeforeEach
    void lieferanten() {
        imVoraus = lieferant("Muster Onlinehandel");
        normal = lieferant("Muster GmbH");
        tx.executeWithoutResult(s -> lieferantenRepository.findById(imVoraus).orElseThrow().setVorauskasse(true));
    }

    @Test
    void vorauskasse_vorschlagImFensterUndInDerListe_ohneWahlBezahlt() {
        Long id = scan(imVoraus, b -> { });

        assertThat(abfrage.beleg(id)).returns(VORAUSKASSE, BelegDto.Response::getZahlstandVorschlag)
                .returns(null, BelegDto.Response::getEingangsrechnungBezahlt);
        assertThat(inListe(id)).returns(VORAUSKASSE, BelegDto.Response::getZahlstandVorschlag)
                .satisfies(r -> assertThat(r.getPlatz()).hasToString("RECHNUNGEN"));

        assertThat(aendern(id, r -> { })).returns("BESTELLUNGEN", BelegDto.Response::getUebernahme)
                .returns(null, BelegDto.Response::getZahlstandVorschlag);
        assertThat(datenZu(id).getBezahlt()).isTrue();
    }

    @ParameterizedTest
    @CsvSource({"OFFEN, false, OFFENE_POSTEN", "BEZAHLT, true, BESTELLUNGEN"})
    void vorauskasse_gesendeteWahlGilt(String wahl, boolean bezahlt, String uebernahme) {
        Long id = scan(imVoraus, b -> { });

        assertThat(aendern(id, r -> r.setZahlungsstatus(wahl)).getUebernahme()).isEqualTo(uebernahme);

        assertThat(datenZu(id).getBezahlt()).isEqualTo(bezahlt);
        assertThat(offenePosten()).hasSize(bezahlt ? 0 : 1);
    }

    /** Zwischengespeichert und noch nicht geprüft: Fenster und Liste zeigen die Wahl, nicht mehr den Vorschlag. */
    @ParameterizedTest
    @CsvSource({"true, OFFEN, false, RECHNUNGEN_UND_OFFENE_POSTEN", "false, BEZAHLT, true, RECHNUNGEN"})
    void gespeicherteWahl_schlaegtDenVorschlag(boolean voraus, String wahl, boolean bezahlt, String platz) {
        Long id = scan(voraus ? imVoraus : normal, b -> { });

        speichern(id, r -> r.setZahlungsstatus(wahl));

        for (BelegDto.Response r : List.of(abfrage.beleg(id), inListe(id))) {
            assertThat(r.getZahlstandVorschlag()).isNull();
            assertThat(r.getEingangsrechnungBezahlt()).isEqualTo(bezahlt);
            assertThat(r.getPlatz()).hasToString(platz);
        }
    }

    /** Zahlungsart am Beleg ; von der KI gelesen ; „bereits gezahlt“ laut KI ; Vorschlag. */
    @ParameterizedTest
    @CsvSource(delimiter = ';', value = {
            "EC-Karte;;false;true", "Online-Zahlung;;false;true", "Überweisung;VORAUSKASSE;false;true",
            "Überweisung;;true;true", ";;true;true",
            "Überweisung;;false;false", "Überweisung;PAYPAL;true;false", ";;false;false"})
    void lautRechnung(String amBeleg, String vonDerKi, boolean bereitsGezahlt, boolean vorschlag) {
        Long id = scan(normal, b -> {
            b.setZahlungsart(amBeleg);
            b.setKiZahlungsart(vonDerKi);
            b.setKiExtraktionJson("{\"bereitsGezahlt\":" + bereitsGezahlt + "}");
        });

        assertThat(abfrage.beleg(id).getZahlstandVorschlag()).isEqualTo(vorschlag ? LAUT_RECHNUNG : null);

        assertThat(aendern(id, r -> { }).getUebernahme()).isEqualTo(vorschlag ? "BESTELLUNGEN" : "OFFENE_POSTEN");
    }

    /** Der Lieferant ist noch nicht erkannt: Was auf der Rechnung steht, zählt trotzdem schon. */
    @Test
    void ohneLieferant_lautRechnung() {
        Long id = rechnungsBeleg(b -> b.setZahlungsart("PayPal"));

        assertThat(abfrage.beleg(id).getZahlstandVorschlag()).isEqualTo(LAUT_RECHNUNG);
    }

    @Test
    void ohneBedeutung_null() {
        Long gutschrift = scan(imVoraus, b -> b.setDokumentTyp(LieferantDokumentTyp.GUTSCHRIFT));
        Long bar = scan(imVoraus, b -> {
            b.setBelegKategorie(BelegKategorie.KASSE_AUSGABE);
            b.setZahlungsart("Bar");
        });
        Long bon = scan(imVoraus, b -> b.setDokumentTyp(LieferantDokumentTyp.BELEG));
        Long lieferschein = scan(imVoraus, b -> b.setDokumentTyp(LieferantDokumentTyp.LIEFERSCHEIN));

        for (Long id : List.of(gutschrift, bar, bon, lieferschein)) {
            assertThat(abfrage.beleg(id).getZahlstandVorschlag()).isNull();
        }
    }

    private Long scan(Long lieferantId, Consumer<Beleg> anpassen) {
        return rechnungsBeleg(b -> {
            b.setLieferant(lieferantenRepository.findById(lieferantId).orElseThrow());
            anpassen.accept(b);
        });
    }

    private BelegDto.Response inListe(Long id) {
        return tx.execute(s -> {
            Beleg beleg = belegRepository.findById(id).orElseThrow();
            return mapper.toListenDto(beleg, zusatzLader.lade(List.of(beleg)));
        });
    }
}
