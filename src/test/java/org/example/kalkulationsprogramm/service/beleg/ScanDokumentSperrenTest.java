package org.example.kalkulationsprogramm.service.beleg;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.repository.LieferantReklamationRepository;
import org.example.kalkulationsprogramm.service.wareneingang.WareneingangSchutz;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Storno bei Reklamation: Die Meldung nennt nur einen Weg, den es auch gibt. */
class ScanDokumentSperrenTest {

    private final LieferantReklamationRepository reklamationen = mock(LieferantReklamationRepository.class);
    private final ScanDokumentSperren sperren = new ScanDokumentSperren(reklamationen, mock(WareneingangSchutz.class));
    private final LieferantDokument lieferschein = new LieferantDokument();

    @BeforeEach
    void anlegen() {
        lieferschein.setId(7L);
    }

    @Test
    void ausEinerKontrolle_keinHinweisAufsLoeschen() {
        when(reklamationen.existsByLieferscheinIdAndKontrolleIsNotNull(7L)).thenReturn(true);
        erwarteKonflikt(true, "Diese Lieferung wurde kontrolliert und reklamiert. Der Lieferschein gehört zum "
                + "Nachweis und lässt sich nicht stornieren.");
    }

    @Test
    void ausEinerKontrolle_dokumentBleibt_erlaubt() {
        when(reklamationen.existsByLieferscheinIdAndKontrolleIsNotNull(7L)).thenReturn(true);
        assertThatCode(() -> sperren.pruefeStorno(lieferschein, false)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void vonHandAngelegt_erstLoeschen(boolean verschwindet) {
        when(reklamationen.existsByLieferscheinIdAndKontrolleIsNull(7L)).thenReturn(true);
        erwarteKonflikt(verschwindet, "Zu diesem Lieferschein gibt es eine Reklamation. Lösche sie zuerst beim Lieferanten, dann "
                + "kannst du stornieren.");
    }

    @Test
    void ohneReklamation_erlaubt() {
        assertThatCode(() -> sperren.pruefeStorno(lieferschein, true)).doesNotThrowAnyException();
    }

    private void erwarteKonflikt(boolean verschwindet, String meldung) {
        assertThatThrownBy(() -> sperren.pruefeStorno(lieferschein, verschwindet))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(e.getReason()).isEqualTo(meldung);
                });
    }
}
