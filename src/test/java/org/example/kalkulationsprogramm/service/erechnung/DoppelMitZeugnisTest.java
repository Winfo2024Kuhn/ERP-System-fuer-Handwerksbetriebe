package org.example.kalkulationsprogramm.service.erechnung;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.ZeugnisAufteilung;
import org.example.kalkulationsprogramm.domain.ZeugnisMerkmale;
import org.example.kalkulationsprogramm.domain.ZeugnisTeil;
import org.example.kalkulationsprogramm.domain.ZeugnisZeile;
import org.example.kalkulationsprogramm.domain.ZeugnisZeilePosition.Wahl;
import org.example.kalkulationsprogramm.service.lieferantduplikat.DoppelZusammenfuehrung;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;

/** Doppelte Belege zusammenführen: Was jemand an Werkstoffzeugnissen von Hand gemacht hat, geht nicht verloren. */
class DoppelMitZeugnisTest extends DoppelteBelegeTestBasis {

    /** Muss vor den Belegen weg. */
    @AfterEach
    void raeumeZeugnisseAuf() {
        transaktion.executeWithoutResult(s -> List.of("ZeugnisZeilePosition", "ZeugnisZeile", "ZeugnisTeil",
                "ZeugnisAufteilung").forEach(t -> em.createQuery("DELETE FROM " + t).executeUpdate()));
    }

    @Test
    @DisplayName("Von Hand gewählte Position zeigt danach auf den bleibenden Beleg, sonst wäre die Zuordnung weg")
    void gewaehltePositionZiehtUm() {
        LieferantDokument bleibt = beleg(LieferantDokumentTyp.LIEFERSCHEIN, "LS-1", PDF, null, false);
        LieferantDokument doppel = beleg(LieferantDokumentTyp.LIEFERSCHEIN, "LS-1", LESE_A, null, false);
        LieferantDokument zeugnis = beleg(LieferantDokumentTyp.WERKSTOFFZEUGNIS, "Z-1", LESE_B, null, false);
        teileAuf(zeugnis, false, new Wahl(doppel, 1, 1, ZeugnisMerkmale.nurName("Flachstahl 50x5")));

        nummernDoppel().loesche(new TestingAuthenticationToken("max.mustermann", null));

        assertThat(dokumentRepository.findById(doppel.getId())).isEmpty();
        assertThat(em.createQuery("SELECT p.dokument.id FROM ZeugnisZeilePosition p", Long.class).getResultList())
                .containsExactly(bleibt.getId());
    }

    @Test
    @DisplayName("Das von Hand aufgeteilte Zeugnis bleibt, auch wenn das andere älter ist")
    void aufgeteiltesZeugnisBleibt() {
        LieferantDokument aelter = beleg(LieferantDokumentTyp.WERKSTOFFZEUGNIS, "Z-1", PDF, null, false);
        LieferantDokument aufgeteilt = beleg(LieferantDokumentTyp.WERKSTOFFZEUGNIS, "Z-1", LESE_A, null, false);
        teileAuf(aelter, false);
        teileAuf(aufgeteilt, true);

        nummernDoppel().loesche(new TestingAuthenticationToken("max.mustermann", null));

        assertThat(dokumentRepository.findAll()).extracting(LieferantDokument::getId)
                .containsExactly(aufgeteilt.getId());
        assertThat(zeugnisse.findAll()).extracting(ZeugnisAufteilung::getDokumentId)
                .containsExactly(aufgeteilt.getId());
    }

    @Test
    @DisplayName("Haben beide Zeugnisse eine Entscheidung von Hand, muss jemand selbst wählen")
    void zweiBearbeiteteZeugnisse() {
        LieferantDokument schein = beleg(LieferantDokumentTyp.LIEFERSCHEIN, "LS-1", PDF, null, false);
        LieferantDokument eins = beleg(LieferantDokumentTyp.WERKSTOFFZEUGNIS, "Z-1", LESE_A, null, false);
        LieferantDokument zwei = beleg(LieferantDokumentTyp.WERKSTOFFZEUGNIS, "Z-1", LESE_B, null, false);
        teileAuf(eins, true);
        teileAuf(zwei, false, new Wahl(schein, 1, 1, ZeugnisMerkmale.nurName("Flachstahl 50x5")));

        assertThat(entscheide(eins, zwei).vonHandPruefen()).isTrue();
    }

    private DoppelZusammenfuehrung.Entscheidung entscheide(LieferantDokument... belege) {
        return transaktion.execute(s -> zusammenfuehrung().entscheide(
                Stream.of(belege).map(this::lade).toList()));
    }

    private void teileAuf(LieferantDokument zeugnis, boolean vonHand, Wahl... gewaehlt) {
        transaktion.executeWithoutResult(s -> {
            ZeugnisAufteilung aufteilung = new ZeugnisAufteilung(lade(zeugnis));
            aufteilung.setVonHand(vonHand);
            em.persist(aufteilung);
            ZeugnisTeil teil = new ZeugnisTeil(aufteilung);
            teil.setNr(1);
            teil.setSeiten("1");
            teil.setBezeichnung("Flachstahl 50x5");
            em.persist(teil);
            ZeugnisZeile zeile = new ZeugnisZeile(teil, 1, ZeugnisMerkmale.nurName("Flachstahl 50x5"));
            if (gewaehlt.length > 0) {
                zeile.entscheide(List.of(gewaehlt), null, LocalDateTime.now());
            }
            em.persist(zeile);
        });
    }
}
