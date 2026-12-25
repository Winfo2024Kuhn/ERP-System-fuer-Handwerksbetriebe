package org.example.kalkulationsprogramm.mapper;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.repository.BelegPositionRepository;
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
    @Mock private SachkontoRepository sachkontoRepository;
    @Mock private BelegPositionRepository belegPositionRepository;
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

        BelegDto.Response r = mapper.toListenDto(rechnung, new BelegListenZusatz(Map.of(5L, g), Map.of()));

        assertThat(r.getEingangsrechnungId()).isEqualTo(77L);
        assertThat(r.getEingangsrechnungBezahlt()).isTrue();
        assertThat(r.getPositionen()).isEmpty();
        verify(lieferantDokumentRepository, never()).findByBelegId(any());
        verifyNoInteractions(vorschlagService);
    }

    @Test
    @DisplayName("Bezeichnungen der KI-Vorschläge aus der vorgeladenen Zuordnung, kein findById je Zeile")
    void kiVorschlaegeAusZuordnung() {
        Beleg beleg = new Beleg();
        beleg.setId(8L);
        beleg.setKiVorgeschlagenerSachkontoId(4L);
        Beleg unbekannt = new Beleg();
        unbekannt.setId(9L);
        unbekannt.setKiVorgeschlagenerSachkontoId(30L);
        var zusatz = new BelegListenZusatz(Map.of(), Map.of(4L, "Material"));

        BelegDto.Response r = mapper.toListenDto(beleg, zusatz);
        BelegDto.Response ohne = mapper.toListenDto(unbekannt, zusatz);

        assertThat(r.getKiVorgeschlagenerSachkontoBezeichnung()).isEqualTo("Material");
        assertThat(ohne.getKiVorgeschlagenerSachkontoId()).isEqualTo(30L);
        assertThat(ohne.getKiVorgeschlagenerSachkontoBezeichnung()).isNull();
        verify(sachkontoRepository, never()).findById(any());
    }
}
