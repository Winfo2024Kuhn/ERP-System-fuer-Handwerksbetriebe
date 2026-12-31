package org.example.kalkulationsprogramm.service.kasse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.EhegattengehaltZahlweg;
import org.example.kalkulationsprogramm.domain.KasseEinstellung;
import org.example.kalkulationsprogramm.domain.Kassenzaehlung;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.dto.KasseUebersichtDto;
import org.example.kalkulationsprogramm.repository.KasseEinstellungRepository;
import org.example.kalkulationsprogramm.repository.KassenzaehlungRepository;
import org.example.kalkulationsprogramm.service.KasseSaldoService;
import org.example.kalkulationsprogramm.service.beleg.BelegListe;
import org.example.kalkulationsprogramm.service.kasse.EhegattengehaltKonfiguration.Hindernis;
import org.example.kalkulationsprogramm.service.kasse.EhegattengehaltKonfiguration.Pruefung;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Kopf der Seite „Kasse“: was drinsteht, was fehlen darf und wie ein Hindernis beim Ehegattengehalt ankommt. */
@ExtendWith(MockitoExtension.class)
class KasseUebersichtTest {

    private static final YearMonth NOVEMBER = YearMonth.of(2026, 11);

    @Mock private KasseSaldoService saldo;
    @Mock private KassenzaehlungRepository zaehlungen;
    @Mock private BelegListe belege;
    @Mock private KasseEinstellungRepository einstellungen;
    @Mock private EhegattengehaltFaelligkeit faelligkeit;
    @Mock private EhegattengehaltKonfiguration konfiguration;
    @Mock private EhegattengehaltAuszahlung auszahlung;
    @InjectMocks private KasseUebersicht uebersicht;

    private final KasseEinstellung einstellung = new KasseEinstellung();

    @BeforeEach
    void kasse() {
        einstellung.setEhegattengehaltTag(28);
        when(saldo.berechneAktuellenSaldo()).thenReturn(new BigDecimal("40.00"));
        when(saldo.getMindestbestand()).thenReturn(new BigDecimal("50.00"));
        when(belege.anzahlEingang()).thenReturn(new BelegDto.AnzahlEingang(3, new BigDecimal("84.20"), 0, 0));
    }

    @Test
    void frischeKasse_ohneZaehlungUndOhneGehalt() {
        KasseUebersichtDto dto = uebersicht.lade();

        assertThat(dto.mindestbestandUnterschritten()).isTrue();
        assertThat(dto.barOffen()).isEqualTo(new KasseUebersichtDto.BarOffen(3, new BigDecimal("84.20")));
        assertThat(dto.letzteZaehlung()).isNull();
        assertThat(dto.ehegattengehalt()).isNull();
    }

    @Test
    void aeltesterOffenerMonat_mitFehlbetrag() {
        Mitarbeiter erika = new Mitarbeiter();
        erika.setVorname("Erika");
        erika.setNachname("Musterfrau");
        BigDecimal lohn = new BigDecimal("538.00");
        Kassenzaehlung zaehlung = new Kassenzaehlung();
        zaehlung.setStichtag(LocalDate.of(2026, 12, 28));
        zaehlung.setDifferenz(BigDecimal.ZERO);
        when(zaehlungen.findFirstByOrderByStichtagDescIdDesc()).thenReturn(Optional.of(zaehlung));
        offen(new Pruefung(null, erika, lohn));
        when(auszahlung.fehlbetrag(lohn)).thenReturn(new BigDecimal("548.00"));

        KasseUebersichtDto dto = uebersicht.lade();

        assertThat(dto.letzteZaehlung().am()).isEqualTo(LocalDate.of(2026, 12, 28));
        assertThat(dto.ehegattengehalt()).isEqualTo(new KasseUebersichtDto.Ehegattengehalt("2026-11",
                "Erika Musterfrau", lohn, LocalDate.of(2026, 11, 28), EhegattengehaltZahlweg.BAR.name(),
                new BigDecimal("548.00"), null, 1));
    }

    @Test
    void ohnePerson_stehtDerGrundDa_ohneBetragUndFehlbetrag() {
        offen(new Pruefung(Hindernis.KEINE_PERSON, null, null));

        KasseUebersichtDto.Ehegattengehalt gehalt = uebersicht.lade().ehegattengehalt();

        assertThat(gehalt.hindernis()).isNotBlank();
        assertThat(gehalt.name()).isNull();
        assertThat(gehalt.betrag()).isNull();
        assertThat(gehalt.fehlbetrag()).isZero();
    }

    private void offen(Pruefung pruefung) {
        when(einstellungen.findSingleton()).thenReturn(Optional.of(einstellung));
        when(faelligkeit.offeneMonate(einstellung)).thenReturn(List.of(NOVEMBER, YearMonth.of(2026, 12)));
        when(konfiguration.pruefe(einstellung, NOVEMBER)).thenReturn(pruefung);
    }
}
