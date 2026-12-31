package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;

/** Bezahlt oder offen: ohne erkannte Art mit Auswahl im Prüf-Fenster und ohne Auswahl je Zahlungsart. */
class BelegKettenZahlstatusTest extends BelegKettenTestBasis {

    @ParameterizedTest
    @NullSource
    @EnumSource(value = LieferantDokumentTyp.class, names = "SONSTIG")
    void ohneErkannteArt_dieAuswahlZaehlt(LieferantDokumentTyp art) {
        Long offen = rechnungsBeleg(b -> {
            b.setDokumentTyp(art);
            b.setZahlungsart("Überweisung");
        });
        Long bezahlt = rechnungsBeleg(b -> {
            b.setDokumentTyp(art);
            b.setBelegNummer("RE-2");
            b.setZahlungsart("Überweisung");
        });
        Long lieferantId = lieferant("Muster GmbH");

        String offenErgebnis = aendern(offen, r -> {
            r.setLieferantId(lieferantId);
            r.setDokumentTyp(art == null ? null : art.name());
            r.setStatus("VALIDIERT");
            r.setZahlungsstatus("OFFEN");
        }).getUebernahme();
        String bezahltErgebnis = aendern(bezahlt, r -> {
            r.setLieferantId(lieferantId);
            r.setDokumentTyp(art == null ? null : art.name());
            r.setZahlungsstatus("BEZAHLT");
            r.setBezahltAm(LocalDate.of(2026, 6, 11));
        }).getUebernahme();

        assertThat(offenErgebnis).isEqualTo("OFFENE_POSTEN");
        assertThat(bezahltErgebnis).isEqualTo("BESTELLUNGEN");
        assertThat(offenePosten()).containsExactly("RE-1");
        tx.executeWithoutResult(s -> assertThat(dokumentRepository.findByBelegId(bezahlt).orElseThrow()
                .getGeschaeftsdaten().getBezahltAm()).isEqualTo(LocalDate.of(2026, 6, 11)));

        // Auch nachträglich umstellen geht.
        assertThat(aendern(bezahlt, r -> r.setZahlungsstatus("OFFEN")).getUebernahme()).isEqualTo("OFFENE_POSTEN");
        assertThat(offenePosten()).containsExactlyInAnyOrder("RE-1", "RE-2");
    }

    /** Zahlungsart am Beleg ; von der KI gelesen ; erwartet. */
    @ParameterizedTest
    @CsvSource(delimiter = ';', value = {
            "Bar;;BESTELLUNGEN", "EC-Karte;;BESTELLUNGEN", "Kreditkarte;;BESTELLUNGEN", "PayPal;;BESTELLUNGEN",
            "Online-Zahlung;AMAZON_PAY;BESTELLUNGEN", "Online-Zahlung;;BESTELLUNGEN", "Überweisung;VORAUSKASSE;BESTELLUNGEN",
            "Überweisung;;OFFENE_POSTEN", "Lastschrift;;OFFENE_POSTEN", "Scheck;;OFFENE_POSTEN",
            "Rechnung;;OFFENE_POSTEN", ";;OFFENE_POSTEN", "Überweisung;BAR;OFFENE_POSTEN" })
    void ohneAuswahl_entscheidetDieZahlungsart(String amBeleg, String vonDerKi, String erwartet) {
        Long id = rechnungsBeleg(b -> {
            b.setZahlungsart(amBeleg);
            b.setKiZahlungsart(vonDerKi);
        });

        assertThat(aendern(id, r -> r.setLieferantId(lieferant("Muster GmbH"))).getUebernahme()).isEqualTo(erwartet);
    }

    /** „Bezahlt“ ohne Datum: Bar und EC sind am Tag des Belegs gezahlt, eine Überweisung gilt ab heute. */
    @ParameterizedTest
    @CsvSource({ "Bar,true", "EC-Karte,true", "Überweisung,false" })
    void bezahltOhneDatum_sofortBezahltesZaehltAmBelegdatum(String zahlungsart, boolean amBelegdatum) {
        Long id = rechnungsBeleg(b -> b.setSachkonto(konto()));

        aendern(id, r -> {
            r.setLieferantId(lieferant("Muster GmbH"));
            r.setBelegDatum(LocalDate.of(2026, 6, 8));
            r.setZahlungsart(zahlungsart);
            r.setZahlungsstatus("BEZAHLT");
        });

        assertThat(datenZu(id).getBezahltAm()).isEqualTo(amBelegdatum ? LocalDate.of(2026, 6, 8) : LocalDate.now());
    }

    @Test
    void ausDerKasseBezahltOhneDatum_zaehltAmBelegdatum() {
        Long id = rechnungsBeleg(b -> b.setBelegKategorie(BelegKategorie.KASSE_AUSGABE));

        aendern(id, r -> {
            r.setLieferantId(lieferant("Muster GmbH"));
            r.setZahlungsstatus("BEZAHLT");
        });

        assertThat(datenZu(id).getBezahltAm()).isEqualTo(LocalDate.of(2026, 6, 10));
    }

    /** Vom Programm als bezahlt gesetzt: Wird das falsch gelesene Belegdatum korrigiert, geht das Zahldatum mit. */
    @Test
    void korrigiertesBelegdatum_ziehtDasAutomatischeZahldatumMit() {
        Long id = rechnungsBeleg(b -> b.setZahlungsart("Bar"));
        aendern(id, r -> r.setLieferantId(lieferant("Muster GmbH")));
        assertThat(datenZu(id).getBezahltAm()).isEqualTo(LocalDate.of(2026, 6, 10));
        nochUngeprueft(id);

        aendern(id, r -> {
            r.setBelegDatum(LocalDate.of(2026, 6, 1));
            r.setStatus("VALIDIERT");
        });

        assertThat(datenZu(id).getBezahltAm()).isEqualTo(LocalDate.of(2026, 6, 1));
    }
}
