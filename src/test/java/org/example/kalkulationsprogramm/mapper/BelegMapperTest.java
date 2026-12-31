package org.example.kalkulationsprogramm.mapper;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegAnhang;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.repository.BelegAnhangRepository;
import org.example.kalkulationsprogramm.repository.BelegPositionRepository;
import org.example.kalkulationsprogramm.service.BelegVorschlagService;
import org.example.kalkulationsprogramm.service.beleg.BelegListenZusatz;
import org.example.kalkulationsprogramm.service.beleg.BelegPlatz;
import org.example.kalkulationsprogramm.service.beleg.BelegZusatzLader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Zeilen und Einzelsicht der Beleg-Seiten: Listen nehmen alles aus der vorgeladenen Zuordnung. */
@ExtendWith(MockitoExtension.class)
class BelegMapperTest {

    @Mock private BelegPositionRepository belegPositionRepository;
    @Mock private BelegVorschlagService vorschlagService;
    @Mock private BelegZusatzLader zusatzLader;
    @Mock private BelegAnhangRepository anhangRepository;

    @InjectMocks private BelegMapper mapper;

    private static Beleg beleg(long id) {
        Beleg beleg = new Beleg();
        beleg.setId(id);
        return beleg;
    }

    @Test
    @DisplayName("Listenzeile: Eingangsrechnung, Platz und Zuordnung vorgeladen, keine Abfrage je Zeile")
    void listenzeileOhneAbfragen() {
        Beleg rechnung = beleg(5);
        rechnung.setDokumentTyp(LieferantDokumentTyp.RECHNUNG);
        LieferantGeschaeftsdokument g = new LieferantGeschaeftsdokument();
        g.setId(77L);
        g.setBezahlt(true);

        BelegDto.Response r = mapper.toListenDto(rechnung, new BelegListenZusatz(Map.of(5L, g), Map.of(),
                Map.of(5L, BelegPlatz.RECHNUNGEN), Map.of(), Map.of(),
                Map.of(5L, new BelegDto.Zuordnung(3L, "Balkongeländer", null, null, 1))));

        assertThat(r.getEingangsrechnungId()).isEqualTo(77L);
        assertThat(r.getEingangsrechnungBezahlt()).isTrue();
        assertThat(r.getSeite()).isEqualTo("BELEGE");
        assertThat(r.getPlatz()).isEqualTo("RECHNUNGEN");
        assertThat(r.getZuordnung().projektName()).isEqualTo("Balkongeländer");
        assertThat(r.getPositionen()).isEmpty();
        assertThat(r.getAnhaenge()).isEmpty();
        verifyNoInteractions(vorschlagService, zusatzLader, anhangRepository, belegPositionRepository);
    }

    @Test
    @DisplayName("Bezeichnungen der KI-Vorschläge aus der vorgeladenen Zuordnung")
    void kiVorschlaegeAusZuordnung() {
        Beleg beleg = beleg(8);
        beleg.setKiVorgeschlagenerSachkontoId(4L);
        Beleg unbekannt = beleg(9);
        unbekannt.setKiVorgeschlagenerSachkontoId(30L);
        var zusatz = new BelegListenZusatz(Map.of(), Map.of(4L, "Material"),
                Map.of(8L, BelegPlatz.KASSENBONS, 9L, BelegPlatz.KASSENBONS), Map.of(), Map.of(), Map.of());

        BelegDto.Response r = mapper.toListenDto(beleg, zusatz);
        BelegDto.Response ohne = mapper.toListenDto(unbekannt, zusatz);

        assertThat(r.getKiVorgeschlagenerSachkontoBezeichnung()).isEqualTo("Material");
        assertThat(ohne.getKiVorgeschlagenerSachkontoId()).isEqualTo(30L);
        assertThat(ohne.getKiVorgeschlagenerSachkontoBezeichnung()).isNull();
    }

    @Test
    @DisplayName("Einzelsicht: mit Anhängen, bar gehört auf die Seite Kasse")
    void einzelsichtMitAnhaengen() {
        Beleg beleg = beleg(6);
        beleg.setBelegKategorie(BelegKategorie.KASSE_AUSGABE);
        BelegAnhang anhang = new BelegAnhang();
        anhang.setId(2L);
        anhang.setOriginalDateiname("quittung-unterschrieben.jpg");
        anhang.setMimeType("image/jpeg");
        when(zusatzLader.lade(List.of(beleg))).thenReturn(
                new BelegListenZusatz(Map.of(), Map.of(), Map.of(6L, BelegPlatz.KASSE), Map.of(), Map.of(), Map.of()));
        when(anhangRepository.findByBelegIdOrderByIdAsc(6L)).thenReturn(List.of(anhang));

        BelegDto.Response r = mapper.toDto(beleg);

        assertThat(r.getSeite()).isEqualTo("KASSE");
        assertThat(r.getPlatz()).isEqualTo("KASSE");
        assertThat(r.getZuordnung()).isNull();
        assertThat(r.getAnhaenge()).singleElement()
                .satisfies(a -> assertThat(a.dateiname()).isEqualTo("quittung-unterschrieben.jpg"));
    }
}
