package org.example.kalkulationsprogramm.service.nummern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;

import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.junit.jupiter.api.Test;

/**
 * Mitgelieferte Auftragsnummer JJJJ/MM/NNNCC. Diese Tests beschreiben das Verhalten von vor Issue #519 und
 * kamen unverändert aus {@code ProjektManagementServiceTest}: Die Nummernfolge darf sich nicht ändern.
 */
class StandardAuftragsnummerTest {

    private final ProjektRepository projektRepository = mock(ProjektRepository.class);
    private final StandardAuftragsnummer nummern = new TestNummern(projektRepository,
            mock(AusgangsGeschaeftsDokumentRepository.class), mock(AnfrageRepository.class)).standard;

    @Test
    void neuerKundeOhneVorAuftraege_startetMitErstemSlotUndCcNull() {
        LocalDate datum = LocalDate.of(2026, 5, 20);
        when(projektRepository.findAuftragsnummernByKundeAndYearPrefix(42L, "2026/"))
                .thenReturn(List.of());
        when(projektRepository.findAuftragsnummernByYearPrefix("2026/"))
                .thenReturn(List.of());
        when(projektRepository.existsByAuftragsnummer("2026/05/00100")).thenReturn(false);

        String nummer = nummern.ermittle(datum, 42L).auftragsnummer();

        assertEquals("2026/05/00100", nummer);
    }

    @Test
    void bestehenderKundeImSelbenJahr_behaeltSlotUndZaehltCcHoch() {
        LocalDate datum = LocalDate.of(2026, 5, 20);
        when(projektRepository.findAuftragsnummernByKundeAndYearPrefix(42L, "2026/"))
                .thenReturn(List.of("2026/01/00100"));
        when(projektRepository.existsByAuftragsnummer("2026/05/00101")).thenReturn(false);

        String nummer = nummern.ermittle(datum, 42L).auftragsnummer();

        assertEquals("2026/05/00101", nummer);
    }

    @Test
    void neuerKundeBeiBelegtenSlots_vergibtNaechstenFreienSlot() {
        LocalDate datum = LocalDate.of(2026, 5, 20);
        when(projektRepository.findAuftragsnummernByKundeAndYearPrefix(43L, "2026/"))
                .thenReturn(List.of());
        when(projektRepository.findAuftragsnummernByYearPrefix("2026/"))
                .thenReturn(List.of("2026/01/00100", "2026/05/00101"));
        when(projektRepository.existsByAuftragsnummer("2026/05/00200")).thenReturn(false);

        String nummer = nummern.ermittle(datum, 43L).auftragsnummer();

        assertEquals("2026/05/00200", nummer);
    }

    @Test
    void ohneKundeId_faelltAufAlteFortlaufendeNummerZurueck() {
        LocalDate datum = LocalDate.of(2026, 5, 20);
        when(projektRepository.findAuftragsnummernByPrefix("2026/05/"))
                .thenReturn(List.of());

        String nummer = nummern.ermittle(datum, null).auftragsnummer();

        assertEquals("2026/05/00001", nummer);
    }

    @Test
    void ccUeberlauf_faelltAufAlteFortlaufendeNummerZurueck() {
        LocalDate datum = LocalDate.of(2026, 5, 20);
        when(projektRepository.findAuftragsnummernByKundeAndYearPrefix(42L, "2026/"))
                .thenReturn(List.of("2026/01/00199"));
        when(projektRepository.findAuftragsnummernByPrefix("2026/05/"))
                .thenReturn(List.of("2026/05/00050"));

        String nummer = nummern.ermittle(datum, 42L).auftragsnummer();

        assertEquals("2026/05/00051", nummer);
    }

