package org.example.kalkulationsprogramm.service.benachrichtigung;

import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.KasseEinstellung;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungEintragDto;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.KasseEinstellungRepository;
import org.example.kalkulationsprogramm.service.kasse.EhegattengehaltKonfiguration;
import org.example.kalkulationsprogramm.service.kasse.EhegattengehaltKonfiguration.Hindernis;
import org.example.kalkulationsprogramm.service.kasse.EhegattengehaltKonfiguration.Pruefung;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * Glocke „Ehegattengehalt nicht gebucht“: Automatik an, Stichtag erreicht und im Monat kein
 * Lohn aus der Kasse gebucht. Dummy-Person: Erika Musterfrau. Heute ist der 10.11.2026.
 */
@ExtendWith(MockitoExtension.class)
class EhegattengehaltBenachrichtigungenTest {

    private static final YearMonth NOVEMBER = YearMonth.of(2026, 11);

    @Mock private KasseEinstellungRepository einstellungen;
    @Mock private BelegRepository belege;
    @Mock private EhegattengehaltKonfiguration konfiguration;

    private EhegattengehaltBenachrichtigungen quelle;
    private KasseEinstellung einstellung;
    private Mitarbeiter erika;

    @BeforeEach
    void setUp() {
        Clock heute = Clock.fixed(LocalDate.of(2026, 11, 10).atStartOfDay(ZoneId.of("Europe/Berlin")).toInstant(),
                ZoneId.of("Europe/Berlin"));
        quelle = new EhegattengehaltBenachrichtigungen(einstellungen, belege, konfiguration, heute);
        erika = new Mitarbeiter();
        erika.setId(5L);
        erika.setVorname("Erika");
        erika.setNachname("Musterfrau");
        einstellung = new KasseEinstellung();
        einstellung.setEhegattengehaltAktiv(true);
        einstellung.setEhegattengehaltTag(1);
        einstellung.setEhegattengehaltMitarbeiter(erika);
        lenient().when(einstellungen.findSingleton()).thenReturn(Optional.of(einstellung));
        lenient().when(konfiguration.pruefe(any(), any()))
                .thenReturn(new Pruefung(null, erika, new BigDecimal("603.00")));
        lenient().when(belege.existsByBelegKategorieAndSachkonto_NummerAndBelegDatumBetween(BelegKategorie.KASSE_AUSGABE,
                "4120", NOVEMBER.atDay(1), NOVEMBER.atEndOfMonth())).thenReturn(false);
    }

    @SuppressWarnings("unchecked")
    private List<Object> eintraege() {
        return (List<Object>) quelle.fehlendeBuchung().eintraege();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private BenachrichtigungEintragDto einziger() {
        BenachrichtigungService.Quelle q = quelle.fehlendeBuchung();
        assertThat(q.typ()).isEqualTo("EHEGATTENGEHALT_FEHLT");
        assertThat(q.label()).isEqualTo("Ehegattengehalt nicht gebucht");
        assertThat(q.eintraege()).hasSize(1);
        return (BenachrichtigungEintragDto) q.anzeige().apply(q.eintraege().getFirst());
    }

    @Test
    void automatikAusMeldetNichts() {
        einstellung.setEhegattengehaltAktiv(false);
        assertThat(eintraege()).isEmpty();
    }

    @Test
    void ohneKassenEinstellungMeldetNichts() {
        when(einstellungen.findSingleton()).thenReturn(Optional.empty());
        assertThat(eintraege()).isEmpty();
    }

    @Test
    void vorDemStichtagMeldetNichts() {
        einstellung.setEhegattengehaltTag(15);
        assertThat(eintraege()).isEmpty();
    }

    @Test
    void gebuchterMonatMeldetNichts() {
        when(belege.existsByBelegKategorieAndSachkonto_NummerAndBelegDatumBetween(BelegKategorie.KASSE_AUSGABE,
                "4120", NOVEMBER.atDay(1), NOVEMBER.atEndOfMonth())).thenReturn(true);
        assertThat(eintraege()).isEmpty();
    }

    @Test
    void nichtGebuchterMonatWirdGemeldet() {
        BenachrichtigungEintragDto e = einziger();
        assertThat(e.id()).isEqualTo("EHEGATTENGEHALT_FEHLT:2026-11");
        assertThat(e.type()).isEqualTo("EHEGATTENGEHALT_FEHLT");
        assertThat(e.title()).isEqualTo("Ehegattengehalt 11/2026 fehlt");
        assertThat(e.link()).isEqualTo("/buchhaltung");
        assertThat(e.subtitle()).isEqualTo("Das Ehegattengehalt für 11/2026 ist noch nicht im Kassenbuch gebucht. "
                + "Bitte prüfen und bei Bedarf von Hand buchen.");
        assertThat(e.subtitle()).doesNotContain("603");
    }

    @Test
    void fehlgeschlageneBuchungWirdGemeldet() {
        // Die Automatik hat den Monat gesperrt, die Buchung danach ist gescheitert.
        einstellung.setLetzteBuchungJahrmonat("2026-11");

        assertThat(einziger().subtitle()).isEqualTo("Die automatische Buchung für 11/2026 hat nicht geklappt. "
                + "Bitte im Kassenbuch von Hand buchen.");
    }

    @Test
    void hindernisNenntDenGrund() {
        Pruefung ohneLohn = new Pruefung(Hindernis.KEIN_MONATSLOHN, erika, null);
        when(konfiguration.pruefe(einstellung, NOVEMBER)).thenReturn(ohneLohn);

        assertThat(einziger().subtitle()).isEqualTo(EhegattengehaltKonfiguration.text(ohneLohn));
    }

    @Test
    void fehlendePersonWirdGemeldet() {
        Pruefung ohnePerson = new Pruefung(Hindernis.KEINE_PERSON, null, null);
        when(konfiguration.pruefe(einstellung, NOVEMBER)).thenReturn(ohnePerson);

        assertThat(einziger().subtitle()).isEqualTo("Ehegattengehalt: Bitte die Person wählen, die das Gehalt bekommt.");
    }
}
