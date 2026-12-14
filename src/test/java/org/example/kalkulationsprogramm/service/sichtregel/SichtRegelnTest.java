package org.example.kalkulationsprogramm.service.sichtregel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.SichtBereich;
import org.example.kalkulationsprogramm.domain.Sichtregel;
import org.example.kalkulationsprogramm.repository.SichtregelRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** „Alle / nur diese Abteilungen“ samt Admin, Geschäftsführung und „man selbst“. */
@ExtendWith(MockitoExtension.class)
class SichtRegelnTest {

    private static final Long MAX = 1L;
    private static final Long ERIKA = 2L;
    private static final Long BUERO = 10L;
    private static final Long MONTAGE = 20L;

    @Mock
    private SichtregelRepository repository;

    @InjectMocks
    private SichtRegeln sichtRegeln;

    private static Sichtregel regel(SichtBereich bereich, boolean nurAbteilungen, Long... abteilungen) {
        Sichtregel r = new Sichtregel(bereich);
        r.setNurAbteilungen(nurAbteilungen);
        r.setAbteilungIds(Set.of(abteilungen));
        return r;
    }

    private SichtRegeln.Sichten sichtenFuer(SichtBetrachter betrachter, Sichtregel... regeln) {
        when(repository.findAll()).thenReturn(List.of(regeln));
        return sichtRegeln.fuer(betrachter);
    }

    @Test
    void regelAlle_jederSiehtEs() {
        SichtRegeln.Sichten s = sichtenFuer(new SichtBetrachter(false, MAX, Set.of()),
                regel(SichtBereich.KALENDER_URLAUB, false));
        assertThat(s.darfSehen(SichtBereich.KALENDER_URLAUB, ERIKA)).isTrue();
    }

    @Test
    void nurAbteilungen_inDerAbteilung_siehtEs() {
        SichtRegeln.Sichten s = sichtenFuer(new SichtBetrachter(false, MAX, Set.of(MONTAGE, BUERO)),
                regel(SichtBereich.KALENDER_KRANKHEIT, true, BUERO));
        assertThat(s.darfSehen(SichtBereich.KALENDER_KRANKHEIT, ERIKA)).isTrue();
    }

    @Test
    void nurAbteilungen_andereAbteilung_siehtEsNicht() {
        SichtRegeln.Sichten s = sichtenFuer(new SichtBetrachter(false, MAX, Set.of(MONTAGE)),
                regel(SichtBereich.KALENDER_KRANKHEIT, true, BUERO));
        assertThat(s.darfSehen(SichtBereich.KALENDER_KRANKHEIT, ERIKA)).isFalse();
    }

    @Test
    void nurAbteilungen_ohneAbteilung_siehtEsNicht() {
        SichtRegeln.Sichten s = sichtenFuer(new SichtBetrachter(false, MAX, Set.of()),
                regel(SichtBereich.KALENDER_KRANKHEIT, true));
        assertThat(s.darfSehen(SichtBereich.KALENDER_KRANKHEIT, ERIKA)).isFalse();
    }

    @Test
    void adminOderGeschaeftsfuehrung_sehenAlles() {
        SichtRegeln.Sichten s = sichtenFuer(new SichtBetrachter(true, null, Set.of()),
                regel(SichtBereich.KALENDER_KRANKHEIT, true));
        assertThat(s.darfSehen(SichtBereich.KALENDER_KRANKHEIT, ERIKA)).isTrue();
    }

    @Test
    void eigeneEintraege_siehtManImmer() {
        SichtRegeln.Sichten s = sichtenFuer(new SichtBetrachter(false, MAX, Set.of()),
                regel(SichtBereich.KALENDER_KRANKHEIT, true));
        assertThat(s.darfSehen(SichtBereich.KALENDER_KRANKHEIT, MAX)).isTrue();
    }

    @Test
    void ohneBetroffenen_zaehltNurDieRegel() {
        SichtRegeln.Sichten s = sichtenFuer(new SichtBetrachter(false, null, Set.of()),
                regel(SichtBereich.KALENDER_GEBURTSTAG_KONTAKTE, true, BUERO));
        assertThat(s.darfSehen(SichtBereich.KALENDER_GEBURTSTAG_KONTAKTE, null)).isFalse();
    }

    @Test
    void ohneGespeicherteRegel_giltDerStandardDesBereichs() {
        SichtRegeln.Sichten s = sichtenFuer(new SichtBetrachter(false, MAX, Set.of(BUERO)));
        assertThat(s.darfSehen(SichtBereich.KALENDER_URLAUB, ERIKA)).isTrue();
        // Gesundheitsdaten: ohne Regel nie für alle.
        assertThat(s.darfSehen(SichtBereich.KALENDER_KRANKHEIT, ERIKA)).isFalse();
    }

    @Test
    void niemand_siehtNurBereicheFuerAlle() {
        SichtRegeln.Sichten s = sichtenFuer(SichtBetrachter.NIEMAND,
                regel(SichtBereich.KALENDER_URLAUB, false), regel(SichtBereich.KALENDER_KRANKHEIT, true, BUERO));
        assertThat(s.darfSehen(SichtBereich.KALENDER_URLAUB, ERIKA)).isTrue();
        assertThat(s.darfSehen(SichtBereich.KALENDER_KRANKHEIT, ERIKA)).isFalse();
    }
}