    @Test
    void kollidierendeNummer_faelltAufAlteFortlaufendeNummerZurueck() {
        LocalDate datum = LocalDate.of(2026, 5, 20);
        when(projektRepository.findAuftragsnummernByKundeAndYearPrefix(42L, "2026/"))
                .thenReturn(List.of());
        when(projektRepository.findAuftragsnummernByYearPrefix("2026/"))
                .thenReturn(List.of());
        when(projektRepository.existsByAuftragsnummer("2026/05/00100")).thenReturn(true);
        when(projektRepository.findAuftragsnummernByPrefix("2026/05/"))
                .thenReturn(List.of("2026/05/00100"));

        String nummer = nummern.ermittle(datum, 42L).auftragsnummer();

        assertEquals("2026/05/00101", nummer);
    }

    @Test
    void nnnUeberlauf_faelltAufAlteFortlaufendeNummerZurueck() {
        LocalDate datum = LocalDate.of(2026, 5, 20);
        when(projektRepository.findAuftragsnummernByKundeAndYearPrefix(99L, "2026/"))
                .thenReturn(List.of());
        when(projektRepository.findAuftragsnummernByYearPrefix("2026/"))
                .thenReturn(List.of("2026/01/99900"));
        when(projektRepository.findAuftragsnummernByPrefix("2026/05/"))
                .thenReturn(List.of("2026/05/00010"));

        String nummer = nummern.ermittle(datum, 99L).auftragsnummer();

        assertEquals("2026/05/00011", nummer);
    }

    @Test
    void ignoriertNichtParsbareBestandsnummern() {
        LocalDate datum = LocalDate.of(2026, 5, 20);
        // Bestandsdaten in unerwarteten Formaten dürfen die Slot-Vergabe nicht stören.
        when(projektRepository.findAuftragsnummernByKundeAndYearPrefix(42L, "2026/"))
                .thenReturn(List.of());
        when(projektRepository.findAuftragsnummernByYearPrefix("2026/"))
                .thenReturn(List.of("2026/01/ABCDE", "2026/01/1234", "2026/01/00200"));
        when(projektRepository.existsByAuftragsnummer("2026/05/00300")).thenReturn(false);

        String nummer = nummern.ermittle(datum, 42L).auftragsnummer();

        assertEquals("2026/05/00300", nummer);
    }

    @Test
    void kundeMitAbweichendenSlots_nimmtSlotDerHoechstenNummer() {
        LocalDate datum = LocalDate.of(2026, 5, 20);
        // Repository liefert absteigend sortiert. Weichen die Slots eines Kunden voneinander ab
        // (z.B. weil eine Nummer von Hand vergeben wurde), muss die höchste gewinnen — sonst
        // springt der Vorschlag je nach DB-Reihenfolge zwischen den Slots.
        when(projektRepository.findAuftragsnummernByKundeAndYearPrefix(42L, "2026/"))
                .thenReturn(List.of("2026/03/01201", "2026/01/00700"));
        when(projektRepository.existsByAuftragsnummer("2026/05/01202")).thenReturn(false);

        String nummer = nummern.ermittle(datum, 42L).auftragsnummer();

        assertEquals("2026/05/01202", nummer);
    }

    @Test
    void vorschlag_neuerKunde_liefertHerleitungFuerHinweistext() {
        LocalDate datum = LocalDate.of(2026, 5, 20);
        when(projektRepository.findAuftragsnummernByKundeAndYearPrefix(42L, "2026/"))
                .thenReturn(List.of());
        when(projektRepository.findAuftragsnummernByYearPrefix("2026/"))
                .thenReturn(List.of("2026/01/00100"));
        when(projektRepository.existsByAuftragsnummer("2026/05/00200")).thenReturn(false);

        var vorschlag = nummern.ermittle(datum, 42L);

        assertEquals("2026/05/00200", vorschlag.auftragsnummer());
        assertTrue(vorschlag.kundenLogik());
        assertTrue(vorschlag.neuerKundeImJahr());
        assertEquals(2, vorschlag.kundenSlot());
        assertEquals(1, vorschlag.auftragImJahr());
    }

