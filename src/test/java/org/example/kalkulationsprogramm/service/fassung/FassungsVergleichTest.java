package org.example.kalkulationsprogramm.service.fassung;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.example.kalkulationsprogramm.domain.AusgelesenePosition;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.PositionsArt;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class FassungsVergleichTest {

    private static final LocalDate TAG = LocalDate.of(2026, 10, 1);
    private static final LocalDate TERMIN = LocalDate.of(2026, 10, 15);

    private static AusgelesenePosition ware(String bezeichnung, String menge) {
        return new AusgelesenePosition(PositionsArt.WARE, null, bezeichnung, new BigDecimal(menge), "m", null, null, null);
    }

    private static final List<AusgelesenePosition> ARTIKEL = List.of(ware("Flachstahl S235JR 50x5", "12"),
            ware("Quadratrohr verzinkt 40x40x3", "6"));

    private static FassungsVergleich.Stand stand(LieferantDokumentTyp typ, String brutto,
            List<AusgelesenePosition> positionen) {
        return new FassungsVergleich.Stand(typ, TAG, null, brutto == null ? null : new BigDecimal(brutto), TERMIN,
                positionen);
    }

    private static FassungsVergleich.Stand ab(String brutto, List<AusgelesenePosition> positionen) {
        return stand(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, brutto, positionen);
    }

    @Test
    void rabattIstEineNeueFassung() {
        assertThat(FassungsVergleich.istAndereFassung(ab("1166.20", ARTIKEL), ab("1190.00", ARTIKEL))).isTrue();
    }

    @Test
    void verschobenerTerminOderAnderesDatumIstEineNeueFassung() {
        var alt = ab("1190.00", ARTIKEL);
        var termin = new FassungsVergleich.Stand(alt.typ(), TAG, null, alt.brutto(), TERMIN.plusDays(7), ARTIKEL);
        var datum = new FassungsVergleich.Stand(alt.typ(), TAG.plusDays(1), null, alt.brutto(), TERMIN, ARTIKEL);

        assertThat(FassungsVergleich.istAndereFassung(termin, alt)).isTrue();
        assertThat(FassungsVergleich.istAndereFassung(datum, alt)).isTrue();
    }

    @Test
    void ohneBetraegeZaehlenZusaetzlicherArtikelUndGeaenderteMenge() {
        var mehr = List.of(ARTIKEL.get(0), ARTIKEL.get(1), ware("Winkelstahl gleichschenklig 60x60x6", "3"));
        var andereMenge = List.of(ware("Flachstahl S235JR 50x5", "18"), ARTIKEL.get(1));

        assertThat(FassungsVergleich.istAndereFassung(ab(null, mehr), ab(null, ARTIKEL))).isTrue();
        assertThat(FassungsVergleich.istAndereFassung(ab(null, andereMenge), ab(null, ARTIKEL))).isTrue();
    }

    @Test
    void getauschterArtikelZumGleichenPreisIstEineNeueFassung() {
        var getauscht = List.of(ARTIKEL.get(0), ware("Rundstahl blank gezogen 20mm", "6"));

        assertThat(FassungsVergleich.istAndereFassung(ab("1190.00", getauscht), ab("1190.00", ARTIKEL))).isTrue();
    }

    @Test
    void leichtAndersAusgeleseneKopieIstKeineNeueFassung() {
        // Gleicher Betrag: Eine zerrissene Zeile oder falsch gelesene Menge ist dann ein Lesefehler.
        var kopie = List.of(ware("Flachstahl S235 JR 50x5", "12"), ware("Quadratrohr verzinkt 40x40x3", "60"),
                ware("Seite 2 von 2", "1"));

        assertThat(FassungsVergleich.istAndereFassung(ab("1190.00", kopie), ab("1190.00", ARTIKEL))).isFalse();
        assertThat(FassungsVergleich.istAndereFassung(ab("1190.0", ARTIKEL), ab("1190.00", ARTIKEL))).isFalse();
    }

    @Test
    void fehlenderWertIstKeinUnterschied() {
        var leer = new FassungsVergleich.Stand(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, null, null, null, null, null);

        assertThat(FassungsVergleich.istAndereFassung(leer, ab("1190.00", ARTIKEL))).isFalse();
        assertThat(FassungsVergleich.istAndereFassung(ab("1190.00", ARTIKEL), leer)).isFalse();
    }

    @ParameterizedTest
    @EnumSource(value = LieferantDokumentTyp.class, names = { "ANGEBOT", "AUFTRAGSBESTAETIGUNG" },
            mode = EnumSource.Mode.EXCLUDE)
    void nurAngebotUndAuftragsbestaetigungHabenFassungen(LieferantDokumentTyp typ) {
        assertThat(FassungsVergleich.istAndereFassung(stand(typ, "1", null), stand(typ, "2", null))).isFalse();
    }

    @Test
    void andereArtIstKeineFassung() {
        assertThat(FassungsVergleich.istAndereFassung(ab("1", null), stand(LieferantDokumentTyp.ANGEBOT, "2", null)))
                .isFalse();
        assertThat(FassungsVergleich.istAndereFassung(stand(null, "1", null), ab("2", null))).isFalse();
    }
}
