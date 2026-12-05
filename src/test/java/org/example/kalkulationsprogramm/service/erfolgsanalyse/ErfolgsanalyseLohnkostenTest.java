package org.example.kalkulationsprogramm.service.erfolgsanalyse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Beschaeftigungsart;
import org.example.kalkulationsprogramm.repository.LohnabrechnungRepository;
import org.example.kalkulationsprogramm.repository.LohnsummeJeMonat;
import org.example.kalkulationsprogramm.service.lohn.LohnnebenkostenSaetze;
import org.example.kalkulationsprogramm.service.lohn.LohnnebenkostenSaetzeLader;
import org.example.kalkulationsprogramm.service.lohn.SvSaetze;
import org.junit.jupiter.api.Test;

/** Lädt die Lohnsummen eines Jahres in einer Abfrage und rechnet die Lohnnebenkosten dazu. */
class ErfolgsanalyseLohnkostenTest {

    @Test
    void eineAbfrageUndEinmalDieSaetzeJeJahr() {
        LohnabrechnungRepository repository = mock(LohnabrechnungRepository.class);
        LohnnebenkostenSaetzeLader lader = mock(LohnnebenkostenSaetzeLader.class);
        when(lader.fuerJahr(2026)).thenReturn(new LohnnebenkostenSaetze(SvSaetze.leer(), new BigDecimal("2")));
        when(repository.summeBruttoJeMonatUndSvGruppe(2026)).thenReturn(List.of(
                new LohnsummeJeMonat(1, Beschaeftigungsart.REGULAER, null, new BigDecimal("3000.00")),
                new LohnsummeJeMonat(2, Beschaeftigungsart.MINIJOB, null, new BigDecimal("500.00"))));

        LohnkostenJahr jahr = new ErfolgsanalyseLohnkosten(repository, lader).fuerJahr(2026);

        assertThat(jahr.betrag(1)).isEqualTo(3060.00, offset(0.001));
        assertThat(jahr.betrag(2)).isEqualTo(510.00, offset(0.001));
        verify(repository, times(1)).summeBruttoJeMonatUndSvGruppe(2026);
        verify(lader, times(1)).fuerJahr(2026);
    }
}
