package org.example.kalkulationsprogramm.service.benachrichtigung;

import org.example.kalkulationsprogramm.domain.KasseEinstellung;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungEintragDto;
import org.example.kalkulationsprogramm.repository.KasseEinstellungRepository;
import org.example.kalkulationsprogramm.service.kasse.EhegattengehaltFaelligkeit;
import org.example.kalkulationsprogramm.service.kasse.EhegattengehaltKonfiguration;
import org.example.kalkulationsprogramm.service.kasse.EhegattengehaltKonfiguration.Hindernis;
import org.example.kalkulationsprogramm.service.kasse.EhegattengehaltKonfiguration.Pruefung;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * Glocke „Ehegattengehalt fällig“: je offenem Monat ein Eintrag mit Name und Monat, nie mit dem Betrag. Welche Monate
 * offen sind, prüft {@code EhegattengehaltAuszahlungTest}. Dummy-Person: Erika Musterfrau.
 */
@ExtendWith(MockitoExtension.class)
class EhegattengehaltBenachrichtigungenTest {

    private static final YearMonth OKTOBER = YearMonth.of(2026, 10);
    private static final YearMonth NOVEMBER = YearMonth.of(2026, 11);

    @Mock private KasseEinstellungRepository einstellungen;
    @Mock private EhegattengehaltFaelligkeit faelligkeit;
    @Mock private EhegattengehaltKonfiguration konfiguration;

    private EhegattengehaltBenachrichtigungen quelle;
    private KasseEinstellung einstellung;
    private Mitarbeiter erika;

    @BeforeEach
    void setUp() {
        quelle = new EhegattengehaltBenachrichtigungen(einstellungen, faelligkeit, konfiguration);
        erika = new Mitarbeiter();
        erika.setId(5L);
        erika.setVorname("Erika");
        erika.setNachname("Musterfrau");
        einstellung = new KasseEinstellung();
        einstellung.setEhegattengehaltTag(28);
        lenient().when(einstellungen.findSingleton()).thenReturn(Optional.of(einstellung));
        lenient().when(konfiguration.pruefe(any(), any()))
                .thenReturn(new Pruefung(null, erika, new BigDecimal("603.00")));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private List<BenachrichtigungEintragDto> eintraege() {
        BenachrichtigungService.Quelle q = quelle.faelligeMonate();
        assertThat(q.typ()).isEqualTo("EHEGATTENGEHALT_FEHLT");
        assertThat(q.label()).isEqualTo("Ehegattengehalt fällig");
        return ((List<Object>) q.eintraege()).stream()
                .map(e -> (BenachrichtigungEintragDto) q.anzeige().apply(e)).toList();
    }

    @Test
    void ohneKassenEinstellungOderOffenenMonatMeldetNichts() {
        when(faelligkeit.offeneMonate(einstellung)).thenReturn(List.of());
        assertThat(eintraege()).isEmpty();
        when(einstellungen.findSingleton()).thenReturn(Optional.empty());
        assertThat(eintraege()).isEmpty();
    }

    @Test
    void jederOffeneMonatMitNameUndMonatOhneBetrag() {
        when(faelligkeit.offeneMonate(einstellung)).thenReturn(List.of(OKTOBER, NOVEMBER));

        List<BenachrichtigungEintragDto> eintraege = eintraege();

        assertThat(eintraege).extracting(BenachrichtigungEintragDto::id)
                .containsExactly("EHEGATTENGEHALT_FEHLT:2026-10", "EHEGATTENGEHALT_FEHLT:2026-11");
        BenachrichtigungEintragDto oktober = eintraege.getFirst();
        assertThat(oktober.title()).isEqualTo("Ehegattengehalt fällig");
        assertThat(oktober.subtitle()).isEqualTo("Erika Musterfrau, Oktober 2026");
        assertThat(oktober.link()).isEqualTo("/kasse");
        assertThat(oktober.toString()).contains("2026-10-28").doesNotContain("603");
    }

    @Test
    void hindernisNenntDenGrund() {
        when(faelligkeit.offeneMonate(einstellung)).thenReturn(List.of(NOVEMBER));
        Pruefung ohneLohn = new Pruefung(Hindernis.KEIN_MONATSLOHN, erika, null);
        when(konfiguration.pruefe(einstellung, NOVEMBER)).thenReturn(ohneLohn);

        assertThat(eintraege().getFirst().subtitle()).isEqualTo(EhegattengehaltKonfiguration.text(ohneLohn));
    }
}
