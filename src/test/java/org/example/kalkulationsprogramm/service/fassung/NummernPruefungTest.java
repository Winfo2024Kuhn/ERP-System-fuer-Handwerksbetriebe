package org.example.kalkulationsprogramm.service.fassung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.PositionsArt;
import org.example.kalkulationsprogramm.dto.GespeichertePosition;
import org.example.kalkulationsprogramm.repository.LieferantDokumentPositionRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.beleg.DoppelSuche;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** AB 1184 kommt noch einmal: Doppel oder neue Fassung? */
@ExtendWith(MockitoExtension.class)
class NummernPruefungTest {

    private static final LocalDate TAG = LocalDate.of(2026, 10, 1);

    @Mock
    LieferantGeschaeftsdokumentRepository geschaeftsdokumente;
    @Mock
    LieferantDokumentPositionRepository positionen;
    @Mock
    DoppelSuche doppel;
    @InjectMocks
    NummernPruefung pruefung;

    private static LieferantGeschaeftsdokument vorhanden(long id, LieferantDokumentTyp typ, String brutto) {
        LieferantDokument d = new LieferantDokument();
        d.setId(id);
        d.setTyp(typ);
        LieferantGeschaeftsdokument gd = new LieferantGeschaeftsdokument();
        gd.setId(id);
        gd.setDokument(d);
        gd.setDokumentDatum(TAG);
        gd.setBetragBrutto(new BigDecimal(brutto));
        d.setGeschaeftsdaten(gd);
        return gd;
    }

    private static FassungsVergleich.Stand neu(LieferantDokumentTyp typ, String brutto) {
        return new FassungsVergleich.Stand(typ, TAG, null, brutto == null ? null : new BigDecimal(brutto), null, null);
    }

    private void vergeben(LieferantGeschaeftsdokument... vorhandene) {
        when(geschaeftsdokumente.existsByLieferantIdAndDokumentNummer(7L, "1184")).thenReturn(true);
        when(geschaeftsdokumente.findByLieferantIdAndDokumentNummer(7L, "1184")).thenReturn(List.of(vorhandene));
    }

    @Test
    void geaenderteAbIstKeinDoppel() {
        vergeben(vorhanden(1, LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, "1190.00"));

        assertThat(pruefung.istVergeben(7L, "1184", neu(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, "1166.20"))).isFalse();
    }

    @Test
    void dieselbeAbNochmalBleibtEinDoppelAuchNachEinerAenderung() {
        vergeben(vorhanden(1, LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, "1190.00"),
                vorhanden(2, LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, "1166.20"));

        assertThat(pruefung.istVergeben(7L, "1184", neu(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, "1190.00"))).isTrue();
        assertThat(pruefung.istVergeben(7L, "1184", neu(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, "1166.20"))).isTrue();
        assertThat(pruefung.istVergeben(7L, "1184", neu(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, "999.00"))).isFalse();
    }

    @Test
    void rechnungUndGutschriftBleibenStreng() {
        vergeben(vorhanden(1, LieferantDokumentTyp.RECHNUNG, "1190.00"),
                vorhanden(2, LieferantDokumentTyp.GUTSCHRIFT, "-200.00"));

        assertThat(pruefung.istVergeben(7L, "1184", neu(LieferantDokumentTyp.RECHNUNG, "1166.20"))).isTrue();
        assertThat(pruefung.istVergeben(7L, "1184", neu(LieferantDokumentTyp.GUTSCHRIFT, "-300.00"))).isTrue();
        assertThat(pruefung.istVergeben(7L, "1184", neu(null, "1166.20"))).isTrue();
    }

    @Test
    void artikelDesVorhandenenBelegsKommenAusDenGespeichertenPositionen() {
        vergeben(vorhanden(1, LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, "1190.00"));
        when(positionen.findeFuerVergleich(List.of(1L))).thenReturn(List.of(new GespeichertePosition(9L, 1L,
                PositionsArt.WARE, null, "Quadratrohr verzinkt 40x40x3", BigDecimal.TEN, "m", null, null, null)));
        var getauscht = new FassungsVergleich.Stand(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, TAG, null,
                new BigDecimal("1190.00"), null, List.of(new GespeichertePosition(null, null, PositionsArt.WARE, null,
                        "Rundstahl blank gezogen 20mm", BigDecimal.TEN, "m", null, null, null).alsAusgelesen()));

        assertThat(pruefung.istVergeben(7L, "1184", getauscht)).isFalse();
    }

    @Test
    void ohneNummerOderOhneTrefferIstNichtsVergeben() {
        lenient().when(geschaeftsdokumente.existsByLieferantIdAndDokumentNummer(any(), any())).thenReturn(false);

        assertThat(pruefung.istVergeben(7L, " ", neu(LieferantDokumentTyp.RECHNUNG, "1"))).isFalse();
        assertThat(pruefung.istVergeben(7L, null, neu(LieferantDokumentTyp.RECHNUNG, "1"))).isFalse();
        assertThat(pruefung.istVergeben(7L, "1184", neu(LieferantDokumentTyp.RECHNUNG, "1"))).isFalse();
        verify(geschaeftsdokumente, never()).findByLieferantIdAndDokumentNummer(any(), any());
    }
}
