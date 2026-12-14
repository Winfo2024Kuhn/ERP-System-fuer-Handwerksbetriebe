package org.example.kalkulationsprogramm.service.terminkalender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;

import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.service.SystemSettingsService;
import org.example.kalkulationsprogramm.service.WerktageRechner;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AnfrageAntwortFristTest {

    @Mock
    private SystemSettingsService settings;
    @Mock
    private WerktageRechner werktageRechner;

    @InjectMocks
    private AnfrageAntwortFrist frist;

    private void gespeichert(String aktiv, String von, String bis) {
        when(settings.get(eq(AnfrageAntwortFrist.AKTIV), anyString())).thenReturn(aktiv);
        when(settings.get(eq(AnfrageAntwortFrist.VON), anyString())).thenReturn(von);
        when(settings.get(eq(AnfrageAntwortFrist.BIS), anyString())).thenReturn(bis);
    }

    @Test
    void liestGespeicherteWerte() {
        gespeichert("true", "3", "4");
        assertThat(frist.einstellung()).isEqualTo(new AnfrageFristEinstellung(true, 3, 4));
    }

    @Test
    void kaputteWerte_fallenAufDenStandardZurueck() {
        gespeichert("vielleicht", "abc", "99");
        assertThat(frist.einstellung()).isEqualTo(new AnfrageFristEinstellung(false, 3, 4));
    }

    @Test
    void vonGroesserBisImSpeicher_bleibtBenutzbar() {
        gespeichert("true", "5", "2");
        assertThat(frist.einstellung()).isEqualTo(new AnfrageFristEinstellung(true, 3, 4));
    }

    @Test
    void datum_istDerLetzteTagDerFrist() {
        gespeichert("true", "3", "4");
        when(werktageRechner.plusWerktage(LocalDate.of(2026, 12, 14), 4)).thenReturn(LocalDate.of(2026, 12, 18));
        assertThat(frist.datumFuer(LocalDate.of(2026, 12, 14))).isEqualTo(LocalDate.of(2026, 12, 18));
    }

    @Test
    void speichern_schreibtAlleDreiWerte() {
        frist.speichere(new AnfrageFristEinstellung(false, 2, 5));
        verify(settings).save(eq(AnfrageAntwortFrist.AKTIV), eq("false"), anyString());
        verify(settings).save(eq(AnfrageAntwortFrist.VON), eq("2"), anyString());
        verify(settings).save(eq(AnfrageAntwortFrist.BIS), eq("5"), anyString());
    }

    @Test
    void speichern_pruefGrenzen() {
        assertThatThrownBy(() -> frist.speichere(new AnfrageFristEinstellung(true, 0, 4)))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Die Frist muss zwischen 1 und 30 Werktagen liegen.");
        assertThatThrownBy(() -> frist.speichere(new AnfrageFristEinstellung(true, 3, 31)))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Die Frist muss zwischen 1 und 30 Werktagen liegen.");
        assertThatThrownBy(() -> frist.speichere(new AnfrageFristEinstellung(true, 5, 4)))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("‚Von‘ darf nicht größer als ‚Bis‘ sein.");
    }

    @Test
    void pruefeWerktage_fuerDieVorschau() {
        assertThatThrownBy(() -> AnfrageAntwortFrist.pruefeWerktage(Integer.MAX_VALUE))
                .isInstanceOf(UngueltigeEingabeException.class);
        assertThatThrownBy(() -> AnfrageAntwortFrist.pruefeWerktage(-1))
                .isInstanceOf(UngueltigeEingabeException.class);
        AnfrageAntwortFrist.pruefeWerktage(30);
    }
}
