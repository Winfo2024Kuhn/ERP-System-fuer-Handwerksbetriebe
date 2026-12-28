package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.example.kalkulationsprogramm.domain.LieferantBankverbindung;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.junit.jupiter.api.Test;

/** Das beim Scannen gelesene Bankkonto kommt auch an, wenn Lieferant oder Art erst später stimmen. Dummy-IBAN. */
class BelegKettenBankverbindungTest extends BelegKettenTestBasis {

    private static final String IBAN = "DE02120300000000202051";

    private Long gescannt(LieferantDokumentTyp art, String ki) {
        return rechnungsBeleg(b -> {
            b.setDokumentTyp(art);
            b.setKiExtraktionJson(ki);
        });
    }

    private static String mitKonto() {
        return "{\"bankkonto\":{\"iban\":\"" + IBAN + "\",\"quelle\":\"KI\"}}";
    }

    /** Verbindung der Rechnung samt Lieferant, oder {@code null}. */
    private LieferantBankverbindung kontoZu(Long belegId) {
        return tx.execute(s -> {
            LieferantGeschaeftsdokument daten = dokumentRepository.findByBelegId(belegId).orElseThrow()
                    .getGeschaeftsdaten();
            LieferantBankverbindung konto = daten.getBankverbindung();
            org.hibernate.Hibernate.initialize(konto);
            return konto;
        });
    }

    private void pruefeKonto(Long belegId, Long lieferantId) {
        LieferantBankverbindung konto = kontoZu(belegId);
        assertThat(konto).isNotNull();
        assertThat(konto.getIban()).isEqualTo(IBAN);
        assertThat(konto.getLieferant().getId()).isEqualTo(lieferantId);
        assertThat(konto.isBestaetigt()).isFalse();
    }

    @Test
    void lieferantWechsel_kontoGehoertDanachZumNeuenLieferanten() {
        Long falscher = lieferant("Muster GmbH");
        Long richtiger = lieferant("Beispiel GmbH");
        Long belegId = gescannt(LieferantDokumentTyp.RECHNUNG, mitKonto());
        aendern(belegId, r -> r.setLieferantId(falscher));
        pruefeKonto(belegId, falscher);

        aendern(belegId, r -> r.setLieferantId(richtiger));

        pruefeKonto(belegId, richtiger);
    }

    @Test
    void lieferantWechselOhneGelesenesKonto_verweisAufDenAltenLieferantenFaelltWeg() {
        Long belegId = gescannt(LieferantDokumentTyp.RECHNUNG, mitKonto());
        Long falscher = lieferant("Muster GmbH");
        aendern(belegId, r -> r.setLieferantId(falscher));
        pruefeKonto(belegId, falscher);
        tx.executeWithoutResult(s -> belegRepository.findById(belegId).orElseThrow().setKiExtraktionJson(null));

        Long richtiger = lieferant("Beispiel GmbH");
        aendern(belegId, r -> r.setLieferantId(richtiger));

        assertThat(kontoZu(belegId)).isNull();
    }

    @Test
    void ausGutschriftWirdRechnung_kontoWirdNachgetragen() {
        Long lieferantId = lieferant("Muster GmbH");
        Long belegId = gescannt(LieferantDokumentTyp.GUTSCHRIFT, mitKonto());
        aendern(belegId, r -> r.setLieferantId(lieferantId));
        assertThat(kontoZu(belegId)).isNull();

        aendern(belegId, r -> r.setDokumentTyp("RECHNUNG"));

        pruefeKonto(belegId, lieferantId);
    }
}
