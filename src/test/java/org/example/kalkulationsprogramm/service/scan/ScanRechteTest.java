package org.example.kalkulationsprogramm.service.scan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.ANGEBOT;
import static org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.BELEG;
import static org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.LIEFERSCHEIN;
import static org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.RECHNUNG;

import java.util.List;
import java.util.Set;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class ScanRechteTest {

    @Test
    void ohneArtDarfNiemandScannen() {
        ScanRechte rechte = rechte();
        assertThat(rechte.darfScannen()).isFalse();
        assertThat(rechte.arten()).isEmpty();
        assertThat(rechte.einzigeArt()).isNull();
    }

    @Test
    void nurDieArtenDerAbteilung() {
        ScanRechte rechte = rechte(LIEFERSCHEIN, ANGEBOT);
        assertThat(rechte.darfScannen()).isTrue();
        assertThat(rechte.darf(LIEFERSCHEIN)).isTrue();
        assertThat(rechte.darf(RECHNUNG)).isFalse();
        assertThat(rechte.darfAlles()).isFalse();
        assertThat(rechte.arten()).extracting(ScanArt::typ).containsExactly(LIEFERSCHEIN, ANGEBOT);
        assertThat(rechte.einzigeArt()).isNull();
    }

    @Test
    void genauEineArtSteht_wennDieKiNichtsLiest() {
        assertThat(rechte(LIEFERSCHEIN).einzigeArt()).isEqualTo(LIEFERSCHEIN);
        assertThat(rechte(BELEG).einzigeArt()).isNull();
    }

    @ParameterizedTest
    @EnumSource(LieferantDokumentTyp.class)
    void belegRechtDecktAlleArtenAb(LieferantDokumentTyp typ) {
        ScanRechte rechte = rechte(BELEG);
        assertThat(rechte.darf(typ)).isTrue();
        assertThat(rechte.arten()).extracting(ScanArt::typ).contains(typ);
    }

    @Test
    void betraegeNurMitBelegSehen() {
        assertThat(ScanRechte.aus(antwort(List.of(LIEFERSCHEIN, RECHNUNG), List.of(LIEFERSCHEIN))).betraegeSehen())
                .isFalse();
        assertThat(ScanRechte.aus(antwort(List.of(BELEG), List.of(LIEFERSCHEIN))).betraegeSehen()).isTrue();
        assertThat(ScanRechte.aus(antwort(List.of(LIEFERSCHEIN), List.of(BELEG))).betraegeSehen()).isFalse();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "RECHNUNG | Das ist eine Rechnung. Rechnungen darfst du nicht scannen. Wende dich an deinen Administrator.",
            "LIEFERSCHEIN | Das ist ein Lieferschein. Lieferscheine darfst du nicht scannen. Wende dich an deinen Administrator.",
            "AUFTRAGSBESTAETIGUNG | Das ist eine Auftragsbestätigung. Auftragsbestätigungen darfst du nicht scannen. Wende dich an deinen Administrator.",
            "ANGEBOT | Das ist ein Angebot. Angebote darfst du nicht scannen. Wende dich an deinen Administrator.",
            "BELEG | Das ist ein Kassenbon. Kassenbons darfst du nicht scannen. Wende dich an deinen Administrator."})
    void meldungIstJeArtEinRichtigerSatz(LieferantDokumentTyp typ, String erwartet) {
        assertThat(ScanArt.von(typ).nichtErlaubt()).isEqualTo(erwartet);
    }

    @ParameterizedTest
    @EnumSource(LieferantDokumentTyp.class)
    void jedeArtHatEinenNamen(LieferantDokumentTyp typ) {
        assertThat(ScanArt.von(typ).anzeigename()).isNotBlank();
    }

    @Test
    void unbekannteArtHatKeinen() {
        assertThat(ScanArt.von(null)).isNull();
        assertThat(ScanArt.von(BELEG).anzeigename()).isEqualTo("Kassenbon oder Beleg");
    }

    static ScanRechte rechte(LieferantDokumentTyp... typen) {
        return new ScanRechte(Set.of(typen), false);
    }

    private static LieferantDokumentDto.BerechtigungenResponse antwort(List<LieferantDokumentTyp> sehen,
                                                                       List<LieferantDokumentTyp> scannen) {
        return LieferantDokumentDto.BerechtigungenResponse.builder().sichtbareTypen(sehen).scanbarTypen(scannen).build();
    }
}
