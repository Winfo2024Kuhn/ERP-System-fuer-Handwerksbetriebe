package org.example.kalkulationsprogramm.service.zeugnis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.AusgelesenePosition;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.PositionRef;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.Zuordnung;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** Entscheidungen von Hand und was aus ihnen wird, wenn ein Beleg neu ausgelesen wird. */
public class ZeugnisZuordnungAblaufTest extends ZeugnisTestBasis {

    private Long rechnung;
    private Long zeugnis;
    private Long zeile;

    @BeforeEach
    void belege() {
        rechnung = rechnung("R-1", flachstahl(), rundstahl());
        zeugnis = zeugnis(1, flachstahl());
        verknuepfe(zeugnis, rechnung);
        zeile = ersteZeile(zeugnis).id();
    }

    private Zuordnung zuordnung() {
        return ansicht.zeile(zeile, ALLES).zuordnung();
    }

    @Test
    void automatischOhneZutun() {
        assertThat(zuordnung().stand()).isEqualTo("ZUGEORDNET");
        assertThat(zuordnung().herkunft()).isEqualTo("AUTOMATISCH");
        assertThat(zuordnung().von()).isNull();
        assertThat(zuordnung().positionen()).extracting(PositionRef::dokumentNummer).containsExactly("R-1");
    }

    @Test
    void vonHandBleibtNachErneutemAuslesenAnDerRichtigenPosition() {
        entscheiden.ordneZu(zeile, List.of(positionId(rechnung, 1)), max, ALLES);
        assertThat(zuordnung().herkunft()).isEqualTo("HAND");
        assertThat(zuordnung().von()).isEqualTo("Max Mustermann");
        assertThat(zuordnung().am()).isNotNull();

        liesNeuAus(rechnung, rundstahl(), flachstahl());
        liesNeuAus(zeugnis, flachstahl());
        assertThat(zuordnung().positionen()).extracting(PositionRef::bezeichnung)
                .containsExactly("Rundstahl 20 S355J2");

        liesNeuAus(rechnung, flachstahl(), edelstahl());
        assertThat(zuordnung().stand()).isEqualTo("VORSCHLAG");
        assertThat(zuordnung().positionen()).isEmpty();
    }

    @Test
    void vonHandGeloestBleibtGeloestBisZurRuecknahme() {
        entscheiden.ordneZu(zeile, List.of(), max, ALLES);
        liesNeuAus(rechnung, flachstahl());
        liesNeuAus(zeugnis, flachstahl());
        assertThat(zuordnung().stand()).isEqualTo("KEINE");

        entscheiden.nimmZurueck(zeile);
        assertThat(zuordnung().stand()).isEqualTo("ZUGEORDNET");
        assertThat(zuordnung().herkunft()).isEqualTo("AUTOMATISCH");
    }

    @Test
    void nurPositionenDerVerknuepftenUndSichtbarenBelege() {
        Long fremd = rechnung("R-9", flachstahl());
        assertThatThrownBy(() -> entscheiden.ordneZu(zeile, List.of(positionId(fremd, 0)), max, ALLES))
                .isInstanceOf(UngueltigeEingabeException.class);
        assertThatThrownBy(() -> entscheiden.ordneZu(zeile, List.of(positionId(rechnung, 0)), max,
                nur(LieferantDokumentTyp.WERKSTOFFZEUGNIS))).isInstanceOf(UngueltigeEingabeException.class);
        erwarte(HttpStatus.NOT_FOUND, "Zeile", () -> entscheiden.ordneZu(999_999L, List.of(), max, ALLES));
        erwarte(HttpStatus.NOT_FOUND, "Zeile", () -> entscheiden.nimmZurueck(999_999L));
        assertThat(zuordnung().herkunft()).isEqualTo("AUTOMATISCH");
    }

    @Test
    void auswahlListeZeigtPassendeZuerst() {
        assertThat(entscheiden.positionen(zeile, null, SEITE, ALLES).eintraege()).extracting(PositionRef::bezeichnung)
                .containsExactly("Flachstahl 50x5 S235JR", "Rundstahl 20 S355J2");
        assertThat(entscheiden.positionen(zeile, "RUND", SEITE, ALLES).eintraege()).hasSize(1);
        assertThat(entscheiden.positionen(zeile, "<script>", SEITE, ALLES).eintraege()).isEmpty();
        assertThat(entscheiden.positionen(zeile, null, SEITE, nur(LieferantDokumentTyp.WERKSTOFFZEUGNIS)).gesamt())
                .isZero();
    }

    @Test
    void entscheidungBleibtBeimAufteilenAnDerZeile() {
        Long id = zeugnis(3, flachstahl(), rundstahl());
        verknuepfe(id, rechnung);
        Long zweite = zeige(id).teile().getFirst().zeilen().get(1).id();
        entscheiden.ordneZu(zweite, List.of(), max, ALLES);

        assertThat(teileVonHand(id, "1", "2-3").teile().get(1).zeilen().getFirst().zuordnung().stand())
                .isEqualTo("KEINE");
    }

    @Test
    void beiGleichenZeilenSpringtDieWahlNichtMitDerNummer() {
        liesNeuAus(rechnung, rundstahl(), flachstahl(), flachstahl());
        entscheiden.ordneZu(zeile, List.of(positionId(rechnung, 1)), max, ALLES);

        liesNeuAus(rechnung, flachstahl(), flachstahl());
        assertThat(zuordnung().stand()).isEqualTo("ZUGEORDNET");
        assertThat(zuordnung().positionen()).extracting(PositionRef::positionId)
                .containsExactly(positionId(rechnung, 0));

        for (AusgelesenePosition[] andereAnzahl : List.of(new AusgelesenePosition[] {flachstahl()},
                new AusgelesenePosition[] {flachstahl(), flachstahl(), flachstahl()})) {
            liesNeuAus(rechnung, andereAnzahl);
            assertThat(zuordnung().stand()).isEqualTo("VORSCHLAG");
            assertThat(zuordnung().positionen()).isEmpty();
            assertThat(zuordnung().vorschlaege()).hasSize(andereAnzahl.length);
        }
    }

    @Test
    void wasDerAngemeldeteNichtSiehtBleibtGewaehlt() {
        Long lieferschein = lieferschein("L-1", flachstahl());
        liesNeuAus(rechnung, flachstahl(), flachstahl());
        verknuepfe(rechnung, lieferschein);
        verknuepfe(zeugnis, lieferschein);
        entscheiden.ordneZu(zeile, List.of(positionId(lieferschein, 0), positionId(rechnung, 1)), max, ALLES);
        ZeugnisSicht ohneRechnung = nur(LieferantDokumentTyp.WERKSTOFFZEUGNIS, LieferantDokumentTyp.LIEFERSCHEIN);

        entscheiden.ordneZu(zeile, List.of(positionId(lieferschein, 0)), max, ohneRechnung);
        assertThat(zuordnung().positionen()).extracting(PositionRef::positionId)
                .containsExactly(positionId(lieferschein, 0), positionId(rechnung, 1));

        entscheiden.ordneZu(zeile, List.of(), max, ohneRechnung);
        assertThat(zuordnung().positionen()).extracting(PositionRef::positionId)
                .containsExactly(positionId(rechnung, 1));

        entscheiden.ordneZu(zeile, List.of(), max, ALLES);
        assertThat(zuordnung().stand()).isEqualTo("KEINE");
    }
}
