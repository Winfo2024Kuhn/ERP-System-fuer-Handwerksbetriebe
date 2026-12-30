package org.example.kalkulationsprogramm.service.wareneingang;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import org.example.kalkulationsprogramm.service.SystemSettingsService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class WareneingangEinstellungTest {

    private final SystemSettingsService settings = mock(SystemSettingsService.class);
    private final WareneingangEinstellung einstellung = new WareneingangEinstellung(settings);

    @ParameterizedTest
    @CsvSource({"true,true", "TRUE,true", "false,false", "quatsch,false", "'',false"})
    void nurTrueSchaltetEin(String gespeichert, boolean erwartet) {
        when(settings.get("wareneingang.erweiterte-kontrolle", "false")).thenReturn(gespeichert);
        assertThat(einstellung.istErweitert()).isEqualTo(erwartet);
    }

    @Test
    void speichertDieWahl() {
        assertThat(einstellung.speichere(true)).isTrue();
        verify(settings).save(eq("wareneingang.erweiterte-kontrolle"), eq("true"), anyString());
    }

    @Test
    void ohneAngabe400() {
        assertThatThrownBy(() -> einstellung.speichere(null)).isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        verifyNoInteractions(settings);
    }
}
