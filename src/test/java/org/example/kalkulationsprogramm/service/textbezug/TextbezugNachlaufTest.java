package org.example.kalkulationsprogramm.service.textbezug;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import java.util.List;

import org.example.kalkulationsprogramm.repository.TextbezugRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TextbezugNachlaufTest {

    @Mock private TextbezugRepository repository;
    @Mock private RechnungTextbezug textbezug;

    private TextbezugNachlauf nachlauf() {
        return new TextbezugNachlauf(repository, textbezug);
    }

    @Test
    void zaehltUeberAlleBloeckeUndEinFehlerHaeltDieUebrigenNichtAuf() {
        when(repository.findeERechnungenOhneNummern(eq(0L), any())).thenReturn(List.of(3L, 5L));
        when(repository.findeERechnungenOhneNummern(eq(5L), any())).thenReturn(List.of(8L, 9L));
        when(repository.findeERechnungenOhneNummern(eq(9L), any())).thenReturn(List.of());
        when(textbezug.pruefeRechnung(3L)).thenReturn(Pruefung.ZUGEORDNET);
        when(textbezug.pruefeRechnung(5L)).thenThrow(new IllegalStateException("Beleg defekt"));
        when(textbezug.pruefeRechnung(8L)).thenReturn(Pruefung.OFFEN);
        when(textbezug.pruefeRechnung(9L)).thenReturn(Pruefung.ZUGEORDNET);

        var ergebnis = nachlauf().laufe();

        assertThat(ergebnis.geprueft()).isEqualTo(4);
        assertThat(ergebnis.zugeordnet()).isEqualTo(2);
        assertThat(ergebnis.offen()).isEqualTo(1);
        assertThat(ergebnis.fehler()).isEqualTo(1);
        assertThat(ergebnis.vollstaendig()).isFalse();
    }

    private TextbezugNachlauf.Ergebnis laufeMit(Pruefung erste, Pruefung zweite, Pruefung dritte) {
        when(repository.findeERechnungenOhneNummern(eq(0L), any())).thenReturn(List.of(1L, 2L, 3L));
        when(repository.findeERechnungenOhneNummern(eq(3L), any())).thenReturn(List.of());
        when(textbezug.pruefeRechnung(1L)).thenReturn(erste);
        when(textbezug.pruefeRechnung(2L)).thenReturn(zweite);
        when(textbezug.pruefeRechnung(3L)).thenReturn(dritte);
        return nachlauf().laufe();
    }

    @Test
    void einzelneDefekteOderFehlendeDateienLoesenKeineWiederholungAus() {
        var ergebnis = laufeMit(Pruefung.DATEI_FEHLT, Pruefung.NICHT_LESBAR, Pruefung.OFFEN);

        assertThat(ergebnis.dateiFehlt()).isEqualTo(1);
        assertThat(ergebnis.nichtLesbar()).isEqualTo(1);
        assertThat(ergebnis.offen()).isEqualTo(1);
        assertThat(ergebnis.vollstaendig()).isTrue();
    }

    @Test
    void fehltJedeGesuchteDateiIstDerOrdnerWeg() {
        assertThat(laufeMit(Pruefung.DATEI_FEHLT, Pruefung.DATEI_FEHLT, Pruefung.NICHTS_ZU_SUCHEN).vollstaendig())
                .isFalse();
    }

    @Test
    void nurDefektePdfsGeltenAlsErledigt() {
        assertThat(laufeMit(Pruefung.NICHT_LESBAR, Pruefung.NICHT_LESBAR, Pruefung.NICHT_LESBAR).vollstaendig())
                .isTrue();
    }

    @Test
    void ohneRechnungenIstDerLaufFertig() {
        when(repository.findeERechnungenOhneNummern(eq(0L), any())).thenReturn(List.of());

        assertThat(nachlauf().laufe().vollstaendig()).isTrue();
    }

    @Test
    void datenbankWegBrichtAb() {
        when(repository.findeERechnungenOhneNummern(eq(0L), any())).thenThrow(new IllegalStateException("weg"));

        assertThatThrownBy(() -> nachlauf().laufe()).isInstanceOf(IllegalStateException.class);
    }
}
