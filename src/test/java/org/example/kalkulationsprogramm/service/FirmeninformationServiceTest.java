package org.example.kalkulationsprogramm.service;

import org.openpdf.text.Image;
import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.domain.Mahnstufe;
import org.example.kalkulationsprogramm.dto.FirmeninformationDto;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;
import org.example.kalkulationsprogramm.repository.GewerkRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Tests fuer Logo-Upload-Logik: MIME-Whitelist, Groessen-Limit,
 * Pfad-Traversal-Schutz, Loeschen, Laden.
 */
class FirmeninformationServiceTest {

    @TempDir
    Path tmp;

    private FirmeninformationRepository repository;
    private GewerkRepository gewerkRepository;
    private FeiertagService feiertagService;
    private FirmeninformationService service;
    private Firmeninformation firma;

    // winziges gueltiges PNG (1x1, transparent) als Test-Payload
    private static final byte[] MINI_PNG = new byte[] {
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
            0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01,
            0x08, 0x06, 0x00, 0x00, 0x00, 0x1F, 0x15, (byte) 0xC4,
            (byte) 0x89, 0x00, 0x00, 0x00, 0x0D, 0x49, 0x44, 0x41,
            0x54, 0x78, (byte) 0x9C, 0x63, 0x00, 0x01, 0x00, 0x00,
            0x05, 0x00, 0x01, 0x0D, 0x0A, 0x2D, (byte) 0xB4, 0x00,
            0x00, 0x00, 0x00, 0x49, 0x45, 0x4E, 0x44, (byte) 0xAE,
            0x42, 0x60, (byte) 0x82
    };

    @BeforeEach
    void setUp() {
        repository = mock(FirmeninformationRepository.class);
        gewerkRepository = mock(GewerkRepository.class);
        feiertagService = mock(FeiertagService.class);
        firma = new Firmeninformation();
        firma.setId(1L);
        firma.setFirmenname("Musterbetrieb");
        when(repository.getOrCreate()).thenReturn(firma);
        when(repository.findFirmeninformation()).thenReturn(Optional.of(firma));
        when(repository.save(any(Firmeninformation.class))).thenAnswer(inv -> inv.getArgument(0));

        service = new FirmeninformationService(repository, gewerkRepository, feiertagService);
        ReflectionTestUtils.setField(service, "logoUploadDir", tmp.toString());
    }

    /** Die Mahneinstellungen haben einen eigenen Endpunkt; Firmendaten speichern darf sie nicht zurücksetzen. */
    @Test
    void firmendatenSpeichernLaesstMahneinstellungenStehen() {
        firma.setMahnverfahrenAktiv(true);
        firma.setTageBisZahlungserinnerung(3);
        firma.setzeMahnfristen(4, 5, 6);
        FirmeninformationDto dto = new FirmeninformationDto();
        dto.setFirmenname("Musterbetrieb");

        service.speichern(dto);

        assertTrue(firma.isMahnverfahrenAktiv());
        assertEquals(3, firma.getTageBisZahlungserinnerung());
        assertEquals(4, firma.mahnfristTage(Mahnstufe.ZAHLUNGSERINNERUNG));
        assertEquals(5, firma.mahnfristTage(Mahnstufe.ERSTE_MAHNUNG));
        assertEquals(6, firma.mahnfristTage(Mahnstufe.ZWEITE_MAHNUNG));
    }

    @Test
    void kleinunternehmer_fehlendesFeldAendertNichts() {
        assertEquals(Boolean.FALSE, service.getFirmeninformation().getKleinunternehmer());

        FirmeninformationDto an = new FirmeninformationDto();
        an.setFirmenname("Musterbetrieb");
        an.setKleinunternehmer(true);
        assertEquals(Boolean.TRUE, service.speichern(an).getKleinunternehmer());

        FirmeninformationDto ohneFeld = new FirmeninformationDto();
        ohneFeld.setFirmenname("Musterbetrieb");
        assertEquals(Boolean.TRUE, service.speichern(ohneFeld).getKleinunternehmer());

        an.setKleinunternehmer(false);
        assertEquals(Boolean.FALSE, service.speichern(an).getKleinunternehmer());
    }

