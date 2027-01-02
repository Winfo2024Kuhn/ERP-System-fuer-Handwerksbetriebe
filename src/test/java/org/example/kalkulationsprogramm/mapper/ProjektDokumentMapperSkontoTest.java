package org.example.kalkulationsprogramm.mapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.KundenabzugArt;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.Projekt.ProjektDokumentResponseDto;
import org.example.kalkulationsprogramm.service.DateiSpeicherService;
import org.junit.jupiter.api.Test;

/** Skonto und Zahlung in der Antwort der offenen Posten. */
class ProjektDokumentMapperSkontoTest {

    private final ProjektDokumentMapper mapper = new ProjektDokumentMapper(mock(DateiSpeicherService.class),
            mock(ProduktkategorieMapper.class));

    private static ProjektGeschaeftsdokument rechnung(LocalDate datum) {
        ProjektGeschaeftsdokument rechnung = new ProjektGeschaeftsdokument();
        rechnung.setId(7L);
        rechnung.setDokumentid("RE-1");
        rechnung.setGeschaeftsdokumentart("Rechnung");
        rechnung.setGespeicherterDateiname("rechnung.pdf");
        rechnung.setRechnungsdatum(datum);
        rechnung.setBruttoBetrag(new BigDecimal("1190.00"));
        return rechnung;
    }

    private ProjektDokumentResponseDto mitSkonto(LocalDate datum) {
        ProjektGeschaeftsdokument rechnung = rechnung(datum);
        rechnung.setGutgeschrieben(new BigDecimal("190.00"));
        rechnung.setSkontoProzent(new BigDecimal("2.00"));
        rechnung.setSkontoTage(10);
        return mapper.toDto(rechnung);
    }

    @Test
    void skontoRechnetMitDemOffenenBetragAuchNachDerFrist() {
        LocalDate heute = LocalDate.now();
        ProjektDokumentResponseDto letzterTag = mitSkonto(heute.minusDays(10));
        ProjektDokumentResponseDto zuSpaet = mitSkonto(heute.minusDays(11));

        assertThat(letzterTag.getSkontoFrist()).isEqualTo(heute);
        assertThat(letzterTag.isSkontoAbgelaufen()).isFalse();
        assertThat(zuSpaet.isSkontoAbgelaufen()).isTrue();
        assertThat(letzterTag.getBetragMitSkonto()).isEqualByComparingTo("980.00");
        assertThat(zuSpaet.getBetragMitSkonto()).isEqualByComparingTo("980.00");
        assertThat(letzterTag.getSkontoProzent()).isEqualByComparingTo("2");
        assertThat(letzterTag.getSkontoTage()).isEqualTo(10);
    }

    @Test
    void ohneSkontoUndZahlungBleibtAllesLeer() {
        ProjektGeschaeftsdokument altbestand = rechnung(LocalDate.of(2026, 1, 5));
        altbestand.setBezahlt(true);

        ProjektDokumentResponseDto dto = mapper.toDto(altbestand);

        assertThat(dto.isSkontoAbgelaufen()).isFalse();
        assertThat(dto).hasFieldOrPropertyWithValue("bezahlt", true).extracting("skontoProzent", "skontoTage",
                "skontoFrist", "betragMitSkonto", "bezahltAm", "gezahltBrutto", "abzugBrutto", "abzugNetto",
                "abzugSteuer", "abzugArt").containsOnlyNulls();
    }

    @Test
    void zahlungMitAbzug() {
        ProjektGeschaeftsdokument rechnung = rechnung(LocalDate.of(2026, 1, 5));
        rechnung.setBezahltAm(LocalDate.of(2026, 1, 9));
        rechnung.setGezahltBrutto(new BigDecimal("1166.20"));
        rechnung.setAbzugBrutto(new BigDecimal("23.80"));
        rechnung.setAbzugNetto(new BigDecimal("20.00"));
        rechnung.setAbzugSteuer(new BigDecimal("3.80"));
        rechnung.setAbzugArt(KundenabzugArt.SKONTO);

        ProjektDokumentResponseDto dto = mapper.toDto(rechnung);

        assertThat(dto.getBezahltAm()).isEqualTo(LocalDate.of(2026, 1, 9));
        assertThat(dto.getGezahltBrutto()).isEqualByComparingTo("1166.20");
        assertThat(dto.getAbzugBrutto()).isEqualByComparingTo("23.80");
        assertThat(dto.getAbzugNetto()).isEqualByComparingTo("20");
        assertThat(dto.getAbzugSteuer()).isEqualByComparingTo("3.80");
        assertThat(dto.getAbzugArt()).isEqualTo(KundenabzugArt.SKONTO);
    }
}
