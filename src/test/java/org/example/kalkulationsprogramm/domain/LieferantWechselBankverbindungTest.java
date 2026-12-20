package org.example.kalkulationsprogramm.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * Wechselt der Lieferant einer Rechnung, darf sie nicht auf ein Konto des alten Lieferanten zeigen
 * (sonst falscher Sperrgrund „deaktivierte Bankverbindung“ und falsches Empfängerkonto).
 */
class LieferantWechselBankverbindungTest {

    private static Lieferanten lieferant(long id) {
        var l = new Lieferanten();
        l.setId(id);
        return l;
    }

    private static LieferantBankverbindung kontoVon(Lieferanten l) {
        var b = new LieferantBankverbindung();
        b.setId(3L);
        b.setLieferant(l);
        return b;
    }

    private static LieferantGeschaeftsdokument rechnungVon(Lieferanten l) {
        var dokument = new LieferantDokument();
        dokument.setLieferant(l);
        var gd = new LieferantGeschaeftsdokument();
        gd.setDokument(dokument);
        dokument.setGeschaeftsdaten(gd);
        gd.setBankverbindung(kontoVon(l));
        return gd;
    }

    @Test
    void anderer_lieferant_leert_die_bankverbindung() {
        var gd = rechnungVon(lieferant(7L));

        gd.getDokument().setLieferant(lieferant(8L));

        assertThat(gd.getBankverbindung()).isNull();
    }

    @Test
    void derselbe_lieferant_behaelt_die_bankverbindung() {
        var alt = lieferant(7L);
        var gd = rechnungVon(alt);
        var konto = gd.getBankverbindung();

        gd.getDokument().setLieferant(lieferant(7L));

        assertThat(gd.getBankverbindung()).isSameAs(konto);
    }

    @Test
    void ohne_lieferant_wird_die_bankverbindung_geleert() {
        var gd = rechnungVon(lieferant(7L));

        gd.getDokument().setLieferant(null);

        assertThat(gd.getBankverbindung()).isNull();
    }

    @Test
    void fremde_bankverbindung_wird_auch_direkt_an_der_rechnung_entfernt() {
        var gd = rechnungVon(lieferant(7L));
        gd.setBankverbindung(kontoVon(lieferant(9L)));

        gd.entferneFremdeBankverbindung();

        assertThat(gd.getBankverbindung()).isNull();
    }
}
