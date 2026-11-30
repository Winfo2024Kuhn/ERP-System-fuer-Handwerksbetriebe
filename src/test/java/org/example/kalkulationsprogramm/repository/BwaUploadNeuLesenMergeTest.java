package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.BwaDokumentArt;
import org.example.kalkulationsprogramm.domain.BwaHerkunft;
import org.example.kalkulationsprogramm.domain.BwaKostengruppe;
import org.example.kalkulationsprogramm.domain.BwaLeseQuelle;
import org.example.kalkulationsprogramm.domain.BwaPosition;
import org.example.kalkulationsprogramm.domain.BwaTyp;
import org.example.kalkulationsprogramm.domain.BwaUpload;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * „Neu lesen“ ändert die BWA außerhalb einer Transaktion (das Lesen kann wegen der KI dauern) und
 * speichert sie danach per merge ({@code BwaHochladenService.neuLesen}). Hier echt gegen die
 * Datenbank: Die alte gelesene Zeile muss verschwinden (orphanRemoval), die Handzeile bleiben, die
 * neue Zeile dazukommen.
 */
@DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class BwaUploadNeuLesenMergeTest {

    @Autowired private BwaUploadRepository uploads;
    @Autowired private BwaPositionRepository positionen;

    @AfterEach
    void aufraeumen() {
        uploads.deleteAll();
    }

    @Test
    void getrenntGeaenderteZeilenWerdenBeimSpeichernUebernommen() {
        BwaUpload neu = new BwaUpload();
        neu.setJahr(2026);
        neu.setMonat(9);
        neu.setTyp(BwaTyp.MONATLICH);
        neu.setHerkunft(BwaHerkunft.HOCHGELADEN);
        neu.setDokumentArt(BwaDokumentArt.SUMMEN_SALDEN);
        neu.setUploadDatum(LocalDateTime.now());
        neu.getPositionen().add(zeile(neu, "4210", "Miete alt", BwaLeseQuelle.LOKAL));
        neu.getPositionen().add(zeile(neu, "4500", "Fahrzeug von Hand", BwaLeseQuelle.HAND));
        Long id = uploads.save(neu).getId();

        // Wie neuLesen: laden (eigene Transaktion), getrennt ändern, danach speichern.
        BwaUpload getrennt = uploads.findMitPositionen(id).orElseThrow();
        getrennt.getPositionen().removeIf(p -> p.getQuelle() != BwaLeseQuelle.HAND && !p.isManuellGeaendert());
        getrennt.getPositionen().add(zeile(getrennt, "4211", "Miete neu", BwaLeseQuelle.LOKAL));
        uploads.save(getrennt);

        BwaUpload gespeichert = uploads.findMitPositionen(id).orElseThrow();
        assertThat(gespeichert.getPositionen()).extracting(BwaPosition::getKontonummer)
                .containsExactlyInAnyOrder("4500", "4211");
        assertThat(positionen.count()).isEqualTo(2);
    }

    private static BwaPosition zeile(BwaUpload bwa, String konto, String bezeichnung, BwaLeseQuelle quelle) {
        BwaPosition p = new BwaPosition();
        p.setBwaUpload(bwa);
        p.setKontonummer(konto);
        p.setBezeichnung(bezeichnung);
        p.setBetragMonat(new BigDecimal("1000.00"));
        p.setKostengruppe(BwaKostengruppe.values()[0]);
        p.setQuelle(quelle);
        p.setManuellGeaendert(false);
        return p;
    }
}
