package org.example.kalkulationsprogramm.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.repository.LieferantDokumentProjektAnteilRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * GET /api/bestellungen-uebersicht/zuordnungen/{id}: Der Dialog lädt hieraus die
 * Zuordnung und speichert sie unverändert zurück. Fehlt die Streckung in der
 * Antwort, überschreibt das Speichern eine gesetzte Streckung (z. B. 3 Jahre) mit 1.
 */
class BestellungsUebersichtControllerZuordnungenLadenTest {

    private LieferantGeschaeftsdokumentRepository geschaeftsdokumentRepository;
    private LieferantDokumentProjektAnteilRepository projektAnteilRepository;
    private BestellungsUebersichtController controller;

    @BeforeEach
    void setUp() {
        geschaeftsdokumentRepository = mock(LieferantGeschaeftsdokumentRepository.class);
        projektAnteilRepository = mock(LieferantDokumentProjektAnteilRepository.class);
        LieferantDokumentZugriffService zugriffService = mock(LieferantDokumentZugriffService.class);
        when(zugriffService.sichtbareTypen(any(), any()))
                .thenReturn(Optional.of(EnumSet.allOf(LieferantDokumentTyp.class)));
        controller = new BestellungsUebersichtController(
                mock(org.example.kalkulationsprogramm.repository.LieferantDokumentRepository.class),
                geschaeftsdokumentRepository,
                projektAnteilRepository,
                mock(org.example.kalkulationsprogramm.repository.KostenstelleRepository.class),
                mock(org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository.class),
                mock(org.example.kalkulationsprogramm.repository.BelegRepository.class),
                mock(org.example.kalkulationsprogramm.repository.BelegKostenstellenAnteilRepository.class),
                mock(org.example.kalkulationsprogramm.service.beleg.BelegZugriff.class),
                mock(org.example.kalkulationsprogramm.service.BelegAuditService.class),
                mock(org.example.kalkulationsprogramm.service.RechnungsVorschlagService.class),
                mock(org.example.kalkulationsprogramm.service.KettenVorschlagService.class),
                mock(org.example.kalkulationsprogramm.service.LieferantDokumentService.class),
                mock(org.example.kalkulationsprogramm.service.BestellungsUebersichtService.class),
                mock(org.example.kalkulationsprogramm.service.LieferantDokumentZuordnungService.class),
                zugriffService);
    }

    @Test
    void liefertGespeicherteStreckungMit() {
        LieferantDokument dokument = new LieferantDokument();
        dokument.setId(10L);
        dokument.setTyp(LieferantDokumentTyp.RECHNUNG);
        LieferantGeschaeftsdokument gd = new LieferantGeschaeftsdokument();
        gd.setId(10L);
        gd.setDokument(dokument);
        dokument.setGeschaeftsdaten(gd);

        Kostenstelle ks = new Kostenstelle();
        ks.setId(5L);
        ks.setBezeichnung("Zertifizierung");
        LieferantDokumentProjektAnteil anteil = new LieferantDokumentProjektAnteil();
        anteil.setId(1L);
        anteil.setDokument(dokument);
        anteil.setKostenstelle(ks);
        anteil.setProzent(100);
        anteil.setBerechneterBetrag(new BigDecimal("3000.00"));
        anteil.setStreckungJahre(3);
        anteil.setStreckungStartJahr(2026);

        when(geschaeftsdokumentRepository.findById(10L)).thenReturn(Optional.of(gd));
        when(projektAnteilRepository.findByDokumentId(10L)).thenReturn(List.of(anteil));

        var antwort = controller.getZuordnungen(10L, null, null).getBody();

        assertThat(antwort).hasSize(1);
        assertThat(antwort.get(0).streckungJahre).isEqualTo(3);
        assertThat(antwort.get(0).streckungStartJahr).isEqualTo(2026);
        assertThat(antwort.get(0).kostenstelleId).isEqualTo(5L);
    }
}
