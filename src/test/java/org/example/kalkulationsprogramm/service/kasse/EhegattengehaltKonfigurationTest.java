package org.example.kalkulationsprogramm.service.kasse;

import org.example.kalkulationsprogramm.domain.EhegattengehaltZahlweg;
import org.example.kalkulationsprogramm.domain.KasseEinstellung;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MitarbeiterArt;
import org.example.kalkulationsprogramm.domain.Sachkonto;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.repository.SachkontoRepository;
import org.example.kalkulationsprogramm.service.kasse.EhegattengehaltKonfiguration.Hindernis;
import org.example.kalkulationsprogramm.service.lohn.MitarbeiterMonatslohn;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/** Ehegattengehalt-Einstellung: Person wählen, prüfen, anzeigen. Dummy-Person: Erika Musterfrau. */
@ExtendWith(MockitoExtension.class)
class EhegattengehaltKonfigurationTest {

    private static final YearMonth NOVEMBER = YearMonth.of(2026, 11);

    @Mock private MitarbeiterRepository mitarbeiterRepository;
    @Mock private MitarbeiterMonatslohn monatslohn;
    @Mock private SachkontoRepository sachkontoRepository;

    private EhegattengehaltKonfiguration konfiguration;
    private Mitarbeiter erika;

    @BeforeEach
    void setUp() {
        konfiguration = new EhegattengehaltKonfiguration(mitarbeiterRepository, monatslohn, sachkontoRepository);
        erika = new Mitarbeiter();
        erika.setId(5L);
        erika.setVorname("Erika");
        erika.setNachname("Musterfrau");
        lenient().when(mitarbeiterRepository.findById(anyLong())).thenAnswer(inv ->
                Long.valueOf(5L).equals(inv.getArgument(0)) ? Optional.of(erika) : Optional.empty());
        lenient().when(monatslohn.fuer(eq(erika), any())).thenReturn(Optional.of(new BigDecimal("603.00")));
        lenient().when(monatslohn.aktuell(erika)).thenReturn(Optional.of(new BigDecimal("603.00")));
        lenient().when(sachkontoRepository.findByNummer("4120")).thenReturn(Optional.of(new Sachkonto()));
    }

    private KasseEinstellung aktiv() {
        KasseEinstellung k = new KasseEinstellung();
        k.setId(1L);
        k.setEhegattengehaltAktiv(true);
        k.setEhegattengehaltTag(1);
        k.setPrivateinlageSachkonto(new Sachkonto());
        k.setEhegattengehaltMitarbeiter(erika);
        return k;
    }

    @Test
    void personWaehlenSetztMitarbeiter() {
        KasseEinstellung k = aktiv();
        k.setEhegattengehaltMitarbeiter(null);

        konfiguration.waehlePerson(k, 5L);

        assertThat(k.getEhegattengehaltMitarbeiter()).isSameAs(erika);
    }

    @Test
    void ohneIdWirdPersonGeleert() {
        KasseEinstellung k = aktiv();
        konfiguration.waehlePerson(k, null);
        assertThat(k.getEhegattengehaltMitarbeiter()).isNull();
    }

    @Test
    void unbekannteOderUngueltigeIdIstNichtAktiv() {
        for (Long id : new Long[]{0L, -1L, Long.MAX_VALUE}) {
            KasseEinstellung k = aktiv();
            assertThatThrownBy(() -> konfiguration.waehlePerson(k, id))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Ehegattengehalt: Diese Person ist nicht (mehr) aktiv.");
        }
    }

    @Test
    void unbekannteIdBeiAusgeschalteterAutomatikLeertNur() {
        KasseEinstellung k = aktiv();
        k.setEhegattengehaltAktiv(false);
        konfiguration.waehlePerson(k, 99L);
        assertThat(k.getEhegattengehaltMitarbeiter()).isNull();
    }

    @Test
    void systemEintragZaehltNichtAlsPerson() {
        erika.setArt(MitarbeiterArt.SYSTEM);
        KasseEinstellung k = aktiv();
        assertThatThrownBy(() -> konfiguration.waehlePerson(k, 5L))
                .hasMessage("Ehegattengehalt: Diese Person ist nicht (mehr) aktiv.");
    }

    @Test
    void speichernOhnePerson400() {
        KasseEinstellung k = aktiv();
        k.setEhegattengehaltMitarbeiter(null);
        assertThatThrownBy(() -> konfiguration.pruefeBeimSpeichern(k))
                .hasMessage("Ehegattengehalt: Bitte die Person wählen, die das Gehalt bekommt.");
    }

    @Test
    void speichernMitInaktiverPerson400() {
        erika.setAktiv(false);
        assertThatThrownBy(() -> konfiguration.pruefeBeimSpeichern(aktiv()))
                .hasMessage("Ehegattengehalt: Diese Person ist nicht (mehr) aktiv.");
    }

    @Test
    void speichernOhneMonatslohn400MitName() {
        when(monatslohn.fuer(eq(erika), any())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> konfiguration.pruefeBeimSpeichern(aktiv()))
                .hasMessage("Ehegattengehalt: Bei Erika Musterfrau ist kein fester Monatslohn hinterlegt. "
                        + "Bitte unter Mitarbeiter → Lohn eintragen.");
    }

