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
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.Projekt;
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
        // Kostenstellen haben keine Projektangaben
        assertThat(antwort.get(0).projektAuftragsnummer).isNull();
        assertThat(antwort.get(0).projektKunde).isNull();
    }

    @Test
    void liefertAuftragsnummerUndKundeDesProjekts() {
        LieferantDokument dokument = new LieferantDokument();
        dokument.setId(11L);
        dokument.setTyp(LieferantDokumentTyp.RECHNUNG);
        LieferantGeschaeftsdokument gd = new LieferantGeschaeftsdokument();
        gd.setId(11L);
        gd.setDokument(dokument);
        dokument.setGeschaeftsdaten(gd);

        Kunde kunde = new Kunde();
        kunde.setName("Max Mustermann");
        Projekt projekt = new Projekt();
        projekt.setId(7L);
        projekt.setBauvorhaben("Handlauf Außenbereich");
        projekt.setAuftragsnummer("2026/11/09600");
        projekt.setKundenId(kunde);
        Projekt ohneAngaben = new Projekt();
        ohneAngaben.setId(8L);
        ohneAngaben.setBauvorhaben("Umbau Treppengeländer");
        ohneAngaben.setAuftragsnummer(" ");

        LieferantDokumentProjektAnteil mitAngaben = new LieferantDokumentProjektAnteil();
        mitAngaben.setId(1L);
        mitAngaben.setDokument(dokument);
        mitAngaben.setProjekt(projekt);
        LieferantDokumentProjektAnteil ohne = new LieferantDokumentProjektAnteil();
        ohne.setId(2L);
        ohne.setDokument(dokument);
        ohne.setProjekt(ohneAngaben);

        when(geschaeftsdokumentRepository.findById(11L)).thenReturn(Optional.of(gd));
        when(projektAnteilRepository.findByDokumentId(11L)).thenReturn(List.of(mitAngaben, ohne));

        var antwort = controller.getZuordnungen(11L, null, null).getBody();

        assertThat(antwort).hasSize(2);
        assertThat(antwort.get(0).projektName).isEqualTo("Handlauf Außenbereich");
        assertThat(antwort.get(0).projektAuftragsnummer).isEqualTo("2026/11/09600");
        assertThat(antwort.get(0).projektKunde).isEqualTo("Max Mustermann");
        assertThat(antwort.get(1).projektName).isEqualTo("Umbau Treppengeländer");
        assertThat(antwort.get(1).projektAuftragsnummer).isNull();
        assertThat(antwort.get(1).projektKunde).isNull();
    }
}
