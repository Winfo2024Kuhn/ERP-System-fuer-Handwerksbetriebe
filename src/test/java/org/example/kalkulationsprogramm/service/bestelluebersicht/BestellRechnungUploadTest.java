package org.example.kalkulationsprogramm.service.bestelluebersicht;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.NoSuchElementException;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Bestellung.RechnungVorgabeDto;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto.ImportRequest;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.service.BelegZuordnungService;
import org.example.kalkulationsprogramm.service.LieferantDokumentImportService;
import org.example.kalkulationsprogramm.service.RechnungsVorschlagService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BestellRechnungUploadTest {

    private static final long LIEFERSCHEIN = 12L;
    private static final long PROFIL = 70L;

    @Mock private LieferantDokumentRepository dokumente;
    @Mock private FrontendUserProfileRepository benutzer;
    @Mock private LieferantDokumentImportService importService;
    @Mock private RechnungsVorschlagService vorschlaege;
    @Mock private BelegZuordnungService zuordnung;
    @InjectMocks private BestellRechnungUpload upload;

    private final MockMultipartFile pdf = new MockMultipartFile("datei", "Rechnung.pdf", "application/pdf",
            "%PDF-1.7".getBytes());
    private final Mitarbeiter mitarbeiter = new Mitarbeiter();
    private Lieferanten lieferant;
    private LieferantDokument bestellung;

    @BeforeEach
    void setUp() {
        lieferant = new Lieferanten();
        lieferant.setId(4L);
        lieferant.setLieferantenname("Muster Stahl GmbH");
        bestellung = dokument(LIEFERSCHEIN, LieferantDokumentTyp.LIEFERSCHEIN);
        when(dokumente.findById(LIEFERSCHEIN)).thenReturn(Optional.of(bestellung));
        var profil = new FrontendUserProfile();
        profil.setMitarbeiter(mitarbeiter);
        when(benutzer.findById(PROFIL)).thenReturn(Optional.of(profil));
    }

    @Test
    void vorgabeNenntLieferantUndUnsereBestellnummer() {
        var daten = new LieferantGeschaeftsdokument();
        daten.setDokumentNummer("LS-77");
        daten.setBestellnummer("B-2026-014");
        bestellung.setGeschaeftsdaten(daten);

        assertThat(upload.vorgabe(LIEFERSCHEIN)).isEqualTo(new RechnungVorgabeDto(4L, "Muster Stahl GmbH", "LS-77",
                LieferantDokumentTyp.LIEFERSCHEIN, "B-2026-014"));
    }

    @Test
    void vorgabeOhneGelesenePapiere() {
        bestellung.setTyp(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG);

        assertThat(upload.vorgabe(LIEFERSCHEIN)).isEqualTo(new RechnungVorgabeDto(4L, "Muster Stahl GmbH", null,
                LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, null));
    }

    @ParameterizedTest
    @EnumSource(value = LieferantDokumentTyp.class, mode = EnumSource.Mode.EXCLUDE,
            names = { "AUFTRAGSBESTAETIGUNG", "LIEFERSCHEIN" })
    void nurAnAuftragsbestaetigungOderLieferschein(LieferantDokumentTyp typ) {
        bestellung.setTyp(typ);

        assertThatThrownBy(() -> upload.vorgabe(LIEFERSCHEIN)).isInstanceOf(UngueltigeEingabeException.class)
                .hasMessageContaining("Auftragsbestätigung");
        assertThatThrownBy(() -> upload.speichere(LIEFERSCHEIN, pdf, angaben("RE-1"), PROFIL))
                .isInstanceOf(UngueltigeEingabeException.class);
        verifyNoInteractions(importService, vorschlaege);
    }

    @Test
    void ohneLieferantOderOhneBestellung() {
        bestellung.setLieferant(null);

        assertThatThrownBy(() -> upload.vorgabe(LIEFERSCHEIN)).isInstanceOf(UngueltigeEingabeException.class)
                .hasMessageContaining("Lieferant");
        assertThatThrownBy(() -> upload.speichere(LIEFERSCHEIN, pdf, angaben("RE-1"), PROFIL))
                .isInstanceOf(UngueltigeEingabeException.class);
        assertThatThrownBy(() -> upload.vorgabe(Long.MAX_VALUE)).isInstanceOf(NoSuchElementException.class);
        verifyNoInteractions(importService, vorschlaege);
    }

    /** Genau die geprüften Angaben, immer als Rechnung, mit dem Hochladenden, und sofort an der Bestellung. */
    @Test
    void speichertDieGeprueftenAngabenUndHaengtSieAn() {
        var angaben = angaben("RE-1");
        angaben.setBetragBrutto(new BigDecimal("191.00"));
        angaben.setDokumentTyp(LieferantDokumentTyp.ANGEBOT);
        when(importService.importiere(lieferant, LieferantDokumentTyp.RECHNUNG, pdf, angaben, mitarbeiter))
                .thenReturn(dokument(55L, LieferantDokumentTyp.RECHNUNG));

        var antwort = upload.speichere(LIEFERSCHEIN, pdf, angaben, PROFIL);

        assertThat(antwort.id).isEqualTo(55L);
        assertThat(antwort.typ).isEqualTo(LieferantDokumentTyp.RECHNUNG);
        verify(importService).nummerVergeben(4L, LieferantDokumentTyp.RECHNUNG, angaben);
        verify(vorschlaege).verknuepfe(LIEFERSCHEIN, 55L, PROFIL);
        // Positionen, Preise und weitere Lieferscheine ergänzt das Auslesen danach im Hintergrund
        verify(zuordnung).analysiereUndOrdneEinNachCommit(55L);
    }

    @Test
    void gleicheNummerIst409MitHinweisAufRechnungSuchen() {
        when(importService.nummerVergeben(eq(4L), eq(LieferantDokumentTyp.RECHNUNG), any())).thenReturn(true);
        when(importService.ergaenzeVorhandenenBeleg(any(), any(), any(), any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> upload.speichere(LIEFERSCHEIN, pdf, angaben("RE-1"), PROFIL))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode().value()).isEqualTo(409);
                    assertThat(e.getReason()).isEqualTo("Die Rechnung RE-1 gibt es bei diesem Lieferanten schon. "
                            + "Über „Rechnung suchen“ kannst du sie der Bestellung zuordnen.");
                });
        verify(importService, never()).importiere(any(), any(), any(), any(), any());
        verifyNoInteractions(vorschlaege);
    }

    /** PDF und XML derselben Rechnung: Die Datei kommt zum vorhandenen Beleg, und der hängt danach an der Bestellung. */
    @Test
    void zweiteDateiDerselbenRechnungErgaenztUndVerknuepft() {
        when(importService.nummerVergeben(any(), any(), any())).thenReturn(true);
        when(importService.ergaenzeVorhandenenBeleg(4L, "RE-1", LieferantDokumentTyp.RECHNUNG, pdf))
                .thenReturn(Optional.of(dokument(33L, LieferantDokumentTyp.RECHNUNG)));

        assertThat(upload.speichere(LIEFERSCHEIN, pdf, angaben("RE-1"), PROFIL).id).isEqualTo(33L);

        verify(vorschlaege).verknuepfe(LIEFERSCHEIN, 33L, PROFIL);
        // Der vorhandene Beleg ist vielleicht noch ungeprüft: Erneutes Auslesen könnte seine Angaben ändern
        verifyNoInteractions(zuordnung);
        verify(importService, never()).importiere(any(), any(), any(), any(), any());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = { "", "   ", "\t" })
    void ohneRechnungsnummer(String nummer) {
        assertThatThrownBy(() -> upload.speichere(LIEFERSCHEIN, pdf, angaben(nummer), PROFIL))
                .isInstanceOf(UngueltigeEingabeException.class).hasMessage("Die Rechnungsnummer fehlt.");
        verifyNoInteractions(importService, vorschlaege);
    }

    @Test
    void zuLangeNummerFalscheDateiOderUeber25Mb() {
        MultipartFile riesig = mock(MultipartFile.class);
        when(riesig.getSize()).thenReturn(25L * 1024 * 1024 + 1);
        var getarnt = new MockMultipartFile("datei", "Rechnung.pdf", "application/pdf", "MZ".getBytes());

        assertThatThrownBy(() -> upload.speichere(LIEFERSCHEIN, pdf, angaben("x".repeat(51)), PROFIL))
                .isInstanceOf(UngueltigeEingabeException.class).hasMessageContaining("50 Zeichen");
        assertThatThrownBy(() -> upload.speichere(LIEFERSCHEIN, riesig, angaben("RE-1"), PROFIL))
                .isInstanceOf(UngueltigeEingabeException.class).hasMessageContaining("25 MB");
        assertThatThrownBy(() -> upload.speichere(LIEFERSCHEIN, getarnt, angaben("RE-1"), PROFIL))
                .isInstanceOf(UngueltigeEingabeException.class);
        verifyNoInteractions(importService, vorschlaege);
    }

    @Test
    void ohneBekanntenMitarbeiterGehtEsTrotzdem() {
        when(importService.importiere(same(lieferant), any(), any(), any(), eq(null)))
                .thenReturn(dokument(55L, LieferantDokumentTyp.RECHNUNG));

        assertThat(upload.speichere(LIEFERSCHEIN, pdf, angaben("RE-1"), null).id).isEqualTo(55L);
    }

    private static ImportRequest angaben(String nummer) {
        var angaben = new ImportRequest();
        angaben.setDokumentNummer(nummer);
        return angaben;
    }

    private LieferantDokument dokument(long id, LieferantDokumentTyp typ) {
        var dokument = new LieferantDokument();
        dokument.setId(id);
        dokument.setTyp(typ);
        dokument.setLieferant(lieferant);
        dokument.setOriginalDateiname("Rechnung.pdf");
        dokument.setGespeicherterDateiname("uuid.pdf");
        return dokument;
    }
}
