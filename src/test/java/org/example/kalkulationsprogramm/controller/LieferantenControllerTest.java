package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.LieferantRolle;
import org.example.kalkulationsprogramm.dto.Lieferant.LieferantDetailDto;
import org.example.kalkulationsprogramm.dto.Lieferant.LieferantStatistikDto;
import org.example.kalkulationsprogramm.mapper.LieferantMapper;
import org.example.kalkulationsprogramm.repository.EmailAttachmentRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantBildRepository;
import org.example.kalkulationsprogramm.service.BildVorschauService;
import org.example.kalkulationsprogramm.service.LieferantArtikelpreisService;
import org.example.kalkulationsprogramm.service.LieferantDateiablage;
import org.example.kalkulationsprogramm.testsupport.LieferantDateiablageImTestordner;
import org.example.kalkulationsprogramm.service.LieferantDokumentDateiService;
import org.example.kalkulationsprogramm.service.LieferantDokumentService;
import org.example.kalkulationsprogramm.service.LieferantEmailResolver;
import org.example.kalkulationsprogramm.repository.LieferantNotizRepository;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.service.LieferantenDetailService;
import org.example.kalkulationsprogramm.service.ZugferdExtractorService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Die Endpunkte unter /api/lieferanten liegen seit #446 in mehreren Controllern; die Services
// laufen echt hinter den gemockten Repositories, damit die Tests das Verhalten wie zuvor pruefen.
@WebMvcTest({ LieferantenController.class, LieferantDokumentAbrufController.class,
    LieferantDokumentImportController.class, LieferantBildController.class, LieferantNotizController.class,
    LieferantEmailVersandController.class })
// Echter BildVorschauService statt Mock: Die Vorschau-Tests unten pruefen die
// tatsaechlich erzeugten Bilddaten – mit einem Mock wuerden sie nichts messen.
// Echte ERechnungBelegDateien: die Import-Tests pruefen, welche Dateien wirklich entstehen.
@Import({ BildVorschauService.class, org.example.kalkulationsprogramm.service.erechnung.ERechnungBelegDateien.class,
    org.example.kalkulationsprogramm.service.LieferantStammdatenService.class,
    org.example.kalkulationsprogramm.service.LieferantDokumentImportService.class,
    org.example.kalkulationsprogramm.service.fassung.NummernPruefung.class,
    org.example.kalkulationsprogramm.service.LieferantBildService.class,
    org.example.kalkulationsprogramm.service.LieferantNotizService.class,
    org.example.kalkulationsprogramm.service.LieferantEmailVersandService.class })
@AutoConfigureMockMvc(addFilters = false)
class LieferantenControllerTest {

  @MockitoBean
  private org.example.kalkulationsprogramm.service.beleg.DoppelSuche doppelSuche;

  @MockitoBean
  private org.example.kalkulationsprogramm.repository.LieferantDokumentPositionRepository positionRepository;

  @MockitoBean
  private org.example.kalkulationsprogramm.service.AngemeldeterMitarbeiterService angemeldeterMitarbeiter;

  @Autowired
  private MockMvc mockMvc;

  @MockitoBean
  private org.example.kalkulationsprogramm.service.mail.SentMailArchiver sentMailArchiver;
  @MockitoBean
  private LieferantenRepository lieferantenRepository;
  @MockitoBean
  private LieferantMapper lieferantMapper;
  @MockitoBean
  private LieferantEmailResolver lieferantEmailResolver;
  @MockitoBean
  private LieferantenDetailService lieferantenDetailService;
  @MockitoBean
  private org.example.kalkulationsprogramm.repository.EmailRepository emailRepository;
  @MockitoBean
  private org.example.kalkulationsprogramm.service.FrontendUserProfileService frontendUserProfileService;
  @MockitoBean
  private org.example.kalkulationsprogramm.service.EmailSignatureService emailSignatureService;
  @MockitoBean
  private LieferantDokumentService lieferantDokumentService;
  @MockitoBean
  private org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService lieferantDokumentZugriffService;
  @MockitoBean
  private org.example.kalkulationsprogramm.service.BelegZuordnungService belegZuordnungService;
      @MockitoBean org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes anmeldeCodes;
  @MockitoBean
  private LieferantArtikelpreisService lieferantArtikelpreisService;
  @MockitoBean
  private org.example.kalkulationsprogramm.repository.LieferantDokumentRepository lieferantDokumentRepository;
  @MockitoBean
  private LieferantGeschaeftsdokumentRepository lieferantGeschaeftsdokumentRepository;
  @MockitoBean
  private org.example.kalkulationsprogramm.service.dokumentanalyse.DokumentVorschau dokumentVorschau;
  @MockitoBean
  private org.springframework.context.ApplicationEventPublisher applicationEventPublisher;
  @MockitoBean
  private LieferantNotizRepository lieferantNotizRepository;
  @MockitoBean
  private LieferantBildRepository lieferantBildRepository;
  @MockitoBean
  private org.example.kalkulationsprogramm.repository.KostenstelleRepository kostenstelleRepository;
  @MockitoBean
  private org.example.kalkulationsprogramm.service.LieferantStandardKostenstelleAutoAssigner standardKostenstelleAutoAssigner;
  @MockitoBean
  private org.example.kalkulationsprogramm.service.lieferantbankverbindung.BankverbindungNachBelegSpeichern bankverbindungNachBelegSpeichern;
  @MockitoBean
  private ZugferdExtractorService zugferdExtractorService;
  @MockitoBean
  private org.example.kalkulationsprogramm.service.SystemSettingsService systemSettingsService;
  @MockitoBean
  private org.example.kalkulationsprogramm.service.LieferantDokumentSucheService dokumentSucheService;
  @MockitoBean
  private LieferantDokumentDateiService dokumentDateiService;
  @MockitoBean
  private LieferantDateiablage dateiablage;
  @MockitoBean
  private org.example.kalkulationsprogramm.repository.WareneingangFotoRepository wareneingangFotos;
  @MockitoBean
  private org.example.kalkulationsprogramm.service.erechnung.ERechnungLesefassung lesefassung;
  @MockitoBean
  private org.example.kalkulationsprogramm.service.mail.SmtpVersandFabrik smtpVersandFabrik;

  /** Echte Dateisuche hinter dem Mock; die Ordner liegen unter {@code uploadDir} wie im Standard-Setup. */
  private void dateisucheUnter(Path uploadDir) {
    var echt = new LieferantDokumentDateiService(uploadDir.toString(), uploadDir.toString(),
        uploadDir.resolve("attachments").toString(), uploadDir.resolve("attachments").resolve("lieferanten").toString(),
            Mockito.mock(EmailAttachmentRepository.class));
    when(dokumentDateiService.findeDatei(any())).thenAnswer(aufruf -> echt.findeDatei(aufruf.getArgument(0)));
  }

  /** Rechte-Logik ist in LieferantDokumentRechteSecurityTest abgedeckt; hier darf jeder alles sehen. */
  @org.junit.jupiter.api.BeforeEach
  void alleDokumenttypenSichtbar() {
    when(lieferantDokumentZugriffService.sichtbareTypen(any(), any()))
        .thenReturn(Optional.of(java.util.EnumSet.allOf(org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.class)));
    // Die echte Pruefung (Typ + Lieferant) hinter dem Mock, gespeist aus dem gemockten Dokument-Service.
    var echt = new org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService(null, lieferantDokumentService);
    when(lieferantDokumentZugriffService.sichtbaresDokument(any(), any(), any())).thenAnswer(aufruf ->
        echt.sichtbaresDokument(aufruf.getArgument(0), aufruf.getArgument(1), aufruf.getArgument(2)));
  }

  @Test
  @DisplayName("Anhänge neu verarbeiten gibt es unter /api/lieferanten nicht mehr – der Pfad ist ohne Login offen")
  void reprocessAttachmentsLiegtNichtMehrImOffenenPfad() throws Exception {
    mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
            .post("/api/lieferanten/5/reprocess-attachments"))
        .andExpect(status().is4xxClientError());