    @Test
    void vorschlag_bestandskunde_zaehltAuftragImJahrHoch() {
        LocalDate datum = LocalDate.of(2026, 5, 20);
        when(projektRepository.findAuftragsnummernByKundeAndYearPrefix(42L, "2026/"))
                .thenReturn(List.of("2026/03/00701", "2026/01/00700"));
        when(projektRepository.existsByAuftragsnummer("2026/05/00702")).thenReturn(false);

        var vorschlag = nummern.ermittle(datum, 42L);

        assertEquals("2026/05/00702", vorschlag.auftragsnummer());
        assertTrue(vorschlag.kundenLogik());
        assertFalse(vorschlag.neuerKundeImJahr());
        assertEquals(7, vorschlag.kundenSlot());
        // Zwei Aufträge vorhanden → das hier ist der dritte.
        assertEquals(3, vorschlag.auftragImJahr());
    }

    @Test
    void vorschlag_ohneKunde_meldetKeineKundenlogik() {
        LocalDate datum = LocalDate.of(2026, 5, 20);
        when(projektRepository.findAuftragsnummernByPrefix("2026/05/"))
                .thenReturn(List.of());

        var vorschlag = nummern.ermittle(datum, null);

        assertEquals("2026/05/00001", vorschlag.auftragsnummer());
        assertFalse(vorschlag.kundenLogik());
        assertEquals(0, vorschlag.kundenSlot());
        assertEquals(0, vorschlag.auftragImJahr());
    }

    /**
     * Feste Erwartungswerte aus dem alten Code: {@code ermittleKundenAuftragsnummer} aus dem
     * {@code ProjektManagementService} von vor Issue #519 (Stand 727f81236) hat genau diese Folge geliefert,
     * mit demselben Bestand und in derselben Reihenfolge angelegt. Dabei sind Monats- und Jahreswechsel,
     * Nachträge in alte Monate, Bestandsnummern ohne Kundenzahl und der 100. Auftrag eines Kunden.
     */
    @Test
    void ganzeFolgeWieVorDemUmbau() {
        TestNummern t = new TestNummern();
        t.auftrag("2025/11/00007", 9);
        t.auftrag("2025/12/04102", 3);
        t.auftrag("2026/01/00003", 8);
        t.auftrag("2026/02/01298", 5);
        String folge = """
                2025-12-30,1,2025/12/04200
                2025-12-30,3,2025/12/04103
                2025-12-31,1,2025/12/04201
                2025-12-31,2,2025/12/04300
                2025-12-31,-,2025/12/04301
                2026-01-01,1,2026/01/01300
                2026-01-02,2,2026/01/01400
                2026-01-02,1,2026/01/01301
                2026-01-15,8,2026/01/00004
                2026-01-15,-,2026/01/01401
                2026-01-31,3,2026/01/01500
                2026-02-01,1,2026/02/01302
                2026-02-01,5,2026/02/01299
                2026-02-02,5,2026/02/01303
                2026-02-04,4,2026/02/01600
                2026-03-01,5,2026/03/00001
                2026-03-01,1,2026/03/01303
                2026-01-31,2,2026/01/01501
                2026-12-31,4,2026/12/01601
                2027-01-01,4,2027/01/00100
                2027-01-01,1,2027/01/00200
                2027-01-01,2,2027/01/00300
                2027-02-28,1,2027/02/00201
                2026-12-31,1,2026/12/01304
                """;
        for (String zeile : folge.lines().toList()) {
            String[] teile = zeile.split(",");
            Long kunde = "-".equals(teile[1]) ? null : Long.valueOf(teile[1]);
            String nummer = t.standard.ermittle(LocalDate.parse(teile[0]), kunde).auftragsnummer();
            assertEquals(teile[2], nummer, zeile);
            t.auftrag(nummer, kunde == null ? -1 : kunde);
        }
    }
}
