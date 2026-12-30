package org.example.kalkulationsprogramm.service.bestelluebersicht;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentenKette;
import org.example.kalkulationsprogramm.repository.LieferantDokumentErsetzungRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentPositionRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentProjektAnteilRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.VergangeneKettenRepositoryErweiterung.Kette;
import org.example.kalkulationsprogramm.repository.VergangeneKettenRepositoryErweiterung.Mitglied;
import org.example.kalkulationsprogramm.repository.VergangeneKettenRepositoryErweiterung.Verknuepfung;
import org.example.kalkulationsprogramm.service.bestelluebersicht.VergangeneBestellungenService.Filter;
import org.example.kalkulationsprogramm.service.fassung.FassungsKennzeichen;
import org.example.kalkulationsprogramm.service.wareneingang.LieferungsstandKennzeichen;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

/**
 * Löscht jemand Belege, während die Seite geladen wird, sehen die Abfragen verschiedene Stände. Alles andere prüft
 * {@code VergangeneKettenTestfaelle} an echten Datenbanken.
 */
@ExtendWith(MockitoExtension.class)
class VergangeneBestellungenServiceTest {

    private static final Set<LieferantDokumentTyp> ALLE = EnumSet.allOf(LieferantDokumentTyp.class);
    private static final PageRequest SEITE = PageRequest.of(0, 25);

    @Mock LieferantDokumentRepository dokumentRepository;
    @Mock LieferantDokumentProjektAnteilRepository anteilRepository;
    @Mock LieferantDokumentPositionRepository positionRepository;
    @Mock LieferantDokumentErsetzungRepository ersetzungRepository;
    private VergangeneBestellungenService service;

    @BeforeEach
    void setUp() {
        service = new VergangeneBestellungenService(dokumentRepository, anteilRepository,
                new PositionenZaehler(positionRepository), mock(LieferungsstandKennzeichen.class),
                new FassungsKennzeichen(ersetzungRepository));
        when(dokumentRepository.findeVergangeneKetten(any(), any())).thenReturn(
                new PageImpl<>(List.of(new Kette(1L, true, true), new Kette(5L, false, true)), SEITE, 2));
    }

    @Test
    @DisplayName("Ein Beleg fehlt inzwischen: Die Kette kommt mit den übrigen")
    void belegGeloescht() {
        mitglieder(new Mitglied(1L, 1L), new Mitglied(1L, 2L), new Mitglied(5L, 5L));
        geladen(1L, 5L);
        when(dokumentRepository.findeVerknuepfungenZwischen(anyCollection()))
                .thenReturn(List.of(new Verknuepfung(2L, 1L)));

        Seite<DokumentenKette> seite = service.lade(ALLE, Filter.OHNE, SEITE);

        assertThat(seite.eintraege()).extracting(DokumentenKette::id).containsExactly("1", "5");
        assertThat(seite.eintraege().getFirst().dokumente()).extracting(d -> d.id).containsExactly(1L);
        assertThat(seite.eintraege().getFirst().verbindungen()).isEmpty();
    }

    @Test
    @DisplayName("Alle Belege einer Kette fehlen inzwischen: Die Kette fällt weg, die anderen bleiben")
    void alleBelegeGeloescht() {
        mitglieder(new Mitglied(1L, 1L), new Mitglied(1L, 2L), new Mitglied(5L, 5L));
        geladen(5L);

        assertThat(service.lade(ALLE, Filter.OHNE, SEITE).eintraege())
                .extracting(DokumentenKette::id).containsExactly("5");
    }

    @Test
    @DisplayName("Schon die Suche nach den Belegen findet die Kette nicht mehr")
    void ketteOhneMitglieder() {
        mitglieder(new Mitglied(5L, 5L));
        geladen(5L);

        assertThat(service.lade(ALLE, Filter.OHNE, SEITE).eintraege())
                .extracting(DokumentenKette::id).containsExactly("5");
    }

    @Test
    @DisplayName("Alles weg: leere Liste statt Fehler")
    void allesGeloescht() {
        mitglieder();

        assertThat(service.lade(ALLE, Filter.OHNE, SEITE).eintraege()).isEmpty();
    }

    private void mitglieder(Mitglied... mitglieder) {
        when(dokumentRepository.findeKettenMitglieder(anyCollection(), any())).thenReturn(List.of(mitglieder));
    }

    private void geladen(Long... ids) {
        when(dokumentRepository.findFuerBestelluebersicht(anyCollection())).thenReturn(List.of(ids).stream().map(id -> {
            LieferantDokument d = new LieferantDokument();
            d.setId(id);
            d.setTyp(LieferantDokumentTyp.RECHNUNG);
            return d;
        }).toList());
    }
}
