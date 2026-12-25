package org.example.kalkulationsprogramm.service;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.Sachkonto;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.SachkontoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BelegVorschlagServiceTest {
    @Mock private BelegRepository belegRepository;
    @Mock private SachkontoRepository sachkontoRepository;
    private BelegVorschlagService service;
    private Beleg beleg;
    private Lieferanten lieferant;

    @BeforeEach
    void setUp() {
        service = new BelegVorschlagService(belegRepository, sachkontoRepository);
        beleg = new Beleg();
        beleg.setId(42L);
        lieferant = new Lieferanten();
        lieferant.setId(7L);
        lieferant.setLieferantenname("Musterbaustoffe GmbH");
        beleg.setLieferant(lieferant);
    }

    @Test
    void kiHatVorrangVorHistorie() {
        beleg.setKiVorgeschlagenerSachkontoId(1L);
        beleg.setKiKostenkontoBegruendung("Material für die Baustelle");
        when(sachkontoRepository.findById(1L)).thenReturn(Optional.of(konto(1L, true)));

        var vorschlag = service.sachkonto(beleg);

        assertThat(vorschlag.id()).isEqualTo(1L);
        assertThat(vorschlag.nummer()).isEqualTo("4980");
        assertThat(vorschlag.quelle()).isEqualTo(BelegVorschlagService.Quelle.KI);
        assertThat(vorschlag.begruendung()).contains("Die KI schlägt das vor", "Material");
        verifyNoInteractions(belegRepository);
    }

    @Test
    void historieLiefertDasHaeufigsteKontoDerLetztenZwanzig() {
        historie(konto(1L, true), konto(2L, true), konto(2L, true));

        var vorschlag = service.sachkonto(beleg);

        assertThat(vorschlag.id()).isEqualTo(2L);
        assertThat(vorschlag.quelle()).isEqualTo(BelegVorschlagService.Quelle.HISTORIE);
        assertThat(vorschlag.begruendung())
                .isEqualTo("Bei Musterbaustoffe GmbH hast du zuletzt 2-mal dieses Konto genommen.");
        verify(belegRepository, times(1)).findLetzteGepruefteByLieferant(7L, 42L, PageRequest.of(0, 20));
    }

    @Test
    void beiGleichstandGewinntDasJuengste() {
        historie(konto(2L, true), konto(1L, true), konto(1L, true), konto(2L, true));
        assertThat(service.sachkonto(beleg).id()).isEqualTo(2L);
    }

    @Test
    void deaktiviertesKiKontoFaelltAufAktiveHistorieZurueck() {
        beleg.setKiVorgeschlagenerSachkontoId(1L);
        when(sachkontoRepository.findById(1L)).thenReturn(Optional.of(konto(1L, false)));
        historie(konto(1L, false), null, konto(2L, true));

        assertThat(service.sachkonto(beleg).id()).isEqualTo(2L);
    }

    @Test
    void geloeschtesKiKontoOhneHistorieBleibtLeer() {
        beleg.setKiVorgeschlagenerSachkontoId(1L);
        assertThat(service.sachkonto(beleg)).isNull();
    }

    @Test
    void ohneLieferantBleibtNurDerKiVorschlagMitOptionalerBegruendung() {
        beleg.setLieferant(null);
        assertThat(service.sachkonto(beleg)).isNull();
        beleg.setKiVorgeschlagenerSachkontoId(1L);
        beleg.setKiKostenkontoBegruendung("  ");
        when(sachkontoRepository.findById(1L)).thenReturn(Optional.of(konto(1L, true)));

        assertThat(service.sachkonto(beleg).begruendung()).isEqualTo("Die KI schlägt das vor.");
        verifyNoInteractions(belegRepository);
    }

    private void historie(Sachkonto... konten) {
        List<Beleg> belege = Arrays.stream(konten).map(k -> {
            Beleg b = new Beleg();
            b.setSachkonto(k);
            return b;
        }).toList();
        when(belegRepository.findLetzteGepruefteByLieferant(7L, 42L, PageRequest.of(0, 20))).thenReturn(belege);
    }

    private static Sachkonto konto(Long id, boolean aktiv) {
        var konto = new Sachkonto();
        konto.setId(id);
        konto.setNummer("4980");
        konto.setBezeichnung("Betriebsbedarf");
        konto.setAktiv(aktiv);
        return konto;
    }
}
