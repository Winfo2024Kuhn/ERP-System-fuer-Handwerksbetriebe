package org.example.kalkulationsprogramm.service.beleg;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.SachkontoRepository;
import org.example.kalkulationsprogramm.service.BelegAuditService;
import org.example.kalkulationsprogramm.service.KasseSaldoService;
import org.example.kalkulationsprogramm.service.KassenbuchSchreibschutz;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.example.kalkulationsprogramm.service.beleg.BelegTestDaten.mitarbeiter;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

/** Belegfreie Umbuchung: sofort geprüft, als Umbuchung markiert, Eingaben geprüft. */
@ExtendWith(MockitoExtension.class)
class BelegUmbuchungTest {

    @Mock private BelegRepository belegRepository;
    @Mock private SachkontoRepository sachkontoRepository;
    @Mock private KasseSaldoService kasseSaldoService;
    @Mock private BelegAuditService auditService;
    @Mock private KassenbuchSchreibschutz schreibschutz;

    @InjectMocks private BelegUmbuchung umbuchung;

    private final Mitarbeiter max = mitarbeiter(7L, Set.of());

    @Test
    @DisplayName("Happy Path: sofort geprüft, Umbuchung, ohne Datei, im Verlauf erfasst")
    void happyPath() {
        BelegDto.UmbuchungCreateRequest req = anfrage("PRIVATENTNAHME", LocalDate.of(2026, 5, 11), "250.00");
        req.setBeschreibung("Privatentnahme Bar");
        given(belegRepository.save(any(Beleg.class))).willAnswer(inv -> {
            Beleg b = inv.getArgument(0);
            b.setId(99L);
            return b;
        });

        Beleg result = umbuchung.anlegen(req, max);

        assertThat(result.getId()).isEqualTo(99L);
        assertThat(result.getStatus()).isEqualTo(BelegStatus.VALIDIERT);
        assertThat(result.getIstUmbuchung()).isTrue();
        assertThat(result.getBelegKategorie()).isEqualTo(BelegKategorie.PRIVATENTNAHME);
        assertThat(result.getBetragBrutto()).isEqualByComparingTo("250.00");
        assertThat(result.getGespeicherterDateiname()).isNull();
        assertThat(result.getUploadedBy()).isEqualTo(max);
        assertThat(result.getValidiertVon()).isEqualTo(max);
        verify(schreibschutz).assertMonatOffen(LocalDate.of(2026, 5, 11));
        verify(auditService).protokolliereErfassung(result, max, null);
    }

    @Test
    @DisplayName("UNZUGEORDNET ist keine Umbuchung (sonst Geisterbuchung)")
    void unzugeordnet() {
        pruefeAbgewiesen(anfrage("UNZUGEORDNET", LocalDate.of(2026, 5, 11), "10.00"), "Kategorie");
    }

    @Test
    @DisplayName("Negativer Betrag wird abgewiesen")
    void negativerBetrag() {
        pruefeAbgewiesen(anfrage("KASSE_EINNAHME", LocalDate.of(2026, 5, 11), "-1.00"), "Betrag");
    }

    @Test
    @DisplayName("Fehlendes Datum wird abgewiesen")
    void ohneDatum() {
        pruefeAbgewiesen(anfrage("BANK", null, "100.00"), "Datum");
    }

    @Test
    @DisplayName("Überlange Beschreibung wird abgewiesen")
    void beschreibungZuLang() {
        BelegDto.UmbuchungCreateRequest req = anfrage("PRIVATENTNAHME", LocalDate.of(2026, 5, 11), "1.00");
        req.setBeschreibung("X".repeat(501));
        pruefeAbgewiesen(req, "Beschreibung");
    }

    private void pruefeAbgewiesen(BelegDto.UmbuchungCreateRequest req, String meldungsteil) {
        assertThatThrownBy(() -> umbuchung.anlegen(req, max))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(meldungsteil);
    }

    private static BelegDto.UmbuchungCreateRequest anfrage(String kategorie, LocalDate datum, String brutto) {
        BelegDto.UmbuchungCreateRequest req = new BelegDto.UmbuchungCreateRequest();
        req.setBelegKategorie(kategorie);
        req.setBelegDatum(datum);
        req.setBetragBrutto(new BigDecimal(brutto));
        return req;
    }
}
