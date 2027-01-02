package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;

import java.math.BigDecimal;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto;
import org.junit.jupiter.api.Test;

/** Was ein Mensch am Beleg geprüft oder korrigiert hat, gilt auch am Lieferanten-Dokument als von Hand geprüft. */
class BelegKettenGeprueftTest extends BelegKettenTestBasis {

    @Test
    void geprueftesAusDemPruefFensterGiltAlsVonHandGeprueft() {
        Long lieferant = lieferant("Muster GmbH");
        Long belegId = rechnungsBeleg(b -> b.setLieferant(lieferantenRepository.findById(lieferant).orElseThrow()));

        aendern(belegId, r -> r.setBetragBrutto(new BigDecimal("191.00")));

        assertThat(datenZu(belegId).getBetragBrutto()).isEqualByComparingTo("191.00");
        assertThat(datenZu(belegId).istVonHandGeprueft()).isTrue();
    }

    @Test
    void nurAusgelesenIstNichtGeprueft_eineKorrekturSchon() {
        Long belegId = gelesenerLieferschein();
        assertThat(datenZu(belegId).istVonHandGeprueft()).isFalse();

        speichern(belegId, r -> r.setNotiz("Eilig"));
        assertThat(datenZu(belegId).istVonHandGeprueft()).isFalse();

        speichern(belegId, r -> r.setBelegNummer("LS-191"));
        assertThat(datenZu(belegId).getDokumentNummer()).isEqualTo("LS-191");
        assertThat(datenZu(belegId).istVonHandGeprueft()).isTrue();
    }

    @Test
    void ohneAenderungAlsGeprueftGespeichert_giltAuchAmDokument() {
        Long belegId = gelesenerLieferschein();

        aendern(belegId, r -> { });

        assertThat(datenZu(belegId).istVonHandGeprueft()).isTrue();
    }

    private Long gelesenerLieferschein() {
        Long belegId = beleg(lieferant("Muster GmbH"));
        LieferantDokumentDto.AnalyzeResponse gelesen = kiRechnung();
        gelesen.setDokumentTyp(LieferantDokumentTyp.LIEFERSCHEIN);
        gelesen.setDokumentNummer("LS-119");
        doReturn(gelesen).when(vorschauSpy).analyzeFile(any(), anyString());
        belegKiAnalyseService.analysiereBelegAsync(belegId);
        return belegId;
    }
}