    @Test
    void speichereLogoDatei_speichertAlsLogoPng() throws IOException {
        MockMultipartFile datei = new MockMultipartFile(
                "datei", "whatever.png", MediaType.IMAGE_PNG_VALUE, MINI_PNG);

        FirmeninformationDto dto = service.speichereLogoDatei(datei);

        assertEquals("logo.png", dto.getLogoDateiname());
        assertTrue(Files.isRegularFile(tmp.resolve("logo.png")));
        assertArrayEquals(MINI_PNG, Files.readAllBytes(tmp.resolve("logo.png")));
    }

    @Test
    void speichereLogoDatei_ignoriertClientDateinameMitPfadTraversal() throws IOException {
        MockMultipartFile datei = new MockMultipartFile(
                "datei", "../../etc/passwd.png", MediaType.IMAGE_PNG_VALUE, MINI_PNG);

        service.speichereLogoDatei(datei);

        // Landet unter tmp/logo.png, NICHT ausserhalb
        assertTrue(Files.isRegularFile(tmp.resolve("logo.png")));
        // Und definitiv nicht unter passwd.png oder ausserhalb
        assertFalse(Files.exists(tmp.resolve("passwd.png")));
    }

    @Test
    void speichereLogoDatei_lehntUngueltigesMimeAb() {
        MockMultipartFile datei = new MockMultipartFile(
                "datei", "payload.sh", "application/x-sh", new byte[] { 1, 2, 3 });

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.speichereLogoDatei(datei));
        assertTrue(ex.getMessage().contains("Ungültiger Dateityp"));
    }

    @Test
    void speichereLogoDatei_lehntZuGrosseDateienAb() {
        byte[] zuGross = new byte[(int) (FirmeninformationService.MAX_LOGO_BYTES + 1)];
        MockMultipartFile datei = new MockMultipartFile(
                "datei", "gross.png", MediaType.IMAGE_PNG_VALUE, zuGross);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.speichereLogoDatei(datei));
        assertTrue(ex.getMessage().toLowerCase().contains("groß"));
    }

    @Test
    void speichereLogoDatei_loeschtVorherigesMitAndererEndung() throws IOException {
        Files.writeString(tmp.resolve("logo.jpg"), "alt");
        firma.setLogoDateiname("logo.jpg");

        MockMultipartFile datei = new MockMultipartFile(
                "datei", "neu.png", MediaType.IMAGE_PNG_VALUE, MINI_PNG);
        service.speichereLogoDatei(datei);

        assertTrue(Files.isRegularFile(tmp.resolve("logo.png")));
        assertFalse(Files.exists(tmp.resolve("logo.jpg")));
    }

    @Test
    void loescheLogoDatei_entferntDateiUndFeld() throws IOException {
        Files.writeString(tmp.resolve("logo.png"), "alt");
        firma.setLogoDateiname("logo.png");

        FirmeninformationDto dto = service.loescheLogoDatei();

        assertNull(dto.getLogoDateiname());
        assertFalse(Files.exists(tmp.resolve("logo.png")));
    }

    @Test
    void loescheLogoDatei_ohneVorhandenesLogo_istIdempotent() {
        firma.setLogoDateiname(null);
        assertDoesNotThrow(() -> service.loescheLogoDatei());
    }

    @Test
    void loadLogoImage_liefertNullWennKeinLogo() {
        firma.setLogoDateiname(null);
        assertNull(service.loadLogoImage());
    }

    @Test
    void loadLogoImage_liefertImageWennLogoVorhanden() throws IOException {
        Files.write(tmp.resolve("logo.png"), MINI_PNG);
        firma.setLogoDateiname("logo.png");

        Image image = service.loadLogoImage();

        assertNotNull(image);
    }

    @Test
    void loadLogoBytes_liefertNullWennDateiNichtExistiert() {
        firma.setLogoDateiname("logo.png");
        // Datei existiert auf Platte nicht
        assertNull(service.loadLogoBytes());
    }

    @Test
    void ermittleLogoContentType_gibtMimeZurueck() throws IOException {
        Files.write(tmp.resolve("logo.png"), MINI_PNG);
        firma.setLogoDateiname("logo.png");

        assertEquals(MediaType.IMAGE_PNG_VALUE, service.ermittleLogoContentType());

        firma.setLogoDateiname("logo.jpg");
        assertEquals(MediaType.IMAGE_JPEG_VALUE, service.ermittleLogoContentType());

        firma.setLogoDateiname("logo.webp");
        assertEquals("image/webp", service.ermittleLogoContentType());
    }

    @Test
    void firmenangabenFuerEmail_kommenAusDenGepflegtenFirmendaten() {
        firma.setBankName("Musterbank");
        firma.setIban("DE00 1234 5678 9012 3456 78");
        firma.setBic("MUSTDEXXXXX");
        firma.setGoogleBewertungsLink("https://example.com/bewertung");

        assertEquals(new org.example.email.EmailService.Firmenangaben(
                "Musterbank", "DE00 1234 5678 9012 3456 78", "MUSTDEXXXXX", "https://example.com/bewertung"),
                service.firmenangabenFuerEmail());
    }

    @Test
    void firmenangabenFuerEmail_ohneGepflegteDatenSindLeer() {
        assertEquals(org.example.email.EmailService.Firmenangaben.keine(), service.firmenangabenFuerEmail());
    }

    // ==================== Bundesland (Issue #222) ====================

    @Test
    void speichern_neuesBundesland_meldetEsDemFeiertagService() {
        org.example.kalkulationsprogramm.dto.FirmeninformationDto dto = new org.example.kalkulationsprogramm.dto.FirmeninformationDto();
        dto.setFirmenname("Musterbetrieb");
        dto.setBundesland("he");

        org.example.kalkulationsprogramm.dto.FirmeninformationDto ergebnis = service.speichern(dto);

        assertEquals("HE", firma.getBundesland());
        assertEquals("HE", ergebnis.getBundesland());
        verify(feiertagService).bundeslandGeaendert("HE");
    }

    @Test
    void speichern_ohneBundesland_bleibtEsUnveraendert() {
        firma.setBundesland("BW");
        org.example.kalkulationsprogramm.dto.FirmeninformationDto dto = new org.example.kalkulationsprogramm.dto.FirmeninformationDto();
        dto.setFirmenname("Musterbetrieb");

        service.speichern(dto);

        assertEquals("BW", firma.getBundesland());
        verify(feiertagService, never()).bundeslandGeaendert(any());
    }

    @Test
    void speichern_gleichesBundesland_loestNichtsAus() {
        org.example.kalkulationsprogramm.dto.FirmeninformationDto dto = new org.example.kalkulationsprogramm.dto.FirmeninformationDto();
        dto.setFirmenname("Musterbetrieb");
        dto.setBundesland("BY");

        service.speichern(dto);

        verify(feiertagService, never()).bundeslandGeaendert(any());
    }

    @Test
    void speichern_ungueltigesBundesland_gibt400() {
        org.example.kalkulationsprogramm.dto.FirmeninformationDto dto = new org.example.kalkulationsprogramm.dto.FirmeninformationDto();
        dto.setFirmenname("Musterbetrieb");
        dto.setBundesland("'; DROP TABLE firmeninformation; --");

        org.springframework.web.server.ResponseStatusException fehler = assertThrows(
                org.springframework.web.server.ResponseStatusException.class, () -> service.speichern(dto));

        assertEquals(400, fehler.getStatusCode().value());
        assertEquals("Bitte ein gültiges Bundesland wählen.", fehler.getReason());
        assertEquals("BY", firma.getBundesland());
        verify(repository, never()).save(any());
    }
}
