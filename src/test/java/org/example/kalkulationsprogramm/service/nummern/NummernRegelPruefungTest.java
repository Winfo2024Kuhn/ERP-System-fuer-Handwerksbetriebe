package org.example.kalkulationsprogramm.service.nummern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.NummernBereich;
import org.example.kalkulationsprogramm.domain.NummernFormat;
import org.example.kalkulationsprogramm.domain.NummernZaehlbereich;
import org.example.kalkulationsprogramm.domain.NummernZeitraum;
import org.example.kalkulationsprogramm.dto.Nummern.DokumentPraefixDto;
import org.example.kalkulationsprogramm.dto.Nummern.NummernRegelDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class NummernRegelPruefungTest {

    private static NummernRegelWerte pruefe(NummernBereich bereich, NummernRegelDto dto) {
        return NummernRegelPruefung.pruefe(NummernRegelWerte.auslieferung(bereich), dto);
    }

    private static NummernRegelDto auftrag(String muster, String zaehltNeu, String zaehltJe) {
        return regel("AUFTRAG", "MUSTER", muster, "", "", zaehltNeu, zaehltJe, 1, List.of());
    }

    static NummernRegelDto regel(String bereich, String format, String muster, String praefix, String suffix,
            String zaehltNeu, String zaehltJe, Integer ersteZahl, List<DokumentPraefixDto> praefixe) {
        return new NummernRegelDto(bereich, format, muster, praefix, suffix, zaehltNeu, zaehltJe, ersteZahl, null, false,
                praefixe, 0L);
    }

    @ParameterizedTest
    @CsvSource({ "{JJJJ}-{NR},JAHR,BETRIEB", "{JJ}{MM}{NR:4},MONAT,BETRIEB", "{NR},NIE,BETRIEB", "{KN}-{NR},NIE,KUNDE",
            "{JJJJ}-{KN}-{NR},JAHR,KUNDE", "{KN}/{NR},NIE,BETRIEB", "{JJJJ}/{MM}/{KJ:3}{NR:2},JAHR,KUNDE",
            "{JJJJ}/{MM}/{NR},JAHR,BETRIEB" })
    void nimmtErlaubteZusammenstellungenAn(String muster, String zaehltNeu, String zaehltJe) {
        assertThatCode(() -> pruefe(NummernBereich.AUFTRAG, auftrag(muster, zaehltNeu, zaehltJe))).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @CsvSource({ "{NR},JAHR,BETRIEB,Jahr", "{MM}-{NR},JAHR,BETRIEB,Jahr", "{JJJJ}-{NR},MONAT,BETRIEB,Monat",
            "{MM}-{NR},MONAT,BETRIEB,Jahr", "{JJJJ}-{NR},JAHR,KUNDE,Kunde", "{KJ}-{NR},JAHR,KUNDE,Jahr",
            "{JJJJ}-{KJ}-{NR},JAHR,BETRIEB,Kunde im Jahr", "{JJJJ}-{KJ}-{NR},NIE,KUNDE,Kunde im Jahr",
            "{JJJJ}-{MM}-{KJ}-{NR},MONAT,KUNDE,Kunde im Jahr", "{JJJJ}-{NR},QUARTAL,BETRIEB,zählt neu",
            "{JJJJ}-{NR},JAHR,FILIALE,zählt je" })
    void lehntNichtEindeutigeZaehlungAb(String muster, String zaehltNeu, String zaehltJe, String stichwort) {
        assertThatThrownBy(() -> pruefe(NummernBereich.AUFTRAG, auftrag(muster, zaehltNeu, zaehltJe)))
                .isInstanceOf(UngueltigeEingabeException.class).hasMessageContaining(stichwort);
    }

    @ParameterizedTest
    @ValueSource(strings = { "RE ", "RE;", "=RE", "-RE", "/RE", ".RE", "_RE", "ABCDEFGHIJK", "{NR}", "<i>", "RE'" })
    void lehntUngueltigesPraefixAb(String praefix) {
        assertThatThrownBy(() -> pruefe(NummernBereich.AUFTRAG,
                regel("AUFTRAG", "MUSTER", "{JJJJ}-{NR}", praefix, "", "JAHR", "BETRIEB", 1, List.of())))
                .isInstanceOf(UngueltigeEingabeException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = { "-{NR}", "/{NR}", ".{NR}", "_{NR}" })
    void ohnePraefixBeginntDasMusterNieMitTrennzeichen(String muster) {
        assertThatThrownBy(() -> pruefe(NummernBereich.AUFTRAG, auftrag(muster, "NIE", "BETRIEB")))
                .isInstanceOf(UngueltigeEingabeException.class).hasMessageContaining("Buchstaben");
        assertThatCode(() -> pruefe(NummernBereich.AUFTRAG,
                regel("AUFTRAG", "MUSTER", muster, "A", "-BS", "NIE", "BETRIEB", 1, List.of()))).doesNotThrowAnyException();
    }

    @Test
    void einLeeresDokumentPraefixVerlangtEinMusterMitErlaubtemAnfang() {
        NummernRegelDto dto = regel("DOKUMENT", "MUSTER", "-{JJJJ}-{NR}", "", "", "JAHR", "BETRIEB", 1,
                List.of(new DokumentPraefixDto("RECHNUNG", null, "")));
        assertThatThrownBy(() -> pruefe(NummernBereich.DOKUMENT, dto)).isInstanceOf(UngueltigeEingabeException.class);
    }

    @ParameterizedTest
    @ValueSource(ints = { -1, 2 })
    void ersteZahlIstNullOderEins(int ersteZahl) {
        assertThatThrownBy(() -> pruefe(NummernBereich.AUFTRAG,
                regel("AUFTRAG", "MUSTER", "{NR}", "", "", "NIE", "BETRIEB", ersteZahl, List.of())))
                .isInstanceOf(UngueltigeEingabeException.class);
    }

    @Test
    void fehlendeErsteZahlHeisstEins() {
        assertThat(pruefe(NummernBereich.AUFTRAG,
                regel("AUFTRAG", "MUSTER", "{NR}", null, null, "NIE", "BETRIEB", null, null)).ersteZahl()).isEqualTo(1);
    }

    @Test
    void dokumenteHabenImmerEinMuster() {
        assertThatThrownBy(() -> pruefe(NummernBereich.DOKUMENT,
                regel("DOKUMENT", "STANDARD", "{NR}", "", "", "NIE", "BETRIEB", 1, List.of())))
                .isInstanceOf(UngueltigeEingabeException.class);
    }

    @Test
    void standardWechseltNurDasFormatUndMerktSichDasMuster() {
        NummernRegelWerte bisher = pruefe(NummernBereich.AUFTRAG, auftrag("{JJJJ}-{NR}", "JAHR", "BETRIEB"));
        NummernRegelWerte neu = NummernRegelPruefung.pruefe(bisher,
                regel("AUFTRAG", "STANDARD", "kaputt", "", "", null, null, null, null));
        assertThat(neu.format()).isEqualTo(NummernFormat.STANDARD);
        assertThat(neu.muster()).isEqualTo("{JJJJ}-{NR}");
    }

    @Test
    void dokumentPraefixeWerdenUebernommenFehlendeBleiben() {
        NummernRegelWerte werte = pruefe(NummernBereich.DOKUMENT, regel("DOKUMENT", "MUSTER", "{JJJJ}-{NR}", "", "", "JAHR",
                "BETRIEB", 1, List.of(new DokumentPraefixDto("RECHNUNG", "egal", "R-"),
                        new DokumentPraefixDto("ANGEBOT", null, null))));
        assertThat(werte.praefix(AusgangsGeschaeftsDokumentTyp.RECHNUNG)).isEqualTo("R-");
        assertThat(werte.praefix(AusgangsGeschaeftsDokumentTyp.ANGEBOT)).isEmpty();
        assertThat(werte.praefix(AusgangsGeschaeftsDokumentTyp.STORNO)).isEqualTo("ST-");
    }

    @ParameterizedTest
    @ValueSource(strings = { "ERSTE_MAHNUNG", "QUATSCH", "" })
    void unbekannterDokumentTypWirdAbgelehnt(String typ) {
        assertThatThrownBy(() -> pruefe(NummernBereich.DOKUMENT, regel("DOKUMENT", "MUSTER", "{JJJJ}-{NR}", "", "", "JAHR",
                "BETRIEB", 1, List.of(new DokumentPraefixDto(typ, null, "X-")))))
                .isInstanceOf(UngueltigeEingabeException.class);
    }

    @Test
    void uebernahmeGibtEsNurBeiDokumenten() {
        NummernRegelDto dto = new NummernRegelDto("AUFTRAG", "MUSTER", "{NR}", "", "", "NIE", "BETRIEB", 1, null, true, null, 0L);
        assertThat(pruefe(NummernBereich.AUFTRAG, dto).folgedokumenteUebernehmen()).isFalse();
        assertThat(pruefe(NummernBereich.DOKUMENT, dto).folgedokumenteUebernehmen()).isTrue();
    }

    @Test
    void fertigeNummerDarfHoechstens60ZeichenHaben() {
        assertThatThrownBy(() -> pruefe(NummernBereich.AUFTRAG, regel("AUFTRAG", "MUSTER",
                "{JJJJ}ABCDEFGHIJKLMNOPQRSTU{NR:9}{KJ:9}", "ABCDEFGHIJ", "ABCDEFGHIJ", "JAHR", "KUNDE", 1, null)))
                .isInstanceOf(UngueltigeEingabeException.class).hasMessageContaining("60");
    }

    @Test
    void auslieferungEntsprichtDemBisherigenVerhalten() {
        NummernRegelWerte dokument = NummernRegelWerte.auslieferung(NummernBereich.DOKUMENT);
        assertThat(dokument.muster()).isEqualTo("{JJJJ}/{MM}/{NR:5}");
        assertThat(dokument.zaehltNeu()).isEqualTo(NummernZeitraum.MONAT);
        assertThat(dokument.zaehltJe()).isEqualTo(NummernZaehlbereich.BETRIEB);
        assertThat(dokument.folgedokumenteUebernehmen()).isFalse();
        for (AusgangsGeschaeftsDokumentTyp typ : AusgangsGeschaeftsDokumentTyp.values()) {
            if (typ.hatNummernkreis()) {
                assertThat(dokument.praefix(typ)).isEqualTo(typ.praefix() + "-");
            }
        }
        assertThat(NummernRegelWerte.auslieferung(NummernBereich.AUFTRAG).format()).isEqualTo(NummernFormat.STANDARD);
        assertThat(NummernRegelWerte.auslieferung(NummernBereich.ANFRAGE).format()).isEqualTo(NummernFormat.STANDARD);
    }

    @Test
    void kuerzelDieSichNurInDerSchreibungUnterscheidenGehenNicht() {
        List<DokumentPraefixDto> verwechselbar = List.of(new DokumentPraefixDto("RECHNUNG", null, "R-"),
                new DokumentPraefixDto("TEILRECHNUNG", null, "r-"));
        assertThatThrownBy(() -> pruefe(NummernBereich.DOKUMENT, regel("DOKUMENT", "MUSTER", "{JJJJ}-{NR}", "", "", "JAHR",
                "BETRIEB", 1, verwechselbar))).isInstanceOf(UngueltigeEingabeException.class)
                .hasMessageContaining("Groß- und Kleinschreibung");
        // auch gegen ein Kürzel, das in der Anfrage fehlt und deshalb stehen bleibt
        assertThatThrownBy(() -> pruefe(NummernBereich.DOKUMENT, regel("DOKUMENT", "MUSTER", "{JJJJ}-{NR}", "", "", "JAHR",
                "BETRIEB", 1, List.of(new DokumentPraefixDto("TEILRECHNUNG", null, "re-")))))
                .isInstanceOf(UngueltigeEingabeException.class);
        // genau gleiche Kürzel bleiben erlaubt
        assertThatCode(() -> pruefe(NummernBereich.DOKUMENT, regel("DOKUMENT", "MUSTER", "{JJJJ}-{NR}", "", "", "JAHR",
                "BETRIEB", 1, List.of(new DokumentPraefixDto("TEILRECHNUNG", null, "RE-"))))).doesNotThrowAnyException();
    }

    /** Das Feld in der Oberfläche heißt „Muster“, also auch in den Meldungen. */
    @ParameterizedTest
    @ValueSource(strings = { "{NR", "{XX}-{NR}", "{NR} {JJJJ}", "AAAAAAAAAABBBBBBBBBBCCCCCCCCCCDDDDDDDDDD{NR}" })
    void meldungenSprechenVomMuster(String muster) {
        assertThatThrownBy(() -> pruefe(NummernBereich.AUFTRAG, auftrag(muster, "NIE", "BETRIEB")))
                .isInstanceOf(UngueltigeEingabeException.class).hasMessageContaining("Muster")
                .hasMessageNotContaining("Aufbau");
    }
}
