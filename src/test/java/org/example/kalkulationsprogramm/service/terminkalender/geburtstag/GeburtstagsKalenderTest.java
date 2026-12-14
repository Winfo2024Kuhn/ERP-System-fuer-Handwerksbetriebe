package org.example.kalkulationsprogramm.service.terminkalender.geburtstag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.SichtBereich;
import org.example.kalkulationsprogramm.domain.Sichtregel;
import org.example.kalkulationsprogramm.dto.kalender.GeburtstagDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.GeburtstagAbfrage;
import org.example.kalkulationsprogramm.repository.GeburtstagAbfrage.Treffer;
import org.example.kalkulationsprogramm.service.sichtregel.SichtBetrachter;
import org.example.kalkulationsprogramm.service.sichtregel.SichtRegeln;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Geburtstage im Kalender: ohne Alter, Jahreswechsel, 29.02., Sichtregeln. Dummy-Daten: Max Mustermann. */
class GeburtstagsKalenderTest {

    private final GeburtstagAbfrage abfrage = mock(GeburtstagAbfrage.class);
    private final SichtRegeln sichtRegeln = mock(SichtRegeln.class);
    private final GeburtstagsKalender kalender = new GeburtstagsKalender(abfrage, sichtRegeln);
    private final SichtBetrachter betrachter = new SichtBetrachter(false, 1L, Set.of(10L));
    private final Map<SichtBereich, Sichtregel> regeln = new EnumMap<>(SichtBereich.class);

    @BeforeEach
    void setUp() {
        when(sichtRegeln.fuer(betrachter)).thenReturn(new SichtRegeln.Sichten(betrachter, regeln));
    }

    private static Treffer mitarbeiter(long id, String name, LocalDate geburtstag) {
        return new Treffer(GeburtstagArt.MITARBEITER, geburtstag, name, null, id, null, null);
    }

    @Test
    void liefertDenTagImAbgefragtenJahr_ohneGeburtsjahr_sortiertNachDatumUndName() {
        when(abfrage.zwischen(1214, 1220)).thenReturn(List.of(
                mitarbeiter(2L, "Max Mustermann", LocalDate.of(1980, 12, 17)),
                new Treffer(GeburtstagArt.KUNDE, LocalDate.of(1975, 12, 15), "Erika Musterfrau", "Muster GmbH",
                        null, 7L, null),
                mitarbeiter(3L, "Anna Mustermann", LocalDate.of(1990, 12, 17))));

        List<GeburtstagDto> liste = kalender.geburtstage(LocalDate.of(2026, 12, 14), LocalDate.of(2026, 12, 20), betrachter);

        assertThat(liste).extracting(GeburtstagDto::datum).containsExactly(
                LocalDate.of(2026, 12, 15), LocalDate.of(2026, 12, 17), LocalDate.of(2026, 12, 17));
        assertThat(liste).extracting(GeburtstagDto::name)
                .containsExactly("Erika Musterfrau", "Anna Mustermann", "Max Mustermann");
        assertThat(liste.get(0)).isEqualTo(new GeburtstagDto(LocalDate.of(2026, 12, 15), "KUNDE", "Erika Musterfrau",
                "Muster GmbH", null, 7L, null));
    }

    @Test
    void jahreswechsel_fragtZweiBereicheAb() {
        when(abfrage.zwischen(1228, 1231)).thenReturn(List.of(mitarbeiter(2L, "Max Mustermann", LocalDate.of(1980, 12, 30))));
        when(abfrage.zwischen(101, 105)).thenReturn(List.of(mitarbeiter(3L, "Anna Mustermann", LocalDate.of(1990, 1, 2))));

        List<GeburtstagDto> liste = kalender.geburtstage(LocalDate.of(2026, 12, 28), LocalDate.of(2027, 1, 5), betrachter);

        assertThat(liste).extracting(GeburtstagDto::datum)
                .containsExactly(LocalDate.of(2026, 12, 30), LocalDate.of(2027, 1, 2));
    }

    @Test
    void schalttag_stehtImNormalJahrAm28Februar() {
        when(abfrage.zwischen(220, 229)).thenReturn(List.of(mitarbeiter(2L, "Max Mustermann", LocalDate.of(1988, 2, 29))));

        assertThat(kalender.geburtstage(LocalDate.of(2027, 2, 20), LocalDate.of(2027, 2, 28), betrachter))
                .extracting(GeburtstagDto::datum).containsExactly(LocalDate.of(2027, 2, 28));
    }

    @Test
    void schalttag_imSchaltjahrAm29Februar_undNichtDoppelt() {
        when(abfrage.zwischen(225, 305)).thenReturn(List.of(mitarbeiter(2L, "Max Mustermann", LocalDate.of(1988, 2, 29))));

        assertThat(kalender.geburtstage(LocalDate.of(2028, 2, 25), LocalDate.of(2028, 3, 5), betrachter))
                .extracting(GeburtstagDto::datum).containsExactly(LocalDate.of(2028, 2, 29));
    }

    @Test
    void sichtregeln_mitarbeiterNurErlaubteAbteilungen_eigenerImmer_kontakteGesperrt() {
        Sichtregel nurBuero = new Sichtregel(SichtBereich.KALENDER_GEBURTSTAG_MITARBEITER);
        nurBuero.setNurAbteilungen(true);
        nurBuero.setAbteilungIds(Set.of(99L));
        regeln.put(SichtBereich.KALENDER_GEBURTSTAG_MITARBEITER, nurBuero);
        Sichtregel kontakte = new Sichtregel(SichtBereich.KALENDER_GEBURTSTAG_KONTAKTE);
        kontakte.setNurAbteilungen(true);
        kontakte.setAbteilungIds(Set.of(99L));
        regeln.put(SichtBereich.KALENDER_GEBURTSTAG_KONTAKTE, kontakte);
        when(abfrage.zwischen(1214, 1220)).thenReturn(List.of(
                mitarbeiter(1L, "Max Mustermann", LocalDate.of(1980, 12, 15)),
                mitarbeiter(2L, "Anna Mustermann", LocalDate.of(1980, 12, 16)),
                new Treffer(GeburtstagArt.LIEFERANT_ANSPRECHPARTNER, LocalDate.of(1970, 12, 17), "Erika Musterfrau",
                        "Muster Stahl GmbH", null, null, 3L)));

        assertThat(kalender.geburtstage(LocalDate.of(2026, 12, 14), LocalDate.of(2026, 12, 20), betrachter))
                .extracting(GeburtstagDto::name).containsExactly("Max Mustermann");
    }

    @Test
    void grenzen() {
        assertThatThrownBy(() -> kalender.geburtstage(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 4, 11), betrachter))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Bitte höchstens 100 Tage auf einmal abfragen.");
        assertThatThrownBy(() -> kalender.geburtstage(LocalDate.of(2026, 2, 2), LocalDate.of(2026, 2, 1), betrachter))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("‚Von‘ darf nicht nach ‚Bis‘ liegen.");
        assertThatThrownBy(() -> kalender.geburtstage(null, LocalDate.of(2026, 2, 1), betrachter))
                .isInstanceOf(UngueltigeEingabeException.class);
        verify(abfrage, never()).zwischen(anyInt(), anyInt());
        // 100 Tage inklusive sind erlaubt
        when(abfrage.zwischen(any(Integer.class), any(Integer.class))).thenReturn(List.of());
        assertThat(kalender.geburtstage(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 4, 10), betrachter)).isEmpty();
    }
}
