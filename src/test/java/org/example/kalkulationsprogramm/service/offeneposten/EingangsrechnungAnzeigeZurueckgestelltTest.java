package org.example.kalkulationsprogramm.service.offeneposten;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.offeneposten.ZurueckgestelltDto;
import org.example.kalkulationsprogramm.service.lieferantbankverbindung.BankverbindungenJeLieferant;
import org.example.kalkulationsprogramm.service.wareneingang.RechnungsRueckstellung;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class EingangsrechnungAnzeigeZurueckgestelltTest {

    private final RechnungsRueckstellung rueckstellung = mock(RechnungsRueckstellung.class);
    private final EingangsrechnungAnzeige anzeige = new EingangsrechnungAnzeige(
            mock(BankverbindungenJeLieferant.class), rueckstellung, Clock.systemDefaultZone());

    @Test
    @DisplayName("Der Grund steht in der Zeile, auch solange die Rechnung noch nicht genehmigt ist")
    void grundInDerZeile() {
        var grund = new ZurueckgestelltDto(ZurueckgestelltDto.Grund.WARE_FEHLT,
                "2 Stk Rohr 60,3 fehlen (Lieferschein 4711).", 5L);
        when(rueckstellung.fuer(any())).thenReturn(Map.of(1L, grund, 2L, grund));

        var zeilen = anzeige.liste(List.of(rechnung(1, true), rechnung(2, false), rechnung(3, true)), true);

        assertThat(zeilen).extracting(z -> z.zurueckgestellt).containsExactly(grund, grund, null);
        assertThat(zeilen).extracting(z -> z.ueberweisungSperrgrund).containsExactly(
                UeberweisungsPruefung.ZURUECKGESTELLT, UeberweisungsPruefung.NICHT_GENEHMIGT,
                UeberweisungsPruefung.KEINE_VERBINDUNG);
        verify(rueckstellung, times(1)).fuer(any());
    }

    private static LieferantGeschaeftsdokument rechnung(long id, boolean genehmigt) {
        var dokument = new LieferantDokument();
        dokument.setId(id);
        dokument.setTyp(LieferantDokumentTyp.RECHNUNG);
        var gd = new LieferantGeschaeftsdokument();
        gd.setId(id);
        gd.setDokument(dokument);
        gd.setGenehmigt(genehmigt);
        gd.setBetragBrutto(new BigDecimal("100.00"));
        return gd;
    }
}