    verify(lieferantenRepository, org.mockito.Mockito.never()).findById(any());
  }

  @Test
  @DisplayName("Filter nach Rolle (Issue #266): gültige Rolle 200, unbekannte 400 ohne Datenbankabfrage")
  void sucheLieferantenNachRolle() throws Exception {
    Page<Lieferanten> emptyPage = new PageImpl<>(List.of(), PageRequest.of(0, 12), 0);
    when(lieferantenRepository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(emptyPage);

    mockMvc.perform(get("/api/lieferanten").param("rolle", "beschichtung_verzinken"))
        .andExpect(status().isOk());
    for (String falsch : List.of("GIBTSNICHT", "'; DROP TABLE lieferanten; --", "<script>alert(1)</script>")) {
      mockMvc.perform(get("/api/lieferanten").param("rolle", falsch))
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.message").value("Diese Rolle gibt es nicht."));
    }
    org.mockito.Mockito.verify(lieferantenRepository, org.mockito.Mockito.times(1))
        .findAll(any(Specification.class), any(Pageable.class));
  }

  @Test
  @DisplayName("Freitext-Suche nach Telefonnummer liefert 200 und ruft Repository auf")
  void sucheLieferantenMitTelefonnummerLiefert200() throws Exception {
    Page<Lieferanten> emptyPage = new PageImpl<>(List.of(), PageRequest.of(0, 12), 0);
    when(lieferantenRepository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(emptyPage);

    mockMvc.perform(get("/api/lieferanten").param("q", "0931"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.lieferanten").isArray())
        .andExpect(jsonPath("$.gesamt").value(0));
  }

  /**
   * Zwei Endpunkte unter derselben Adresse POST /{id}/emails: JSON ergaenzt eine Adresse
   * (LieferantenController), multipart sendet eine Mail (LieferantEmailVersandController).
   */
  @Nested
  @DisplayName("POST /{id}/emails: JSON und multipart landen im richtigen Controller")
  class EmailWeiche {

    private final MockMultipartFile mailDto = new MockMultipartFile("dto", "", MediaType.APPLICATION_JSON_VALUE,
        "{\"sender\":\"buero@example.com\",\"recipients\":[\"info@example.com\"],\"subject\":\"Anfrage\",\"body\":\"<p>Hallo</p>\",\"benutzer\":\"Max Mustermann\"}"
            .getBytes());

    @Test
    @DisplayName("JSON: Adresse wird ergaenzt")
    void jsonErgaenztAdresse() throws Exception {
      when(lieferantenRepository.findById(5L)).thenReturn(Optional.of(lieferant(5L)));

      mockMvc.perform(post("/api/lieferanten/5/emails").contentType(MediaType.APPLICATION_JSON)
              .content("{\"email\":\" Info@Example.com \"}"))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.added").value(true));

      verify(lieferantenRepository).save(any());
      verifyNoInteractions(smtpVersandFabrik);
    }

    @Test
    @DisplayName("JSON: vorhandene Adresse wird nicht doppelt gespeichert, fehlende Adresse ist 400")
    void jsonVorhandenUndLeer() throws Exception {
      var lieferant = lieferant(5L);
      lieferant.getKundenEmails().add("info@example.com");
      when(lieferantenRepository.findById(5L)).thenReturn(Optional.of(lieferant));

      mockMvc.perform(post("/api/lieferanten/5/emails").contentType(MediaType.APPLICATION_JSON)
              .content("{\"email\":\"info@example.com\"}"))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.added").value(false));
      mockMvc.perform(post("/api/lieferanten/5/emails").contentType(MediaType.APPLICATION_JSON)
              .content("{\"email\":\"  \"}"))
          .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("multipart: Mail wird gesendet und gespeichert")
    void multipartSendetMail() throws Exception {
      when(lieferantenRepository.findById(5L)).thenReturn(Optional.of(lieferant(5L)));
      var smtp = org.mockito.Mockito.mock(org.example.email.EmailService.class);
      when(smtpVersandFabrik.ausSystemEinstellungen()).thenReturn(smtp);
      when(smtp.sendEmailWithMultipleAttachments(any(), any(), any(), any(), any(), any(), any()))
          .thenReturn("<id-1@example.com>");
      when(emailRepository.save(any())).thenAnswer(aufruf -> {
        org.example.kalkulationsprogramm.domain.Email mail = aufruf.getArgument(0);
        mail.setId(11L);
        return mail;
      });

      mockMvc.perform(multipart("/api/lieferanten/5/emails").file(mailDto))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.id").value(11))
          .andExpect(jsonPath("$.to").value("info@example.com"));

      verify(lieferantenRepository, org.mockito.Mockito.never()).save(any());
    }

    @Test
    @DisplayName("multipart: unbekannter Lieferant ist 404, nichts wird gesendet")
    void multipartUnbekannterLieferant() throws Exception {
      when(lieferantenRepository.findById(Long.MAX_VALUE)).thenReturn(Optional.empty());

      mockMvc.perform(multipart("/api/lieferanten/" + Long.MAX_VALUE + "/emails").file(mailDto))
          .andExpect(status().isNotFound());

      verifyNoInteractions(smtpVersandFabrik);
    }

    @Test
    @DisplayName("multipart: scheitert der Versand, antwortet der Server mit 500")
    void multipartVersandScheitert() throws Exception {
      when(lieferantenRepository.findById(5L)).thenReturn(Optional.of(lieferant(5L)));
      var smtp = org.mockito.Mockito.mock(org.example.email.EmailService.class);
      when(smtpVersandFabrik.ausSystemEinstellungen()).thenReturn(smtp);
      when(smtp.sendEmailWithMultipleAttachments(any(), any(), any(), any(), any(), any(), any()))
          .thenThrow(new jakarta.mail.MessagingException("Server nicht erreichbar"));
      when(emailRepository.save(any())).thenAnswer(aufruf -> aufruf.getArgument(0));

      mockMvc.perform(multipart("/api/lieferanten/5/emails").file(mailDto))
          .andExpect(status().isInternalServerError());
    }
  }

  @Test
  @DisplayName("Details mit nurStammdaten=true laden nur Stammdaten und Zaehler")
  void getByIdNurStammdaten() throws Exception {
    LieferantDetailDto detail = new LieferantDetailDto();
    detail.setDokumenteAnzahl(7L);
    when(lieferantenDetailService.loadStammdaten(5L)).thenReturn(detail);

    mockMvc.perform(get("/api/lieferanten/5").param("nurStammdaten", "true"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.dokumenteAnzahl").value(7));
  }

  @Test
  @DisplayName("Details mit nurStammdaten=true: unbekannte ID liefert 404")
  void getByIdNurStammdatenUnbekannt() throws Exception {
    when(lieferantenDetailService.loadStammdaten(99L)).thenReturn(null);

    mockMvc.perform(get("/api/lieferanten/99").param("nurStammdaten", "true"))
        .andExpect(status().isNotFound());
  }

  @Test
  @DisplayName("Statistik: liefert Kennzahlen bzw. 404")
  void getStatistik() throws Exception {
    LieferantStatistikDto statistik = new LieferantStatistikDto();
    statistik.setArtikelAnzahl(42);
    when(lieferantenDetailService.loadStatistik(5L)).thenReturn(statistik);
    when(lieferantenDetailService.loadStatistik(99L)).thenReturn(null);

    mockMvc.perform(get("/api/lieferanten/5/statistik"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.artikelAnzahl").value(42));
    mockMvc.perform(get("/api/lieferanten/99/statistik"))
        .andExpect(status().isNotFound());
  }

  @Test
  void updatesLieferant() throws Exception {
    Lieferanten entity = new Lieferanten();
    entity.setId(5L);
    entity.setLieferantenname("Alt");
    when(lieferantenRepository.findById(5L)).thenReturn(Optional.of(entity));
    when(lieferantenRepository.findByLieferantennameIgnoreCase("Neu")).thenReturn(Optional.empty());
    LieferantDetailDto detail = new LieferantDetailDto();
    detail.setLieferantenname("Neu");
    when(lieferantenDetailService.loadDetails(5L)).thenReturn(detail);

    String payload = """
        {
          "lieferantenname": "Neu",
          "istAktiv": true,
          "kundenEmails": []
        }
        """;

    mockMvc.perform(put("/api/lieferanten/5")
        .contentType(MediaType.APPLICATION_JSON)
        .content(payload))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.lieferantenname").value("Neu"));
  }

  @Test
  @DisplayName("Anlegen: eine reine Vorwahl (vom Formular vorgeschlagen) wird nicht als Telefonnummer gespeichert")
  void createLieferantSpeichertKeineReineVorwahl() throws Exception {
    when(lieferantenRepository.findByLieferantennameIgnoreCase("Stahlbau Mustermann")).thenReturn(Optional.empty());
    when(lieferantenRepository.save(any(Lieferanten.class))).thenAnswer(inv -> inv.getArgument(0));

    String payload = """
        {
          "lieferantenname": "Stahlbau Mustermann",
          "plz": "97070",
          "ort": "Würzburg",
          "telefon": "0931 ",
          "mobiltelefon": " 0170 1234567 ",
          "kundenEmails": []
        }
        """;

    mockMvc.perform(post("/api/lieferanten")
        .contentType(MediaType.APPLICATION_JSON)
        .content(payload))
        .andExpect(status().isCreated());

    ArgumentCaptor<Lieferanten> captor = ArgumentCaptor.forClass(Lieferanten.class);
    verify(lieferantenRepository).save(captor.capture());
    org.junit.jupiter.api.Assertions.assertNull(captor.getValue().getTelefon());
    org.junit.jupiter.api.Assertions.assertEquals("0170 1234567", captor.getValue().getMobiltelefon());
  }

  @Test
  @DisplayName("Anlegen: ein altes Feld „vertreter“ im JSON stört nicht (Ansprechpartner haben einen eigenen Reiter)")
  void createLieferantIgnoriertAltesVertreterFeld() throws Exception {
    when(lieferantenRepository.findByLieferantennameIgnoreCase("Stahlbau Mustermann")).thenReturn(Optional.empty());
    when(lieferantenRepository.save(any(Lieferanten.class))).thenAnswer(inv -> inv.getArgument(0));

    mockMvc.perform(post("/api/lieferanten")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"lieferantenname\": \"Stahlbau Mustermann\", \"vertreter\": \"Max Mustermann\"}"))
        .andExpect(status().isCreated());
  }

  @Test
  @DisplayName("Ändern: eine gespeicherte reine Vorwahl wird beim nächsten Speichern geleert")
  void updateLieferantLeertReineVorwahl() throws Exception {
    Lieferanten entity = new Lieferanten();
    entity.setId(5L);
    entity.setLieferantenname("Stahlbau Mustermann");
    entity.setTelefon("0931");
    when(lieferantenRepository.findById(5L)).thenReturn(Optional.of(entity));
    when(lieferantenDetailService.loadDetails(5L)).thenReturn(new LieferantDetailDto());

    String payload = """
        {
          "lieferantenname": "Stahlbau Mustermann",
          "telefon": "0931 ",
          "mobiltelefon": "+49 ",
          "kundenEmails": []
        }
        """;

    mockMvc.perform(put("/api/lieferanten/5")
        .contentType(MediaType.APPLICATION_JSON)
        .content(payload))
        .andExpect(status().isOk());

    org.junit.jupiter.api.Assertions.assertNull(entity.getTelefon());
    org.junit.jupiter.api.Assertions.assertNull(entity.getMobiltelefon());
  }

  @Test
  @DisplayName("Update speichert die uebergebenen Rollen am Lieferanten")
  void updatesLieferantSpeichertRollen() throws Exception {
    Lieferanten entity = new Lieferanten();
    entity.setId(5L);
    entity.setLieferantenname("Stahlbau Mustermann");
    when(lieferantenRepository.findById(5L)).thenReturn(Optional.of(entity));
    when(lieferantenDetailService.loadDetails(5L)).thenReturn(new LieferantDetailDto());

    String payload = """
        {
          "lieferantenname": "Stahlbau Mustermann",
          "istAktiv": true,
          "kundenEmails": [],
          "rollen": ["STAHLHANDEL", "EDELSTAHL"]
        }
        """;

    mockMvc.perform(put("/api/lieferanten/5")
        .contentType(MediaType.APPLICATION_JSON)
        .content(payload))
        .andExpect(status().isOk());

    ArgumentCaptor<Lieferanten> captor = ArgumentCaptor.forClass(Lieferanten.class);
    org.mockito.Mockito.verify(lieferantenRepository).save(captor.capture());
    org.junit.jupiter.api.Assertions.assertEquals(
        java.util.Set.of(org.example.kalkulationsprogramm.domain.LieferantRolle.STAHLHANDEL,
            org.example.kalkulationsprogramm.domain.LieferantRolle.EDELSTAHL),
        captor.getValue().getRollen());
  }

  @Test
  @DisplayName("Update ohne rollen-Feld leert die Rollen-Zuordnung statt sie unveraendert zu lassen")
  void updatesLieferantOhneRollenLeertZuordnung() throws Exception {
    Lieferanten entity = new Lieferanten();
    entity.setId(6L);
    entity.setLieferantenname("Alt");
    entity.setRollen(new java.util.HashSet<>(java.util.Set.of(org.example.kalkulationsprogramm.domain.LieferantRolle.IT)));
    when(lieferantenRepository.findById(6L)).thenReturn(Optional.of(entity));
    when(lieferantenDetailService.loadDetails(6L)).thenReturn(new LieferantDetailDto());

    String payload = """
        {
          "lieferantenname": "Alt",
          "istAktiv": true,
          "kundenEmails": []
        }
        """;

    mockMvc.perform(put("/api/lieferanten/6")
        .contentType(MediaType.APPLICATION_JSON)
        .content(payload))
        .andExpect(status().isOk());

    ArgumentCaptor<Lieferanten> captor = ArgumentCaptor.forClass(Lieferanten.class);
    org.mockito.Mockito.verify(lieferantenRepository).save(captor.capture());
    org.junit.jupiter.api.Assertions.assertTrue(captor.getValue().getRollen().isEmpty());
  }

  /**
   * Baut ein Dokument samt zugehoerigem Lieferanten. Die Spalte lieferant_id ist
   * NOT NULL, und der Download-Endpunkt prueft, dass Dokument und angefragter
   * Lieferant zusammengehoeren — ein Dokument ohne Lieferanten gibt es nicht.
   */
  private LieferantDokument dokumentVonLieferant(Long dokumentId, Long lieferantId) {
    Lieferanten lieferant = new Lieferanten();
    lieferant.setId(lieferantId);
    LieferantDokument dokument = new LieferantDokument();
    dokument.setId(dokumentId);
    dokument.setLieferant(lieferant);
    dokument.setTyp(org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.RECHNUNG);
    return dokument;
  }

  /** Ein Dokument eines anderen Lieferanten darf ueber fremde IDs nicht abrufbar sein. */
  @Test
  void dokumentEinesAnderenLieferantenWirdNichtAusgeliefert() throws Exception {
    when(lieferantDokumentService.findById(9L)).thenReturn(dokumentVonLieferant(9L, 43L));

    mockMvc.perform(get("/api/lieferanten/42/dokumente/9/download"))
        .andExpect(status().isNotFound());
  }

  /**
   * Happy-Path fuer den Mobile-Beleg-Bugfix: ein zu LieferantDokument promoteter
   * Mobile-Beleg traegt gespeicherterDateiname="belege/<file>" und liegt physisch
   * unter <uploadDir>/belege/. Die Dateisuche (LieferantDokumentDateiService)
   * muss diese Datei finden — vorher 404 (Bug), jetzt 200.
   */
  @Test
  void mobileBelegWirdAusgeliefert(@TempDir Path workDir) throws Exception {
    Path uploadDir = workDir.resolve("uploads");
    Path belegeDir = uploadDir.resolve("belege");
    Files.createDirectories(belegeDir);
    Files.write(belegeDir.resolve("scan.pdf"), "%PDF-1.4 stub".getBytes());

    dateisucheUnter(uploadDir);

    LieferantDokument dokument = dokumentVonLieferant(7L, 42L);
    dokument.setOriginalDateiname("scan.pdf");
    dokument.setGespeicherterDateiname("belege/scan.pdf");
    when(lieferantDokumentService.findById(7L)).thenReturn(dokument);

    mockMvc.perform(get("/api/lieferanten/42/dokumente/7/download"))
        .andExpect(status().isOk());
  }

  /**
   * Defense-in-Depth: ein boesartig gesetzter gespeicherterDateiname mit
   * ../-Traversal darf die Datei NICHT ausserhalb von uploadDir ausliefern.
   * Ohne Containment-Pruefung wuerde "<uploadDir>/../secret.txt" gefunden → LFI.
   * Die Dateisuche verwirft jeden Kandidaten ausserhalb seines Suchordners.
   */
  @Test
  void pathTraversalWirdBlockiert(@TempDir Path workDir) throws Exception {
    Path uploadDir = workDir.resolve("uploads");
    Files.createDirectories(uploadDir);
    Path secret = workDir.resolve("secret.txt");
    Files.writeString(secret, "geheim");

    dateisucheUnter(uploadDir);

    LieferantDokument dokument = dokumentVonLieferant(8L, 42L);
    dokument.setGespeicherterDateiname("../secret.txt");
    when(lieferantDokumentService.findById(8L)).thenReturn(dokument);

    mockMvc.perform(get("/api/lieferanten/42/dokumente/8/download"))
        .andExpect(status().isNotFound());
  }

  // ============== DATEIABLAGE (Dokumente und Bilder) ==============
  // Echte Ablage hinter dem Mock, aber in einem Temp-Ordner statt im Arbeitsverzeichnis.
  // Der Ordner heisst bewusst nicht "uploads": Die Endpunkte muessen dem konfigurierten
  // upload.path folgen.

  private static final long TEST_LIEFERANT_ID = 42L;

  @TempDir
  Path ablageOrdner;

  @org.junit.jupiter.api.BeforeEach
  void ablageImTempOrdner() throws Exception {
    LieferantDateiablageImTestordner.leiteUm(dateiablage, ablageOrdner);
  }

  private Path lieferantOrdner(long lieferantId) {
    return ablageOrdner.resolve("lieferanten").resolve(String.valueOf(lieferantId));
  }

  private Path bilderOrdner(long lieferantId) {
    return lieferantOrdner(lieferantId).resolve("bilder");
  }

  private static Lieferanten lieferant(long id) {
    Lieferanten lieferant = new Lieferanten();
    lieferant.setId(id);
    lieferant.setLieferantenname("Musterlieferant GmbH");
    return lieferant;
  }

  /** Legt eine Bilddatei dort ab, wo die Bild-Endpunkte sie erwarten. */
  private byte[] legeLieferantenBildAn(long lieferantId, String dateiname, int breite, int hoehe)
      throws Exception {
    java.awt.image.BufferedImage bild =
        new java.awt.image.BufferedImage(breite, hoehe, java.awt.image.BufferedImage.TYPE_INT_RGB);
    java.awt.Graphics2D g = bild.createGraphics();
    g.setColor(java.awt.Color.GRAY);
    g.fillRect(0, 0, breite, hoehe);
    g.dispose();
    java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
    javax.imageio.ImageIO.write(bild, "jpg", out);
    byte[] daten = out.toByteArray();

    Path ziel = bilderOrdner(lieferantId).resolve(dateiname);
    Files.createDirectories(ziel.getParent());
    Files.write(ziel, daten);
    return daten;
  }

  /**
   * Meldet dem Repository ein Bild mit dem angegebenen gespeicherten Dateinamen.
   * Der Lookup greift fuer jeden angefragten Namen – so laesst sich auch ein
   * Datenbankwert testen, der sich nicht als Request-Pfad schreiben liesse.
   */
  private org.example.kalkulationsprogramm.domain.LieferantBild registriereBild(String gespeicherterDateiname) {
    var bild = new org.example.kalkulationsprogramm.domain.LieferantBild();
    bild.setId(5L);
    bild.setLieferant(lieferant(TEST_LIEFERANT_ID));
    bild.setGespeicherterDateiname(gespeicherterDateiname);
    when(lieferantBildRepository.findByGespeicherterDateiname(any()))
        .thenReturn(Optional.of(bild));
    return bild;
  }

  @Test
  @DisplayName("Vorschau liefert ein verkleinertes JPEG statt des Originalfotos")
  void vorschauVerkleinertDasBild() throws Exception {
    String dateiname = "vorschau-test-" + java.util.UUID.randomUUID() + ".jpg";
    byte[] original = legeLieferantenBildAn(TEST_LIEFERANT_ID, dateiname, 2000, 1500);
    registriereBild(dateiname);

    byte[] vorschau = mockMvc.perform(get("/api/lieferanten/bilder/file/" + dateiname + "/vorschau"))
        .andExpect(status().isOk())
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
            .content().contentType(MediaType.IMAGE_JPEG))
        // "private": Reklamationsfotos sind personenbezogen, kein geteilter Proxy-Cache
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
            .header().string(org.springframework.http.HttpHeaders.CACHE_CONTROL,
                "max-age=86400, private"))
        .andReturn().getResponse().getContentAsByteArray();

    java.awt.image.BufferedImage verkleinert =
        javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(vorschau));
    org.assertj.core.api.Assertions.assertThat(verkleinert.getWidth()).isEqualTo(300);
    org.assertj.core.api.Assertions.assertThat(verkleinert.getHeight()).isEqualTo(225);
    org.assertj.core.api.Assertions.assertThat(vorschau.length).isLessThan(original.length);
  }

  @Test
  @DisplayName("Vorschau meldet 404, wenn der Dateiname unbekannt ist")
  void vorschauMeldet404BeiUnbekannterDatei() throws Exception {
    when(lieferantBildRepository.findByGespeicherterDateiname(any())).thenReturn(Optional.empty());

    mockMvc.perform(get("/api/lieferanten/bilder/file/gibtesnicht.jpg/vorschau"))
        .andExpect(status().isNotFound());
  }

  @Test
  @DisplayName("Vorschau meldet 404, wenn das Bild bekannt, die Datei aber weg ist")
  void vorschauMeldet404BeiFehlenderDatei() throws Exception {
    registriereBild("geloescht.jpg");

    mockMvc.perform(get("/api/lieferanten/bilder/file/geloescht.jpg/vorschau"))
        .andExpect(status().isNotFound());
  }

  /**
   * Der Dateiname wird ausschliesslich ueber die Datenbank aufgeloest. Ein
   * Traversal-Versuch findet dort keinen Treffer und kann damit keine Datei
   * ausserhalb des Bilder-Ordners ausliefern.
   */
  @Test
  @DisplayName("Vorschau blockiert Path-Traversal im Dateinamen")
  void vorschauBlocktPathTraversal() throws Exception {
    when(lieferantBildRepository.findByGespeicherterDateiname(any())).thenReturn(Optional.empty());

    mockMvc.perform(get("/api/lieferanten/bilder/file/..%2F..%2Fapplication.properties/vorschau"))
        .andExpect(status().isNotFound());
  }

  /**
   * Regression: Der gespeicherte Dateiname stammt zwar aus der Datenbank, wurde beim
   * Upload frueher aber nur von {@code StringUtils.cleanPath} bereinigt – und das behaelt
   * fuehrende {@code ../}-Elemente. Ein so benanntes Bild darf keine Datei ausserhalb
   * des Bilder-Ordners ausliefern.
   *
   * <p>Die Zieldatei liegt bewusst zwei Ebenen ueber dem Bilder-Ordner und existiert
   * wirklich: Ohne die Absicherung in {@code LieferantDateiablage.findeBild} wuerde der
   * Endpunkt sie mit 200 samt Inhalt ausliefern. Der Request-Pfad selbst ist harmlos –
   * geprueft wird ausschliesslich der Wert aus der Datenbank.</p>
   */
  @Test
  @DisplayName("Vorschau und Original liefern keine Datei ausserhalb des Bilder-Ordners aus")
  void bildBlocktTraversalImGespeichertenDateinamen() throws Exception {
    Path geheim = ablageOrdner.resolve("lieferanten").resolve("geheim-testdatei.txt");
    Files.createDirectories(geheim.getParent());
    Files.writeString(geheim, "streng vertraulich");

    // Vom Bilder-Ordner (lieferanten/<id>/bilder) zwei Ebenen hoch
    registriereBild("../../geheim-testdatei.txt");

    for (String url : List.of("/api/lieferanten/bilder/file/harmlos.jpg/vorschau",
        "/api/lieferanten/bilder/file/harmlos.jpg")) {
      byte[] antwort = mockMvc.perform(get(url))
          .andExpect(status().isNotFound())
          .andReturn().getResponse().getContentAsByteArray();

      org.assertj.core.api.Assertions.assertThat(new String(antwort))
          .doesNotContain("streng vertraulich");
    }
  }

  @Test
  @DisplayName("Original-Bild wird aus dem konfigurierten Ordner ausgeliefert")
  void bildWirdAusgeliefert() throws Exception {
    byte[] original = legeLieferantenBildAn(TEST_LIEFERANT_ID, "kratzer.jpg", 40, 30);
    registriereBild("kratzer.jpg");

    mockMvc.perform(get("/api/lieferanten/bilder/file/kratzer.jpg"))
        .andExpect(status().isOk())
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
            .content().contentType(MediaType.IMAGE_JPEG))
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
            .content().bytes(original));
  }

  @Test
  @DisplayName("Bild hochladen: Datei landet im Bilder-Ordner unter upload.path, Name bereinigt")
  void bildHochladen() throws Exception {
    var mitarbeiter = new org.example.kalkulationsprogramm.domain.Mitarbeiter();
    mitarbeiter.setVorname("Max");
    mitarbeiter.setNachname("Mustermann");
    when(lieferantenRepository.findById(TEST_LIEFERANT_ID)).thenReturn(Optional.of(lieferant(TEST_LIEFERANT_ID)));
    when(anmeldeCodes.findeAktiven("tok")).thenReturn(Optional.of(mitarbeiter));
    when(lieferantBildRepository.save(any())).thenAnswer(aufruf -> aufruf.getArgument(0));
    var datei = new MockMultipartFile("datei", "../../Kratzer.jpg", "image/jpeg", new byte[] { 1, 2, 3 });

    mockMvc.perform(multipart("/api/lieferanten/" + TEST_LIEFERANT_ID + "/bilder").file(datei).param("token", "tok"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.originalDateiname").value("Kratzer.jpg"))
        .andExpect(jsonPath("$.mitarbeiterNachname").value("Mustermann"));

    var gespeichert = ArgumentCaptor.forClass(org.example.kalkulationsprogramm.domain.LieferantBild.class);
    verify(lieferantBildRepository).save(gespeichert.capture());
    org.assertj.core.api.Assertions.assertThat(
        bilderOrdner(TEST_LIEFERANT_ID).resolve(gespeichert.getValue().getGespeicherterDateiname()))
        .hasBinaryContent(new byte[] { 1, 2, 3 });
  }

  @Test
  @DisplayName("Bild hochladen ohne gueltigen Token: 401, nichts gespeichert")
  void bildHochladenOhneToken() throws Exception {
    when(lieferantenRepository.findById(TEST_LIEFERANT_ID)).thenReturn(Optional.of(lieferant(TEST_LIEFERANT_ID)));
    var datei = new MockMultipartFile("datei", "Kratzer.jpg", "image/jpeg", new byte[] { 1 });

    mockMvc.perform(multipart("/api/lieferanten/" + TEST_LIEFERANT_ID + "/bilder").file(datei))
        .andExpect(status().isUnauthorized());

    org.assertj.core.api.Assertions.assertThat(bilderOrdner(TEST_LIEFERANT_ID)).doesNotExist();
  }

  @Test
  @DisplayName("Bild loeschen entfernt Datei und Datensatz")
  void bildLoeschen() throws Exception {
    legeLieferantenBildAn(TEST_LIEFERANT_ID, "kratzer.jpg", 10, 10);
    var bild = registriereBild("kratzer.jpg");
    when(lieferantenRepository.existsById(TEST_LIEFERANT_ID)).thenReturn(true);
    when(lieferantBildRepository.findById(5L)).thenReturn(Optional.of(bild));

    mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
            .delete("/api/lieferanten/" + TEST_LIEFERANT_ID + "/bilder/5"))
        .andExpect(status().isNoContent());

    org.assertj.core.api.Assertions.assertThat(bilderOrdner(TEST_LIEFERANT_ID).resolve("kratzer.jpg")).doesNotExist();
    verify(lieferantBildRepository).delete(bild);
  }

  @Test
  @DisplayName("Bild loeschen mit Path-Traversal im gespeicherten Namen laesst fremde Dateien stehen")
  void bildLoeschenMitTraversal() throws Exception {
    Path daneben = lieferantOrdner(TEST_LIEFERANT_ID).resolve("Rechnung_Muster.pdf");
    Files.createDirectories(daneben.getParent());
    Files.writeString(daneben, "%PDF-1.4");
    var bild = registriereBild("../Rechnung_Muster.pdf");
    when(lieferantenRepository.existsById(TEST_LIEFERANT_ID)).thenReturn(true);
    when(lieferantBildRepository.findById(5L)).thenReturn(Optional.of(bild));

    mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
            .delete("/api/lieferanten/" + TEST_LIEFERANT_ID + "/bilder/5"))
        .andExpect(status().isNoContent());

    org.assertj.core.api.Assertions.assertThat(daneben).exists();
  }

  @Test
  @DisplayName("Bild eines anderen Lieferanten loeschen: 404, Datei bleibt")
  void bildLoeschenFremderLieferant() throws Exception {
    legeLieferantenBildAn(TEST_LIEFERANT_ID, "kratzer.jpg", 10, 10);
    var bild = registriereBild("kratzer.jpg");
    when(lieferantenRepository.existsById(43L)).thenReturn(true);
    when(lieferantBildRepository.findById(5L)).thenReturn(Optional.of(bild));

    mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
            .delete("/api/lieferanten/43/bilder/5"))
        .andExpect(status().isNotFound());

    org.assertj.core.api.Assertions.assertThat(bilderOrdner(TEST_LIEFERANT_ID).resolve("kratzer.jpg")).exists();
    verify(lieferantBildRepository, org.mockito.Mockito.never()).delete(any());
  }

  @Test
  @DisplayName("Dokument-Import: Datei landet unter <upload.path>/lieferanten/<id>/, Name bereinigt")
  void dokumentImportSpeichertImKonfiguriertenOrdner() throws Exception {
    when(lieferantenRepository.findById(TEST_LIEFERANT_ID)).thenReturn(Optional.of(lieferant(TEST_LIEFERANT_ID)));
    when(lieferantDokumentRepository.save(any())).thenAnswer(aufruf -> aufruf.getArgument(0));
    when(lieferantGeschaeftsdokumentRepository.saveAndFlush(any())).thenAnswer(aufruf -> aufruf.getArgument(0));
    var datei = new MockMultipartFile("datei", "../../etc/Rechnung_Muster.pdf", "application/pdf",
        "%PDF-1.4 Muster".getBytes());
    var metadata = new MockMultipartFile("metadata", "", MediaType.APPLICATION_JSON_VALUE,
        "{\"dokumentTyp\":\"RECHNUNG\"}".getBytes());

    mockMvc.perform(multipart("/api/lieferanten/" + TEST_LIEFERANT_ID + "/dokumente/import").file(datei).file(metadata))
        .andExpect(status().isOk());

    var gespeichert = ArgumentCaptor.forClass(LieferantDokument.class);
    verify(lieferantDokumentRepository, org.mockito.Mockito.atLeastOnce()).save(gespeichert.capture());
    LieferantDokument dokument = gespeichert.getValue();
    org.assertj.core.api.Assertions.assertThat(dokument.getOriginalDateiname()).isEqualTo("Rechnung_Muster.pdf");
    org.assertj.core.api.Assertions.assertThat(
        lieferantOrdner(TEST_LIEFERANT_ID).resolve(dokument.getGespeicherterDateiname()))
        .hasContent("%PDF-1.4 Muster");
  }

  @Test
  @DisplayName("Dokument-Import einer XML-E-Rechnung: XML bleibt Original, Anzeige ist die Lesefassung, Daten gelten als XML")
  void dokumentImportXmlErzeugtLesefassung() throws Exception {
    when(lieferantenRepository.findById(TEST_LIEFERANT_ID)).thenReturn(Optional.of(lieferant(TEST_LIEFERANT_ID)));
    when(lieferantDokumentRepository.save(any())).thenAnswer(aufruf -> aufruf.getArgument(0));
    when(lieferantGeschaeftsdokumentRepository.saveAndFlush(any())).thenAnswer(aufruf -> aufruf.getArgument(0));
    when(lesefassung.erzeuge(any(Path.class))).thenReturn("%PDF-1.7 Lesefassung".getBytes());
    var datei = new MockMultipartFile("datei", "../../etc/xrechnung.xml", "text/xml",
        "<Invoice>Musterlieferant GmbH</Invoice>".getBytes());
    var metadata = new MockMultipartFile("metadata", "", MediaType.APPLICATION_JSON_VALUE,
        "{\"dokumentTyp\":\"RECHNUNG\",\"dokumentNummer\":\"RE-2026-0814\"}".getBytes());

    mockMvc.perform(multipart("/api/lieferanten/" + TEST_LIEFERANT_ID + "/dokumente/import").file(datei).file(metadata))
        .andExpect(status().isOk());

    var gespeichert = ArgumentCaptor.forClass(LieferantDokument.class);
    verify(lieferantDokumentRepository, org.mockito.Mockito.atLeastOnce()).save(gespeichert.capture());
    LieferantDokument dokument = gespeichert.getValue();
    org.assertj.core.api.Assertions.assertThat(dokument.isLesefassung()).isTrue();
    org.assertj.core.api.Assertions.assertThat(dokument.getOriginalDateiname()).isEqualTo("xrechnung.pdf");
    org.assertj.core.api.Assertions.assertThat(
        lieferantOrdner(TEST_LIEFERANT_ID).resolve(dokument.getGespeicherterDateiname()))
        .hasContent("%PDF-1.7 Lesefassung");
    org.assertj.core.api.Assertions.assertThat(
        lieferantOrdner(TEST_LIEFERANT_ID).resolve(dokument.getOriginalXmlDateiname()))
        .hasContent("<Invoice>Musterlieferant GmbH</Invoice>");
    var daten = ArgumentCaptor.forClass(org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument.class);
    verify(lieferantGeschaeftsdokumentRepository).saveAndFlush(daten.capture());
    org.assertj.core.api.Assertions.assertThat(daten.getValue().getDatenquelle()).isEqualTo("XML");
    org.assertj.core.api.Assertions.assertThat(daten.getValue().getVerifiziert()).isTrue();
  }

  @Test
  @DisplayName("Dokument-Import XML, Umwandlung scheitert: Beleg entsteht trotzdem mit der XML als Datei")
  void dokumentImportXmlOhneLesefassung() throws Exception {
    when(lieferantenRepository.findById(TEST_LIEFERANT_ID)).thenReturn(Optional.of(lieferant(TEST_LIEFERANT_ID)));
    when(lieferantDokumentRepository.save(any())).thenAnswer(aufruf -> aufruf.getArgument(0));
    when(lieferantGeschaeftsdokumentRepository.saveAndFlush(any())).thenAnswer(aufruf -> aufruf.getArgument(0));
    when(lesefassung.erzeuge(any(Path.class))).thenThrow(new IllegalStateException("FOP"));
    var datei = new MockMultipartFile("datei", "xrechnung.xml", "text/xml", "<Invoice/>".getBytes());
    var metadata = new MockMultipartFile("metadata", "", MediaType.APPLICATION_JSON_VALUE,
        "{\"dokumentTyp\":\"RECHNUNG\"}".getBytes());

    mockMvc.perform(multipart("/api/lieferanten/" + TEST_LIEFERANT_ID + "/dokumente/import").file(datei).file(metadata))
        .andExpect(status().isOk());

    var gespeichert = ArgumentCaptor.forClass(LieferantDokument.class);
    verify(lieferantDokumentRepository, org.mockito.Mockito.atLeastOnce()).save(gespeichert.capture());
    LieferantDokument dokument = gespeichert.getValue();
    org.assertj.core.api.Assertions.assertThat(dokument.isLesefassung()).isFalse();
    org.assertj.core.api.Assertions.assertThat(dokument.getGespeicherterDateiname()).endsWith("_xrechnung.xml");
    org.assertj.core.api.Assertions.assertThat(dokument.getOriginalXmlDateiname())
        .isEqualTo(dokument.getGespeicherterDateiname());
    // Nicht als E-Rechnung lesbar: die Daten gelten nicht als "aus der XML" und nicht als geprueft.
    var daten = ArgumentCaptor.forClass(org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument.class);
    verify(lieferantGeschaeftsdokumentRepository).saveAndFlush(daten.capture());
    org.assertj.core.api.Assertions.assertThat(daten.getValue().getDatenquelle()).isNotEqualTo("XML");
    org.assertj.core.api.Assertions.assertThat(daten.getValue().getVerifiziert()).isNotEqualTo(Boolean.TRUE);
  }

  @Test
  @DisplayName("Dokument-Import: Fehler nach dem Speichern verlaesst die Methode als Ausnahme (Rollback) - Dateien raeumt der Rollback weg, nicht der Controller")
  void dokumentImportFehlerRolltZurueck() throws Exception {
    when(lieferantenRepository.findById(TEST_LIEFERANT_ID)).thenReturn(Optional.of(lieferant(TEST_LIEFERANT_ID)));
    when(lieferantDokumentRepository.save(any())).thenAnswer(aufruf -> aufruf.getArgument(0));
    when(lieferantGeschaeftsdokumentRepository.saveAndFlush(any())).thenThrow(new IllegalStateException("Datenbank"));
    var datei = new MockMultipartFile("datei", "Rechnung.pdf", "application/pdf", "%PDF-1.4 Muster".getBytes());
    var metadata = new MockMultipartFile("metadata", "", MediaType.APPLICATION_JSON_VALUE,
        "{\"dokumentTyp\":\"RECHNUNG\",\"dokumentNummer\":\"RE-1\"}".getBytes());

    org.springframework.transaction.support.TransactionSynchronizationManager.initSynchronization();
    try {
      var ergebnis = mockMvc.perform(multipart("/api/lieferanten/" + TEST_LIEFERANT_ID + "/dokumente/import").file(datei).file(metadata))
          .andExpect(status().isInternalServerError())
          .andReturn();
      // Die Ausnahme verlaesst die @Transactional-Methode: Spring rollt zurueck, die Dokument-Zeile bleibt nicht stehen.
      org.assertj.core.api.Assertions.assertThat(ergebnis.getResolvedException())
          .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
      org.assertj.core.api.Assertions.assertThat(ergebnis.getResponse().getContentAsString()).doesNotContain("Datenbank");
      try (var dateien = java.nio.file.Files.list(lieferantOrdner(TEST_LIEFERANT_ID))) {
        org.assertj.core.api.Assertions.assertThat(dateien).as("bis zum Rollback liegt die Datei da").hasSize(1);
      }
      org.springframework.transaction.support.TransactionSynchronizationUtils.invokeAfterCompletion(
          org.springframework.transaction.support.TransactionSynchronizationManager.getSynchronizations(),
          org.springframework.transaction.support.TransactionSynchronization.STATUS_ROLLED_BACK);
    } finally {
      org.springframework.transaction.support.TransactionSynchronizationManager.clearSynchronization();
    }

    try (var dateien = java.nio.file.Files.list(lieferantOrdner(TEST_LIEFERANT_ID))) {
      org.assertj.core.api.Assertions.assertThat(dateien).isEmpty();
    }
  }

  @Test
  @DisplayName("PDF kommt spaeter von Hand: ersetzt die Lesefassung des vorhandenen Belegs statt 409")
  void dokumentImportPdfErsetztLesefassung() throws Exception {
    var lieferant = lieferant(TEST_LIEFERANT_ID);
    when(lieferantenRepository.findById(TEST_LIEFERANT_ID)).thenReturn(Optional.of(lieferant));
    var beleg = new LieferantDokument();
    beleg.setId(77L);
    beleg.setLieferant(lieferant);
    beleg.setTyp(org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.RECHNUNG);
    beleg.setGespeicherterDateiname("uuid_xrechnung.pdf");
    beleg.setOriginalXmlDateiname("uuid_xrechnung.xml");
    beleg.setLesefassung(true);
    var daten = new org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument();
    daten.setDokument(beleg);
    daten.setDokumentNummer("RE-2026-0814");
    daten.setDatenquelle("XML");
    java.nio.file.Files.createDirectories(lieferantOrdner(TEST_LIEFERANT_ID));
    java.nio.file.Files.writeString(lieferantOrdner(TEST_LIEFERANT_ID).resolve("uuid_xrechnung.pdf"), "%PDF-1.7 Lesefassung");
    java.nio.file.Files.writeString(lieferantOrdner(TEST_LIEFERANT_ID).resolve("uuid_xrechnung.xml"), "<Invoice/>");
    when(lieferantGeschaeftsdokumentRepository.existsByLieferantIdAndDokumentNummer(TEST_LIEFERANT_ID, "RE-2026-0814"))
        .thenReturn(true);
    when(lieferantGeschaeftsdokumentRepository.findByLieferantIdAndDokumentNummer(TEST_LIEFERANT_ID, "RE-2026-0814"))
        .thenReturn(java.util.List.of(daten));
    when(lieferantDokumentRepository.save(any())).thenAnswer(aufruf -> aufruf.getArgument(0));
    var datei = new MockMultipartFile("datei", "Rechnung.pdf", "application/pdf", "%PDF-1.4 vom Lieferanten".getBytes());
    var metadata = new MockMultipartFile("metadata", "", MediaType.APPLICATION_JSON_VALUE,
        "{\"dokumentTyp\":\"RECHNUNG\",\"dokumentNummer\":\"RE-2026-0814\"}".getBytes());

    mockMvc.perform(multipart("/api/lieferanten/" + TEST_LIEFERANT_ID + "/dokumente/import").file(datei).file(metadata))
        .andExpect(status().isOk());

    org.assertj.core.api.Assertions.assertThat(beleg.isLesefassung()).isFalse();
    org.assertj.core.api.Assertions.assertThat(beleg.getOriginalDateiname()).isEqualTo("Rechnung.pdf");
    org.assertj.core.api.Assertions.assertThat(
        lieferantOrdner(TEST_LIEFERANT_ID).resolve(beleg.getGespeicherterDateiname())).hasContent("%PDF-1.4 vom Lieferanten");
    org.assertj.core.api.Assertions.assertThat(lieferantOrdner(TEST_LIEFERANT_ID).resolve("uuid_xrechnung.xml")).exists();
    org.assertj.core.api.Assertions.assertThat(daten.getDatenquelle()).isEqualTo("XML");
    verify(lieferantGeschaeftsdokumentRepository, org.mockito.Mockito.never()).saveAndFlush(any());
  }

  @Test
  @DisplayName("Import einer geaenderten AB mit gleicher Nummer: neue Fassung statt 409")
  void dokumentImportGeaenderteAbWirdAngelegt() throws Exception {
    when(lieferantenRepository.findById(TEST_LIEFERANT_ID)).thenReturn(Optional.of(lieferant(TEST_LIEFERANT_ID)));
    var alt = new LieferantDokument();
    alt.setId(56L);
    alt.setTyp(org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG);
    var daten = new org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument();
    daten.setId(56L);
    daten.setDokument(alt);
    daten.setBetragBrutto(new java.math.BigDecimal("1190.00"));
    when(lieferantGeschaeftsdokumentRepository.existsByLieferantIdAndDokumentNummer(TEST_LIEFERANT_ID, "AB-1184"))
        .thenReturn(true);
    when(lieferantGeschaeftsdokumentRepository.findByLieferantIdAndDokumentNummer(TEST_LIEFERANT_ID, "AB-1184"))
        .thenReturn(java.util.List.of(daten));
    when(lieferantDokumentRepository.save(any())).thenAnswer(aufruf -> aufruf.getArgument(0));
    when(lieferantGeschaeftsdokumentRepository.saveAndFlush(any())).thenAnswer(aufruf -> aufruf.getArgument(0));
    var datei = new MockMultipartFile("datei", "AB.pdf", "application/pdf", "%PDF-1.4 Muster".getBytes());
    var metadata = new MockMultipartFile("metadata", "", MediaType.APPLICATION_JSON_VALUE,
        "{\"dokumentTyp\":\"AUFTRAGSBESTAETIGUNG\",\"dokumentNummer\":\"AB-1184\",\"betragBrutto\":1166.20}".getBytes());

    mockMvc.perform(multipart("/api/lieferanten/" + TEST_LIEFERANT_ID + "/dokumente/import").file(datei).file(metadata))
        .andExpect(status().isOk());

    verify(lieferantGeschaeftsdokumentRepository).saveAndFlush(any());
  }

  @Test
  @DisplayName("Gleiche Nummer und der Beleg hat schon ein PDF: weiterhin 409, nichts gespeichert")
  void dokumentImportDuplikatBleibt409() throws Exception {
    when(lieferantenRepository.findById(TEST_LIEFERANT_ID)).thenReturn(Optional.of(lieferant(TEST_LIEFERANT_ID)));
    when(lieferantGeschaeftsdokumentRepository.existsByLieferantIdAndDokumentNummer(TEST_LIEFERANT_ID, "RE-2026-0814"))
        .thenReturn(true);
    var datei = new MockMultipartFile("datei", "Rechnung.pdf", "application/pdf", "%PDF-1.4 Muster".getBytes());
    var metadata = new MockMultipartFile("metadata", "", MediaType.APPLICATION_JSON_VALUE,
        "{\"dokumentTyp\":\"RECHNUNG\",\"dokumentNummer\":\"RE-2026-0814\"}".getBytes());

    mockMvc.perform(multipart("/api/lieferanten/" + TEST_LIEFERANT_ID + "/dokumente/import").file(datei).file(metadata))
        .andExpect(status().isConflict());

    org.assertj.core.api.Assertions.assertThat(lieferantOrdner(TEST_LIEFERANT_ID)).doesNotExist();
  }

  @Test
  @DisplayName("Dokument-Import: Wer hochlaedt, steht am Dokument")
  void dokumentImportMerktSichWerHochlaedt() throws Exception {
    when(lieferantenRepository.findById(TEST_LIEFERANT_ID)).thenReturn(Optional.of(lieferant(TEST_LIEFERANT_ID)));
    when(lieferantDokumentRepository.save(any())).thenAnswer(aufruf -> aufruf.getArgument(0));
    when(lieferantGeschaeftsdokumentRepository.saveAndFlush(any())).thenAnswer(aufruf -> aufruf.getArgument(0));
    var mitarbeiter = new org.example.kalkulationsprogramm.domain.Mitarbeiter();
    var anmeldung = new org.springframework.security.authentication.UsernamePasswordAuthenticationToken("max", null);
    when(angemeldeterMitarbeiter.handelnderMitarbeiter(anmeldung)).thenReturn(Optional.of(mitarbeiter));
    var metadata = new MockMultipartFile("metadata", "", MediaType.APPLICATION_JSON_VALUE,
        "{\"dokumentTyp\":\"RECHNUNG\"}".getBytes());

    mockMvc.perform(multipart("/api/lieferanten/" + TEST_LIEFERANT_ID + "/dokumente/import")
            .file(new MockMultipartFile("datei", "Rechnung.pdf", "application/pdf", "%PDF-1.4 Muster".getBytes()))
            .file(metadata).principal(anmeldung))
        .andExpect(status().isOk());

    var gespeichert = ArgumentCaptor.forClass(LieferantDokument.class);
    verify(lieferantDokumentRepository, org.mockito.Mockito.atLeastOnce()).save(gespeichert.capture());
    org.assertj.core.api.Assertions.assertThat(gespeichert.getValue().getUploadedBy()).isSameAs(mitarbeiter);
  }

  @Test
  @DisplayName("Dokument-Import: JPG und PNG gehen auch, der Typ vom Browser zaehlt nicht")
  void dokumentImportMitFoto() throws Exception {
    when(lieferantenRepository.findById(TEST_LIEFERANT_ID)).thenReturn(Optional.of(lieferant(TEST_LIEFERANT_ID)));
    when(lieferantDokumentRepository.save(any())).thenAnswer(aufruf -> aufruf.getArgument(0));
    when(lieferantGeschaeftsdokumentRepository.saveAndFlush(any())).thenAnswer(aufruf -> aufruf.getArgument(0));
    var metadata = new MockMultipartFile("metadata", "", MediaType.APPLICATION_JSON_VALUE,
        "{\"dokumentNummer\":\"RE-7\",\"bereitsGezahlt\":null}".getBytes());

    for (var foto : List.of(
        new MockMultipartFile("datei", "Foto.JPG", "application/octet-stream", new byte[] { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 1 }),
        new MockMultipartFile("datei", "Foto.png", "image/png", new byte[] { (byte) 0x89, 'P', 'N', 'G', 1 }))) {
      mockMvc.perform(multipart("/api/lieferanten/" + TEST_LIEFERANT_ID + "/dokumente/import").file(foto).file(metadata))
          .andExpect(status().isOk());
    }

    var daten = ArgumentCaptor.forClass(org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument.class);
    verify(lieferantGeschaeftsdokumentRepository, org.mockito.Mockito.times(2)).saveAndFlush(daten.capture());
    org.assertj.core.api.Assertions.assertThat(daten.getValue().istVonHandGeprueft()).isTrue();
    org.assertj.core.api.Assertions.assertThat(daten.getValue().getBezahlt()).isNotEqualTo(Boolean.TRUE);
  }

  @org.junit.jupiter.params.ParameterizedTest
  @org.junit.jupiter.params.provider.ValueSource(strings = {
      "{\"dokumentNummer\":\"%s\"}", "{\"bestellnummer\":\"%s\"}", "{\"referenzNummer\":\"%s\"}", "{\"zahlungsart\":\"%s\"}",
      "{\"betragBrutto\":99999999999}", "{\"betragNetto\":-99999999999}", "{\"skontoProzent\":1000}", "{\"mwstSatz\":101}",
      "{\"skontoTage\":-1}", "{\"nettoTage\":-1}" })
  @DisplayName("Dokument-Import: Angaben, die nicht in die Datenbank passen: 400 mit Satz, nichts gespeichert")
  void dokumentImportMitZuLangenAngaben(String angaben) throws Exception {
    when(lieferantenRepository.findById(TEST_LIEFERANT_ID)).thenReturn(Optional.of(lieferant(TEST_LIEFERANT_ID)));
    var datei = new MockMultipartFile("datei", "Rechnung.pdf", "application/pdf", "%PDF-1.4 Muster".getBytes());
    var metadata = new MockMultipartFile("metadata", "", MediaType.APPLICATION_JSON_VALUE,
        angaben.formatted("x".repeat(51)).getBytes());

    mockMvc.perform(multipart("/api/lieferanten/" + TEST_LIEFERANT_ID + "/dokumente/import").file(datei).file(metadata))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").isNotEmpty());

    verify(lieferantDokumentRepository, org.mockito.Mockito.never()).save(any());
  }

  @org.junit.jupiter.params.ParameterizedTest
  @org.junit.jupiter.params.provider.ValueSource(strings = { "analyze", "import" })
  @DisplayName("Analyse und Import: leere oder andere Datei: 400 mit verstaendlicher Meldung")
  void falscheDateiIst400(String weg) throws Exception {
    when(lieferantenRepository.existsById(TEST_LIEFERANT_ID)).thenReturn(true);
    when(lieferantenRepository.findById(TEST_LIEFERANT_ID)).thenReturn(Optional.of(lieferant(TEST_LIEFERANT_ID)));
    var metadata = new MockMultipartFile("metadata", "", MediaType.APPLICATION_JSON_VALUE, "{}".getBytes());

    for (var falsch : List.of(new MockMultipartFile("datei", "Rechnung.pdf", "application/pdf", new byte[0]),
        new MockMultipartFile("datei", "schad.exe", "application/pdf", "MZ".getBytes()),
        new MockMultipartFile("datei", "getarnt.pdf", "application/pdf", "MZ kein PDF".getBytes()))) {
      mockMvc.perform(multipart("/api/lieferanten/" + TEST_LIEFERANT_ID + "/dokumente/" + weg).file(falsch).file(metadata))
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.message").isNotEmpty());
    }
    verifyNoInteractions(dateiablage);
  }

  @Test
  @DisplayName("Dokument-Import fuer unbekannten Lieferanten: 404, nichts gespeichert")
  void dokumentImportUnbekannterLieferant() throws Exception {
    when(lieferantenRepository.findById(any())).thenReturn(Optional.empty());
    var datei = new MockMultipartFile("datei", "Rechnung.pdf", "application/pdf", new byte[] { 1 });
    var metadata = new MockMultipartFile("metadata", "", MediaType.APPLICATION_JSON_VALUE, "{}".getBytes());

    mockMvc.perform(multipart("/api/lieferanten/0/dokumente/import").file(datei).file(metadata))
        .andExpect(status().isNotFound());

    verifyNoInteractions(dateiablage);
  }

  @Nested
  @DisplayName("Positionssuche in den Dokumenten eines Lieferanten")
  class Positionssuche {

    private org.springframework.security.authentication.UsernamePasswordAuthenticationToken angemeldet() {
      var principal = new org.example.kalkulationsprogramm.config.FrontendUserPrincipal(
          70L, "max.mustermann@example.com", "Max Mustermann", "", true, java.util.Set.of());
      return new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
          principal, null, principal.getAuthorities());
    }

    @Test
    @DisplayName("Ohne Anmeldung (keine Sitzung, kein/ungültiger Token): 401")
    void ohneAnmeldung401() throws Exception {
      when(lieferantDokumentZugriffService.sichtbareTypen(any(), any())).thenReturn(Optional.empty());

      mockMvc.perform(get("/api/lieferanten/5/dokumente/positionssuche").param("q", "Flachstahl"))
          .andExpect(status().isUnauthorized());
      mockMvc.perform(get("/api/lieferanten/5/dokumente/positionssuche").param("q", "Flachstahl")
              .param("token", "ungueltig"))
          .andExpect(status().isUnauthorized());
      verifyNoInteractions(dokumentSucheService);
    }

    @Test
    @DisplayName("Angemeldete Sitzung ohne Token: Treffer mit Trefferzeile, alle Typen")
    void liefertTreffer() throws Exception {
      when(lieferantenRepository.existsById(5L)).thenReturn(true);
      when(dokumentSucheService.suchePositionen(eq("Flachstahl"), eq(5L), any(), any(), any())).thenReturn(java.util.Map.of(11L,
          new org.example.kalkulationsprogramm.dto.PositionsTrefferDto(11L,
              "Flachstahl 50x5 · S235JR · Charge 123456", 2)));

      mockMvc.perform(get("/api/lieferanten/5/dokumente/positionssuche").param("q", "Flachstahl")
              .principal(angemeldet()))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$[0].dokumentId").value(11))
          .andExpect(jsonPath("$[0].trefferText").value("Flachstahl 50x5 · S235JR · Charge 123456"))
          .andExpect(jsonPath("$[0].weitereTreffer").value(2));
    }

    @Test
    @DisplayName("Mit Token: Suche mit den Rechten des Mitarbeiters")
    void mitTokenRechteDesMitarbeiters() throws Exception {
      when(lieferantenRepository.existsById(5L)).thenReturn(true);
      var typen = java.util.EnumSet.of(org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.LIEFERSCHEIN);
      when(lieferantDokumentZugriffService.sichtbareTypen(eq("tok"), any())).thenReturn(Optional.of(typen));
      when(dokumentSucheService.suchePositionen("123456", 5L, typen, null, null)).thenReturn(java.util.Map.of());

      mockMvc.perform(get("/api/lieferanten/5/dokumente/positionssuche").param("q", "123456").param("token", "tok"))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$").isEmpty());
      verify(dokumentSucheService).suchePositionen("123456", 5L, typen, null, null);
    }

    @Test
    @DisplayName("Unbekannter Lieferant (auch 0, negativ, Long.MAX_VALUE) liefert 404")
    void unbekannterLieferant() throws Exception {
      for (String id : List.of("0", "-1", String.valueOf(Long.MAX_VALUE))) {
        mockMvc.perform(get("/api/lieferanten/" + id + "/dokumente/positionssuche").param("q", "Flachstahl")
                .principal(angemeldet()))
            .andExpect(status().isNotFound());
      }
      verifyNoInteractions(dokumentSucheService);
    }

    @Test
    @DisplayName("SQL-Injection, XSS und Überlänge werden als normaler Suchtext durchgereicht")
    void boeseEingabenSindNurText() throws Exception {
      when(lieferantenRepository.existsById(5L)).thenReturn(true);
      when(dokumentSucheService.suchePositionen(org.mockito.ArgumentMatchers.anyString(), eq(5L),
          any(), any(), any())).thenReturn(java.util.Map.of());

      for (String q : List.of("'; DROP TABLE x; --", "<script>alert(1)</script>", "a".repeat(10_001))) {
        mockMvc.perform(get("/api/lieferanten/5/dokumente/positionssuche").param("q", q).principal(angemeldet()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$").isEmpty());
      }
    }

    @Test
    @DisplayName("Ohne Suchbegriff: 200 mit leerer Liste")
    void ohneSuchbegriff() throws Exception {
      when(lieferantenRepository.existsById(5L)).thenReturn(true);
      when(dokumentSucheService.suchePositionen(org.mockito.ArgumentMatchers.isNull(), eq(5L),
          any(), any(), any())).thenReturn(java.util.Map.of());

      mockMvc.perform(get("/api/lieferanten/5/dokumente/positionssuche").principal(angemeldet()))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$").isEmpty());
    }
  }

  private LieferantDokument pdfBelegOhneXml(String originalXml) throws Exception {
    var lieferant = lieferant(TEST_LIEFERANT_ID);
    when(lieferantenRepository.findById(TEST_LIEFERANT_ID)).thenReturn(Optional.of(lieferant));
    var beleg = new LieferantDokument();
    beleg.setId(78L);
    beleg.setLieferant(lieferant);
    beleg.setTyp(org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.RECHNUNG);
    beleg.setOriginalDateiname("Rechnung.pdf");
    beleg.setGespeicherterDateiname("uuid_Rechnung.pdf");
    beleg.setOriginalXmlDateiname(originalXml);
    var daten = new org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument();
    daten.setDokument(beleg);
    daten.setDokumentNummer("RE-2026-0814");
    daten.setDatenquelle("AI");
    daten.setBetragBrutto(new java.math.BigDecimal("111.11"));
    beleg.setGeschaeftsdaten(daten);
    java.nio.file.Files.createDirectories(lieferantOrdner(TEST_LIEFERANT_ID));
    when(lieferantGeschaeftsdokumentRepository.existsByLieferantIdAndDokumentNummer(TEST_LIEFERANT_ID, "RE-2026-0814"))
        .thenReturn(true);
    org.mockito.Mockito.lenient().when(lieferantGeschaeftsdokumentRepository
        .findByLieferantIdAndDokumentNummer(TEST_LIEFERANT_ID, "RE-2026-0814")).thenReturn(java.util.List.of(daten));
    org.mockito.Mockito.lenient().when(lieferantDokumentRepository.save(any())).thenAnswer(aufruf -> aufruf.getArgument(0));
    return beleg;
  }

  private static MockMultipartFile importMetadaten(String nummer) {
    return new MockMultipartFile("metadata", "", MediaType.APPLICATION_JSON_VALUE,
        ("{\"dokumentTyp\":\"RECHNUNG\",\"dokumentNummer\":\"" + nummer + "\",\"betragBrutto\":357.00}").getBytes());
  }

  private static MockMultipartFile musterXml() throws Exception {
    return new MockMultipartFile("datei", "xrechnung.xml", "application/xml",
        java.nio.file.Files.readAllBytes(Path.of("src/test/resources/erechnung/xrechnung-cii.xml")));
  }

  @Test
  @DisplayName("Erst PDF, spaeter XML von Hand: die XML wird am vorhandenen Beleg vermerkt (200), Daten und PDF bleiben")
  void dokumentImportSpaetereXmlWirdVermerkt() throws Exception {
    var beleg = pdfBelegOhneXml(null);

    mockMvc.perform(multipart("/api/lieferanten/" + TEST_LIEFERANT_ID + "/dokumente/import")
            .file(musterXml()).file(importMetadaten("RE-2026-0814")))
        .andExpect(status().isOk());

    org.assertj.core.api.Assertions.assertThat(beleg.getOriginalXmlDateiname()).endsWith("xrechnung.xml");
    org.assertj.core.api.Assertions.assertThat(lieferantOrdner(TEST_LIEFERANT_ID).resolve(beleg.getOriginalXmlDateiname()))
        .hasSameBinaryContentAs(Path.of("src/test/resources/erechnung/xrechnung-cii.xml"));
    org.assertj.core.api.Assertions.assertThat(beleg.getGespeicherterDateiname()).isEqualTo("uuid_Rechnung.pdf");
    org.assertj.core.api.Assertions.assertThat(beleg.isLesefassung()).isFalse();
    org.assertj.core.api.Assertions.assertThat(beleg.getGeschaeftsdaten().getBetragBrutto()).isEqualByComparingTo("111.11");
    org.assertj.core.api.Assertions.assertThat(beleg.getGeschaeftsdaten().getDatenquelle()).isEqualTo("AI");
    verify(lieferantGeschaeftsdokumentRepository, org.mockito.Mockito.never()).saveAndFlush(any());
    verify(lesefassung, org.mockito.Mockito.never()).erzeuge(any(Path.class));
  }

  @Test
  @DisplayName("XML von Hand zu einem Beleg, der schon eine XML hat: weiterhin 409, nichts gespeichert")
  void dokumentImportZweiteXmlBleibt409() throws Exception {
    var beleg = pdfBelegOhneXml("uuid_erste.xml");

    mockMvc.perform(multipart("/api/lieferanten/" + TEST_LIEFERANT_ID + "/dokumente/import")
            .file(musterXml()).file(importMetadaten("RE-2026-0814")))
        .andExpect(status().isConflict());

    org.assertj.core.api.Assertions.assertThat(beleg.getOriginalXmlDateiname()).isEqualTo("uuid_erste.xml");
    try (var dateien = java.nio.file.Files.list(lieferantOrdner(TEST_LIEFERANT_ID))) {
      org.assertj.core.api.Assertions.assertThat(dateien).isEmpty();
    }
  }

  @Test
  @DisplayName("XML von Hand, deren Rechnungsnummer nicht zur angegebenen passt: 409, nichts wird vermerkt oder gespeichert")
  void dokumentImportFremdeXmlWirdNichtVermerkt() throws Exception {
    var beleg = pdfBelegOhneXml(null);
    var fremd = new MockMultipartFile("datei", "andere.xml", "application/xml",
        java.nio.file.Files.readAllBytes(Path.of("src/test/resources/erechnung/xrechnung-ubl.xml")));

    mockMvc.perform(multipart("/api/lieferanten/" + TEST_LIEFERANT_ID + "/dokumente/import")
            .file(fremd).file(importMetadaten("RE-2026-0814")))
        .andExpect(status().isConflict());

    org.assertj.core.api.Assertions.assertThat(beleg.getOriginalXmlDateiname()).isNull();
    try (var dateien = java.nio.file.Files.list(lieferantOrdner(TEST_LIEFERANT_ID))) {
      org.assertj.core.api.Assertions.assertThat(dateien).isEmpty();
    }
  }
}
