package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.example.kalkulationsprogramm.domain.BwaDokumentArt;
import org.example.kalkulationsprogramm.domain.BwaHerkunft;
import org.example.kalkulationsprogramm.domain.BwaLeseQuelle;
import org.example.kalkulationsprogramm.domain.BwaTyp;
import org.example.kalkulationsprogramm.domain.BwaUpload;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.PageRequest;

/** Abfragen fürs BWA-Ergebnis: Abgleich in der Erfolgsanalyse und einmaliges Nachlesen (V462). */
@DataJpaTest
class BwaUploadErgebnisAbfrageTest {

    @Autowired private BwaUploadRepository uploads;

    @Test
    void neuesteAuswertungMitErgebnis_hoechsterMonatJahreswerteAlsDezember() {
        BwaUpload mai = speichere(2026, 5, BwaDokumentArt.AUSWERTUNG, "100.00");
        speichere(2026, 11, BwaDokumentArt.AUSWERTUNG, null);
        speichere(2026, 12, BwaDokumentArt.SUMMEN_SALDEN, "999.00");
        speichere(2025, 12, BwaDokumentArt.AUSWERTUNG, "555.00");
        BwaUpload nov = speichere(2026, 10, BwaDokumentArt.AUSWERTUNG, "91463.19");

        List<BwaUpload> treffer = uploads.findNeuesteAuswertungMitErgebnis(2026, PageRequest.of(0, 1));
        assertThat(treffer).extracting(BwaUpload::getId).containsExactly(nov.getId());

        BwaUpload jahr = speichere(2026, null, BwaDokumentArt.AUSWERTUNG, "120000.00");
        assertThat(uploads.findNeuesteAuswertungMitErgebnis(2026, PageRequest.of(0, 1)))
                .extracting(BwaUpload::getId).containsExactly(jahr.getId());
        assertThat(uploads.findNeuesteAuswertungMitErgebnis(2024, PageRequest.of(0, 1))).isEmpty();
        assertThat(mai.getId()).isNotNull();
    }

    @Test
    void nachlesen_findetGeleseneAuswertungenOhneAnalyseDatumAberKeineSummenSaldenOderHandBwa() {
        BwaUpload auswertung = speichere(2026, 10, BwaDokumentArt.AUSWERTUNG, null);
        auswertung.setLeseQuelle(BwaLeseQuelle.LOKAL);
        BwaUpload susaGelesen = speichere(2026, 10, BwaDokumentArt.SUMMEN_SALDEN, null);
        susaGelesen.setLeseQuelle(BwaLeseQuelle.LOKAL);
        BwaUpload neu = speichere(2026, 9, BwaDokumentArt.UNBEKANNT, null);
        BwaUpload hand = speichere(2026, 8, BwaDokumentArt.AUSWERTUNG, null);
        hand.setHerkunft(BwaHerkunft.HAND);
        BwaUpload schonVersucht = speichere(2026, 7, BwaDokumentArt.AUSWERTUNG, null);
        schonVersucht.setAnalyseDatum(LocalDateTime.now());
        uploads.saveAllAndFlush(List.of(auswertung, susaGelesen, hand, schonVersucht));

        assertThat(uploads.findIdsZumNachlesen(PageRequest.of(0, 10)))
                .containsExactly(auswertung.getId(), neu.getId());
    }

    private BwaUpload speichere(int jahr, Integer monat, BwaDokumentArt art, String ergebnis) {
        BwaUpload b = new BwaUpload();
        b.setJahr(jahr);
        b.setMonat(monat);
        b.setTyp(BwaTyp.MONATLICH);
        b.setHerkunft(BwaHerkunft.HOCHGELADEN);
        b.setDokumentArt(art);
        b.setUploadDatum(LocalDateTime.now());
        b.setErgebnisVorSteuernKumuliert(ergebnis == null ? null : new BigDecimal(ergebnis));
        return uploads.saveAndFlush(b);
    }
}
