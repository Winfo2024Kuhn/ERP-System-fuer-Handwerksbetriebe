package org.example.kalkulationsprogramm.mapper;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.repository.BelegKostenstellenAnteilRepository;
import org.example.kalkulationsprogramm.repository.BelegPositionRepository;
import org.example.kalkulationsprogramm.repository.KostenstelleRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.SachkontoRepository;
import org.example.kalkulationsprogramm.service.BelegVorschlagService;
import org.example.kalkulationsprogramm.service.beleg.BelegListenZusatz;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/** Listenzeilen der Beleg-Seite: alles aus der vorgeladenen Zuordnung, keine Abfrage je Zeile. */
@ExtendWith(MockitoExtension.class)
class BelegMapperTest {

    @Mock private LieferantDokumentRepository lieferantDokumentRepository;
    @Mock private KostenstelleRepository kostenstelleRepository;
    @Mock private SachkontoRepository sachkontoRepository;
    @Mock private BelegPositionRepository belegPositionRepository;
    @Mock private BelegKostenstellenAnteilRepository belegKostenstellenAnteilRepository;
    @Mock private BelegVorschlagService vorschlagService;

    @InjectMocks private BelegMapper mapper;

    @Test
    @DisplayName("Eingangsrechnung aus der vorgeladenen Zuordnung, keine Abfrage je Zeile")
    void nutztVorgeladeneEingangsrechnung() {
        Beleg rechnung = new Beleg();
        rechnung.setId(5L);
        rechnung.setDokumentTyp(LieferantDokumentTyp.RECHNUNG);
        LieferantGeschaeftsdokument g = new LieferantGeschaeftsdokument();
        g.setId(77L);
        g.setBezahlt(true);

        BelegDto.Response r = mapper.toListenDto(rechnung, new BelegListenZusatz(Map.of(5L, g), Map.of(), Map.of()));

        assertThat(r.getEingangsrechnungId()).isEqualTo(77L);
        assertThat(r.getEingangsrechnungBezahlt()).isTrue();
        assertThat(r.getPositionen()).isEmpty();
        assertThat(r.getKostenstellenSplits()).isEmpty();
        verify(lieferantDokumentRepository, never()).findByBelegId(any());
        verify(belegKostenstellenAnteilRepository, never()).findByBelegId(any());
        verifyNoInteractions(vorschlagService);
    }

    @Test
    @DisplayName("Ohne Rechnungs-Typ keine Eingangsrechnung, auch wenn eine vorgeladen ist")
    void ohneRechnungsTyp() {
        Beleg quittung = new Beleg();
        quittung.setId(6L);
        LieferantGeschaeftsdokument g = new LieferantGeschaeftsdokument();
        g.setId(78L);

        BelegDto.Response r = mapper.toListenDto(quittung, new BelegListenZusatz(Map.of(6L, g), Map.of(), Map.of()));

        assertThat(r.getEingangsrechnungId()).isNull();
        verify(lieferantDokumentRepository, never()).findByBelegId(any());
    }

    @Test
    @DisplayName("Bezeichnungen der KI-Vorschläge aus der vorgeladenen Zuordnung, kein findById je Zeile")
    void kiVorschlaegeAusZuordnung() {
        Beleg beleg = new Beleg();
        beleg.setId(8L);
        beleg.setKiVorgeschlagenerKostenstelleId(3L);
        beleg.setKiVorgeschlagenerSachkontoId(4L);
        Beleg unbekannt = new Beleg();
        unbekannt.setId(9L);
        unbekannt.setKiVorgeschlagenerKostenstelleId(30L);
        var zusatz = new BelegListenZusatz(Map.of(), Map.of(3L, "Werkstatt"), Map.of(4L, "Material"));

        BelegDto.Response r = mapper.toListenDto(beleg, zusatz);
        BelegDto.Response ohne = mapper.toListenDto(unbekannt, zusatz);

        assertThat(r.getKiVorgeschlagenerKostenstelleBezeichnung()).isEqualTo("Werkstatt");
        assertThat(r.getKiVorgeschlagenerSachkontoBezeichnung()).isEqualTo("Material");
        assertThat(ohne.getKiVorgeschlagenerKostenstelleId()).isEqualTo(30L);
        assertThat(ohne.getKiVorgeschlagenerKostenstelleBezeichnung()).isNull();
        assertThat(ohne.getKiVorgeschlagenerSachkontoBezeichnung()).isNull();
        verify(kostenstelleRepository, never()).findById(any());
        verify(sachkontoRepository, never()).findById(any());
    }
}