    @Test
    void speichernPrueftTagUndLohnkonto() {
        KasseEinstellung tag = aktiv();
        tag.setEhegattengehaltTag(29);
        assertThatThrownBy(() -> konfiguration.pruefeBeimSpeichern(tag)).hasMessageContaining("Tag");

        when(sachkontoRepository.findByNummer("4120")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> konfiguration.pruefeBeimSpeichern(aktiv())).hasMessageContaining("4120");
    }

    @Test
    void kontoFuerPrivateinlageIstKeinePflicht() {
        KasseEinstellung ohneEinlage = aktiv();
        ohneEinlage.setPrivateinlageSachkonto(null);

        assertThatCode(() -> konfiguration.pruefeBeimSpeichern(ohneEinlage)).doesNotThrowAnyException();
    }

    @Test
    void einschaltenErinnertAbDemLaufendenMonat_schonEingeschaltetBleibtDerBeginn() {
        when(monatslohn.laufenderMonat()).thenReturn(NOVEMBER);
        KasseEinstellung k = new KasseEinstellung();

        konfiguration.schalte(k, true);
        assertThat(k.isEhegattengehaltAktiv()).isTrue();
        assertThat(k.getEhegattengehaltErinnerungAb()).isEqualTo("2026-11");

        k.setEhegattengehaltErinnerungAb("2026-03");
        konfiguration.schalte(k, true);
        assertThat(k.getEhegattengehaltErinnerungAb()).isEqualTo("2026-03");

        konfiguration.schalte(k, false);
        konfiguration.schalte(k, true);
        assertThat(k.getEhegattengehaltErinnerungAb()).isEqualTo("2026-11");
    }

    @Test
    void zahlwegWaehlen() {
        KasseEinstellung k = aktiv();
        assertThat(k.getEhegattengehaltZahlweg()).isEqualTo(EhegattengehaltZahlweg.BAR);

        konfiguration.waehleZahlweg(k, "UEBERWEISUNG");
        konfiguration.waehleZahlweg(k, null);
        assertThat(k.getEhegattengehaltZahlweg()).isEqualTo(EhegattengehaltZahlweg.UEBERWEISUNG);

        for (String falsch : new String[] {"", "PAYPAL", "'; DROP TABLE beleg; --", "<script>alert(1)</script>"}) {
            assertThatThrownBy(() -> konfiguration.waehleZahlweg(k, falsch))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Ehegattengehalt: Wähl aus, ob du bar zahlst oder überweist.");
        }
    }

    @Test
    void speichernAusgeschaltetPrueftNichts() {
        KasseEinstellung k = new KasseEinstellung();
        konfiguration.pruefeBeimSpeichern(k);
    }

    @Test
    void pruefungLiefertBetragDesMonats() {
        EhegattengehaltKonfiguration.Pruefung p = konfiguration.pruefe(aktiv(), NOVEMBER);

        assertThat(p.hindernis()).isNull();
        assertThat(p.betrag()).isEqualByComparingTo("603.00");
        assertThat(p.person()).isSameAs(erika);
    }

    @Test
    void pruefungNenntHindernisse() {
        KasseEinstellung ohnePerson = aktiv();
        ohnePerson.setEhegattengehaltMitarbeiter(null);
        assertThat(konfiguration.pruefe(ohnePerson, NOVEMBER).hindernis()).isEqualTo(Hindernis.KEINE_PERSON);

        when(sachkontoRepository.findByNummer("4120")).thenReturn(Optional.empty());
        assertThat(konfiguration.pruefe(aktiv(), NOVEMBER).hindernis()).isEqualTo(Hindernis.LOHNKONTO_FEHLT);

        when(monatslohn.fuer(eq(erika), any())).thenReturn(Optional.empty());
        assertThat(konfiguration.pruefe(aktiv(), NOVEMBER).hindernis()).isEqualTo(Hindernis.KEIN_MONATSLOHN);

        erika.setAktiv(false);
        assertThat(konfiguration.pruefe(aktiv(), NOVEMBER).hindernis()).isEqualTo(Hindernis.PERSON_INAKTIV);
    }

    @Test
    void geloeschtePersonIstInaktiv() {
        KasseEinstellung k = aktiv();
        Mitarbeiter weg = new Mitarbeiter();
        weg.setId(77L);
        k.setEhegattengehaltMitarbeiter(weg);
        assertThat(konfiguration.pruefe(k, NOVEMBER).hindernis()).isEqualTo(Hindernis.PERSON_INAKTIV);
    }

    @Test
    void ansichtNenntPersonUndAktuellenBetrag() {
        EhegattengehaltKonfiguration.Ansicht a = konfiguration.ansicht(aktiv());

        assertThat(a.mitarbeiterId()).isEqualTo(5L);
        assertThat(a.name()).isEqualTo("Erika Musterfrau");
        assertThat(a.betrag()).isEqualByComparingTo("603.00");
    }

    @Test
    void ansichtOhnePersonIstLeer() {
        KasseEinstellung k = new KasseEinstellung();
        EhegattengehaltKonfiguration.Ansicht a = konfiguration.ansicht(k);
        assertThat(a.mitarbeiterId()).isNull();
        assertThat(a.name()).isNull();
        assertThat(a.betrag()).isNull();
    }
}
