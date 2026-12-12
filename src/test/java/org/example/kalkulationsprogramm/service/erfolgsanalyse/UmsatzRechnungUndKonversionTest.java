package org.example.kalkulationsprogramm.service.erfolgsanalyse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.junit.jupiter.api.Test;

/** Umwandlung einer gestellten Rechnung für die Erfolgsanalyse und die Anfrage-Konversion. */
class UmsatzRechnungUndKonversionTest {

    @Test
    void kundeKommtVomDokumentSonstVomProjektDerAnfrage() {
        Kunde projektKunde = new Kunde();
        projektKunde.setName("Max Mustermann");
        Projekt projekt = new Projekt();
        projekt.setKundenId(projektKunde);
        Anfrage anfrage = new Anfrage();
        anfrage.setProjekt(projekt);
        AusgangsGeschaeftsDokument gutschrift = new AusgangsGeschaeftsDokument();
        gutschrift.setTyp(AusgangsGeschaeftsDokumentTyp.GUTSCHRIFT);
        gutschrift.setDatum(LocalDate.of(2025, 3, 10));
        gutschrift.setBetragNetto(new BigDecimal("-100.00"));
        gutschrift.setAnfrage(anfrage);

        UmsatzRechnung rechnung = UmsatzRechnung.aus(gutschrift);

        assertThat(rechnung.netto()).isEqualTo(-100.00, offset(0.001));
        assertThat(rechnung.projekt()).isSameAs(projekt);
        assertThat(rechnung.kunde()).isSameAs(projektKunde);
        assertThat(rechnung.imMonat(3)).isTrue();
        assertThat(rechnung.imMonat(4)).isFalse();

        Kunde dokumentKunde = new Kunde();
        gutschrift.setKunde(dokumentKunde);
        assertThat(UmsatzRechnung.aus(gutschrift).kunde()).isSameAs(dokumentKunde);
    }

    @Test
    void ohneNettobetragOhneProjektUndOhneDatum() {
        AusgangsGeschaeftsDokument leer = new AusgangsGeschaeftsDokument();
        leer.setTyp(AusgangsGeschaeftsDokumentTyp.RECHNUNG);

        UmsatzRechnung rechnung = UmsatzRechnung.aus(leer);

        assertThat(rechnung.netto()).isZero();
        assertThat(rechnung.projekt()).isNull();
        assertThat(rechnung.kunde()).isNull();
        assertThat(rechnung.imMonat(1)).isFalse();
    }

    @Test
    void konversionSetztProjekteInsVerhaeltnisZuProjektenUndOffenenAnfragen() {
        AnfrageRepository anfragen = mock(AnfrageRepository.class);
        ProjektRepository projekte = mock(ProjektRepository.class);
        LocalDate start = LocalDate.of(2026, 1, 1);
        LocalDate ende = LocalDate.of(2026, 12, 31);
        when(anfragen.countByAnlegedatumBetween(start, ende)).thenReturn(1L);
        when(projekte.countByAnlegedatumBetween(start, ende)).thenReturn(3L);

        var quote = new KonversionRechnung(anfragen, projekte).fuer(2026);

        assertThat(quote.getJahr()).isEqualTo(2026);
        assertThat(quote.getAnfragenGesamt()).isEqualTo(4);
        assertThat(quote.getAnfragenZuProjekt()).isEqualTo(3);
        assertThat(quote.getConversionRate()).isEqualTo(75.0, offset(0.001));
        assertThat(new KonversionRechnung(anfragen, projekte).fuer(2020).getConversionRate()).isZero();
    }
}
