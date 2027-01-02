package org.example.kalkulationsprogramm.service.bestelluebersicht;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto.ImportRequest;
import org.example.kalkulationsprogramm.service.BelegZuordnungService;
import org.example.kalkulationsprogramm.service.LieferantDokumentAbgleich;
import org.example.kalkulationsprogramm.service.LieferantDokumentImportService;
import org.example.kalkulationsprogramm.service.LieferantStandardKostenstelleAutoAssigner;
import org.example.kalkulationsprogramm.service.RechnungsVorschlagService;
import org.example.kalkulationsprogramm.service.ZugferdExtractorService;
import org.example.kalkulationsprogramm.service.dokumentanalyse.DokumentVorschau;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungBelegDateien;
import org.example.kalkulationsprogramm.service.fassung.NummernPruefung;
import org.example.kalkulationsprogramm.service.lieferantbankverbindung.BankverbindungNachBelegSpeichern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** Das Ergebnis von „Rechnung hochladen“ so, wie es in der Datenbank steht. Dateien und KI sind gemockt. */
@DataJpaTest
@Import({ BestellRechnungUpload.class, LieferantDokumentImportService.class, RechnungsVorschlagService.class })
class BestellRechnungUploadDatenbankTest {

    @Autowired private BestellRechnungUpload upload;
    @Autowired private TestEntityManager em;
    @MockitoBean private ERechnungBelegDateien belegDateien;
    @MockitoBean private DokumentVorschau vorschau;
    @MockitoBean private BelegZuordnungService zuordnung;
    @MockitoBean private LieferantStandardKostenstelleAutoAssigner kostenstelle;
    @MockitoBean private BankverbindungNachBelegSpeichern bankverbindung;
    @MockitoBean private ZugferdExtractorService zugferd;
    @MockitoBean private NummernPruefung nummern;
    @MockitoBean private LieferantDokumentAbgleich abgleich;

    @Test
    void geprueftUndAnDerBestellung() throws Exception {
        var lieferant = new Lieferanten();
        lieferant.setLieferantenname("Muster Stahl GmbH");
        em.persist(lieferant);
        var bestellung = new LieferantDokument();
        bestellung.setLieferant(lieferant);
        bestellung.setTyp(LieferantDokumentTyp.LIEFERSCHEIN);
        bestellung.setUploadDatum(LocalDateTime.of(2026, 12, 1, 8, 0));
        em.persist(bestellung);
        var datei = new MockMultipartFile("datei", "Rechnung.pdf", "application/pdf", "%PDF-1.7".getBytes());
        when(belegDateien.speichereUpload(any(), any())).thenReturn(
                new ERechnungBelegDateien.Upload("Rechnung.pdf", "uuid.pdf", null, false, null, null));
        var angaben = new ImportRequest();
        angaben.setDokumentNummer("RE-1");
        angaben.setDokumentDatum(LocalDate.of(2026, 12, 5));
        angaben.setBetragBrutto(new BigDecimal("191.00"));

        var antwort = upload.speichere(bestellung.getId(), datei, angaben, null);
        em.flush();
        em.clear();

        assertThat(antwort.betragBrutto).isEqualTo(191.0);
        var rechnung = em.find(LieferantDokument.class, antwort.id);
        assertThat(rechnung.getTyp()).isEqualTo(LieferantDokumentTyp.RECHNUNG);
        assertThat(rechnung.getVerknuepfteDokumente()).extracting(LieferantDokument::getId)
                .containsExactly(bestellung.getId());
        var daten = em.find(LieferantGeschaeftsdokument.class, antwort.id);
        assertThat(daten.getBetragBrutto()).isEqualByComparingTo("191.00");
        assertThat(daten.istVonHandGeprueft()).isTrue();
        assertThat(daten.getBezahlt()).isNotEqualTo(Boolean.TRUE);
        assertThat(upload.vorgabe(bestellung.getId()).lieferantName()).isEqualTo("Muster Stahl GmbH");
    }
}
