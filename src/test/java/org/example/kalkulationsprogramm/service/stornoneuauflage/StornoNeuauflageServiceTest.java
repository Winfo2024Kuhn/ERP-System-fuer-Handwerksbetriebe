package org.example.kalkulationsprogramm.service.stornoneuauflage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AbrechnungsverlaufDto;
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AusgangsGeschaeftsDokumentErstellenDto;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentAuditService;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentService;
import org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class StornoNeuauflageServiceTest {

    private static final String POSITIONEN = "{\"blocks\":[{\"id\":\"vor\",\"type\":\"TEXT\",\"textbausteinRolle\":\"VOR\","
            + "\"content\":\"Sehr geehrter Herr Mustermann\"},{\"id\":\"a\",\"type\":\"SERVICE\",\"quantity\":2,\"price\":500}]}";

    @Mock private AusgangsGeschaeftsDokumentService dokumentService;
    @Mock private ProjektpreisService projektpreisService;
    @Mock private AusgangsGeschaeftsDokumentRepository dokumentRepository;
    @Mock private AusgangsGeschaeftsDokumentAuditService auditService;
    @Mock private FrontendUserProfileRepository benutzerRepository;

    private StornoNeuauflageService service;

    @BeforeEach
    void setUp() {
        service = new StornoNeuauflageService(dokumentService, projektpreisService, dokumentRepository, auditService, benutzerRepository);
    }

    private static AusgangsGeschaeftsDokument dokument(Long id, AusgangsGeschaeftsDokumentTyp typ, String nummer) {
        AusgangsGeschaeftsDokument d = new AusgangsGeschaeftsDokument();
        d.setId(id);
        d.setTyp(typ);
        d.setDokumentNummer(nummer);
        return d;
    }

    /** Gebuchte, stornierte Rechnung RE-2026-014 an der AB, mit Kunde, Projekt und Anfrage. */
    private AusgangsGeschaeftsDokument stornierteRechnung(AusgangsGeschaeftsDokumentTyp typ) {
        AusgangsGeschaeftsDokument ab = dokument(5L, AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, "AB-2026-003");
        AusgangsGeschaeftsDokument original = dokument(14L, typ, "RE-2026-014");
        original.setVorgaenger(ab);
        original.setGebucht(true);
        original.setStorniert(true);
        original.setBetreff("Geländer Max Mustermann");
        original.setBetragNetto(new BigDecimal("1000.00"));
        original.setMwstSatz(new BigDecimal("0.07"));
        original.setZahlungszielTage(21);
        original.setLeistungsdatum(LocalDate.of(2026, 12, 1));
        original.setLeistungsdatumBis(LocalDate.of(2026, 12, 15));
        original.setHtmlInhalt("<p>Rechnung</p>");
        original.setPositionenJson(POSITIONEN);
        original.setRechnungsadresseOverride("Max Mustermann\nMusterweg 1\n12345 Musterstadt");
        Kunde kunde = new Kunde();
        kunde.setId(7L);
        original.setKunde(kunde);
        Projekt projekt = new Projekt();
        projekt.setId(8L);
        original.setProjekt(projekt);
        Anfrage anfrage = new Anfrage();
        anfrage.setId(9L);
        original.setAnfrage(anfrage);
        given(dokumentRepository.sperreZumErsetzen(14L)).willReturn(Optional.of(original));
        return original;
    }

    private AusgangsGeschaeftsDokument neuerEntwurf(AusgangsGeschaeftsDokumentTyp typ) {
        AusgangsGeschaeftsDokument neu = dokument(20L, typ, "RE-2026-020");
        neu.setPositionenJson("{\"blocks\":[],\"standardTextbausteineErneuern\":true}");
        given(dokumentService.erstellen(any(AusgangsGeschaeftsDokumentErstellenDto.class), eq(42L), eq("10.0.0.1"), any()))
                .willAnswer(i -> {
                    neu.setErsatzFuer(i.getArgument(3)); // setzt erstellen() schon vor der Nummernvergabe
                    return neu;
                });
        given(dokumentRepository.saveAndFlush(neu)).willReturn(neu);
        return neu;
    }

    private static void erwarteStatus(Runnable aufruf, HttpStatus status, String meldung) {
        assertThatThrownBy(aufruf::run)
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(status);
                    assertThat(e.getReason()).isEqualTo(meldung);
                });
    }

    @Test
    @DisplayName("Übernimmt Typ, Inhalte, Kunde, Projekt, Anfrage und den Vorgänger der stornierten Rechnung")
    void uebernimmtInhalte() {
        AusgangsGeschaeftsDokument original = stornierteRechnung(AusgangsGeschaeftsDokumentTyp.TEILRECHNUNG);
        neuerEntwurf(AusgangsGeschaeftsDokumentTyp.TEILRECHNUNG);

        service.neuAusStorno(14L, 42L, "10.0.0.1");

        ArgumentCaptor<AusgangsGeschaeftsDokumentErstellenDto> captor =
                ArgumentCaptor.forClass(AusgangsGeschaeftsDokumentErstellenDto.class);
        verify(dokumentService).erstellen(captor.capture(), eq(42L), eq("10.0.0.1"), org.mockito.ArgumentMatchers.same(original));
        AusgangsGeschaeftsDokumentErstellenDto dto = captor.getValue();
        assertThat(dto.getTyp()).isEqualTo(AusgangsGeschaeftsDokumentTyp.TEILRECHNUNG);
        assertThat(dto.getVorgaengerId()).isEqualTo(5L);
        assertThat(dto.getDatum()).as("Datum heute setzt erstellen()").isNull();
        assertThat(dto.getBetreff()).isEqualTo(original.getBetreff());
        assertThat(dto.getBetragNetto()).isEqualByComparingTo("1000.00");
        assertThat(dto.getZahlungszielTage()).isEqualTo(21);
        assertThat(dto.getLeistungsdatum()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(dto.getLeistungsdatumBis()).isEqualTo(LocalDate.of(2026, 12, 15));
        assertThat(dto.getHtmlInhalt()).isEqualTo("<p>Rechnung</p>");
        assertThat(dto.getPositionenJson()).isEqualTo(POSITIONEN);
        assertThat(dto.getRechnungsadresseOverride()).isEqualTo(original.getRechnungsadresseOverride());
        assertThat(dto.getKundeId()).isEqualTo(7L);
        assertThat(dto.getProjektId()).isEqualTo(8L);
        assertThat(dto.getAnfrageId()).isEqualTo(9L);
    }

    @Test
    @DisplayName("Verknüpft den Entwurf mit der stornierten Rechnung, behält die Textbausteine und schreibt den Grund ins Protokoll")
    void verknuepftUndProtokolliert() {
        AusgangsGeschaeftsDokument original = stornierteRechnung(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
        AusgangsGeschaeftsDokument neu = neuerEntwurf(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
        FrontendUserProfile max = new FrontendUserProfile();
        given(benutzerRepository.findById(42L)).willReturn(Optional.of(max));

        AusgangsGeschaeftsDokument ergebnis = service.neuAusStorno(14L, 42L, "10.0.0.1");

        assertThat(ergebnis).isSameAs(neu);
        assertThat(neu.getErsatzFuer()).isSameAs(original);
        assertThat(neu.getPositionenJson()).as("Textbausteine der stornierten Rechnung bleiben").isEqualTo(POSITIONEN);
        verify(dokumentRepository).saveAndFlush(neu);
        verify(auditService).protokolliereAenderung(neu, max, "Neu angelegt als Ersatz für RE-2026-014", "10.0.0.1");
    }

    @Test
    @DisplayName("Ohne Vorgänger (eigenständige Rechnung) bekommt auch der Ersatz keinen")
    void ohneVorgaenger() {
        AusgangsGeschaeftsDokument original = stornierteRechnung(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
        original.setVorgaenger(null);
        neuerEntwurf(AusgangsGeschaeftsDokumentTyp.RECHNUNG);

        service.neuAusStorno(14L, 42L, "10.0.0.1");

        ArgumentCaptor<AusgangsGeschaeftsDokumentErstellenDto> captor =
                ArgumentCaptor.forClass(AusgangsGeschaeftsDokumentErstellenDto.class);
        verify(dokumentService).erstellen(captor.capture(), anyLong(), any(), any());
        assertThat(captor.getValue().getVorgaengerId()).isNull();
        verify(dokumentService, never()).getAbrechnungsverlauf(anyLong());
    }

    @Test
    @DisplayName("Schlussrechnung: Betrag wie beim normalen Anlegen = aktueller Restbetrag des Vorgangs")
    void schlussrechnungMitRestbetrag() {
        stornierteRechnung(AusgangsGeschaeftsDokumentTyp.SCHLUSSRECHNUNG);
        AusgangsGeschaeftsDokument neu = neuerEntwurf(AusgangsGeschaeftsDokumentTyp.SCHLUSSRECHNUNG);
        neu.setBetragNetto(new BigDecimal("1800.00"));
        AbrechnungsverlaufDto verlauf = new AbrechnungsverlaufDto();
        verlauf.setRestbetrag(new BigDecimal("1800.00"));
        given(dokumentService.getAbrechnungsverlauf(5L)).willReturn(verlauf);

        service.neuAusStorno(14L, 42L, "10.0.0.1");

        ArgumentCaptor<AusgangsGeschaeftsDokumentErstellenDto> captor =
                ArgumentCaptor.forClass(AusgangsGeschaeftsDokumentErstellenDto.class);
        verify(dokumentService).erstellen(captor.capture(), anyLong(), any(), any());
        assertThat(captor.getValue().getBetragNetto()).isEqualByComparingTo("1800.00");
        assertThat(captor.getValue().getPositionenJson()).isEqualTo(POSITIONEN);
        assertThat(neu.getBetragNetto()).as("Betrag aus erstellen() (Restbetrag) bleibt").isEqualByComparingTo("1800.00");
    }

    @ParameterizedTest
    @ValueSource(longs = { 0L, -1L, Long.MAX_VALUE })
    @DisplayName("Ungültige oder unbekannte IDs → 404")
    void ungueltigeIds(long id) {
        erwarteStatus(() -> service.neuAusStorno(id, 42L, null), HttpStatus.NOT_FOUND, "Die Rechnung wurde nicht gefunden.");
        verifyNoInteractions(dokumentService, projektpreisService);
    }

    @Test
    @DisplayName("null-ID → 404")
    void nullId() {
        erwarteStatus(() -> service.neuAusStorno(null, 42L, null), HttpStatus.NOT_FOUND, "Die Rechnung wurde nicht gefunden.");
    }

    @ParameterizedTest
    @EnumSource(value = AusgangsGeschaeftsDokumentTyp.class,
            names = { "GUTSCHRIFT", "ANGEBOT", "AUFTRAGSBESTAETIGUNG", "NACHTRAGSANGEBOT" })
    @DisplayName("Gutschrift, Stornorechnung und Angebote/ABs → 400")
    void falscherTyp(AusgangsGeschaeftsDokumentTyp typ) {
        AusgangsGeschaeftsDokument d = dokument(14L, typ, "X-1");
        d.setStorniert(true);
        given(dokumentRepository.sperreZumErsetzen(14L)).willReturn(Optional.of(d));

        erwarteStatus(() -> service.neuAusStorno(14L, 42L, null), HttpStatus.BAD_REQUEST,
                "Nur Rechnungen lassen sich so neu anlegen. Gutschriften und Stornorechnungen nicht.");
        verifyNoInteractions(dokumentService, projektpreisService);
    }

    @Test
    @DisplayName("Nicht stornierte Rechnung → 400")
    void nichtStorniert() {
        stornierteRechnung(AusgangsGeschaeftsDokumentTyp.RECHNUNG).setStorniert(false);

        erwarteStatus(() -> service.neuAusStorno(14L, 42L, null), HttpStatus.BAD_REQUEST,
                "Nur stornierte Rechnungen lassen sich als Vorlage für eine neue Rechnung nutzen.");
        verifyNoInteractions(dokumentService, projektpreisService);
    }

    @Test
    @DisplayName("Es gibt schon einen Ersatz → 409 mit dessen Nummer")
    void schonErsetzt() {
        stornierteRechnung(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
        given(dokumentRepository.findFirstByErsatzFuerId(14L))
                .willReturn(Optional.of(dokument(20L, AusgangsGeschaeftsDokumentTyp.RECHNUNG, "RE-2026-020")));

        erwarteStatus(() -> service.neuAusStorno(14L, 42L, null), HttpStatus.CONFLICT,
                "Zu dieser Rechnung gibt es schon die neue Rechnung RE-2026-020. Bitte diese öffnen.");
        verifyNoInteractions(dokumentService, projektpreisService);
    }

    @Test
    @DisplayName("Gleichzeitiger Doppelklick: verletzter eindeutiger Index → 409")
    void eindeutigerIndexVerletzt() {
        stornierteRechnung(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
        AusgangsGeschaeftsDokument neu = neuerEntwurf(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
        given(dokumentRepository.saveAndFlush(neu)).willThrow(new DataIntegrityViolationException("uk_ersatz_fuer"));

        assertThatThrownBy(() -> service.neuAusStorno(14L, 42L, "10.0.0.1"))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
        verify(auditService, never()).protokolliereAenderung(any(), any(), any(), any());
    }

    @Test
    @DisplayName("Regel aus erstellen() ohne Status (z. B. Restbetrag) → 400 mit deren Meldung")
    void regelOhneStatusWird400() {
        stornierteRechnung(AusgangsGeschaeftsDokumentTyp.TEILRECHNUNG);
        given(dokumentService.erstellen(any(), anyLong(), any(), any()))
                .willThrow(new IllegalStateException("Der Rechnungsbetrag (1000.00 €) übersteigt den verfügbaren Restbetrag (0.00 €)."));

        erwarteStatus(() -> service.neuAusStorno(14L, 42L, null), HttpStatus.BAD_REQUEST,
                "Der Rechnungsbetrag (1000.00 €) übersteigt den verfügbaren Restbetrag (0.00 €).");
    }

    @Test
    @DisplayName("IllegalStateException aus erstellen() (Vorgang abgeschlossen) → 400 mit deren Meldung")
    void vorgangAbgeschlossenWird400() {
        stornierteRechnung(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
        given(dokumentService.erstellen(any(), anyLong(), any(), any()))
                .willThrow(new IllegalStateException("Zu AB-2026-003 gibt es schon die Rechnung RE-2026-019."));

        erwarteStatus(() -> service.neuAusStorno(14L, 42L, null), HttpStatus.BAD_REQUEST,
                "Zu AB-2026-003 gibt es schon die Rechnung RE-2026-019.");
    }

    @Test
    @DisplayName("Fachliche Meldung mit Status (z. B. gesperrter Kunde) bleibt unverändert")
    void statusMeldungBleibt() {
        stornierteRechnung(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
        ResponseStatusException gesperrt = new ResponseStatusException(HttpStatus.CONFLICT, "Der Kunde ist gesperrt.");
        given(dokumentService.erstellen(any(), anyLong(), any(), any())).willThrow(gesperrt);

        assertThatThrownBy(() -> service.neuAusStorno(14L, 42L, null)).isSameAs(gesperrt);
    }

    @Test
    @DisplayName("Allgemeine RuntimeException aus erstellen() ist kein fachlicher Fehler und bleibt (kein 400)")
    void allgemeineRuntimeExceptionBleibt() {
        stornierteRechnung(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
        RuntimeException technisch = new RuntimeException("intern");
        given(dokumentService.erstellen(any(), anyLong(), any(), any())).willThrow(technisch);

        assertThatThrownBy(() -> service.neuAusStorno(14L, 42L, null)).isSameAs(technisch);
    }

    @Test
    @DisplayName("Technische Fehler (z. B. NullPointerException) werden nicht als 400 mit interner Meldung ausgegeben")
    void technischerFehlerBleibt() {
        stornierteRechnung(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
        given(dokumentService.erstellen(any(), anyLong(), any(), any())).willThrow(new NullPointerException("intern"));

        assertThatThrownBy(() -> service.neuAusStorno(14L, 42L, null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    @DisplayName("Einfache Rechnung: wie im Dialog ohne Betragsprüfung angelegt, danach Betrag und Positionen des Originals")
    void einfacheRechnungOhneBetragspruefung() {
        AusgangsGeschaeftsDokument original = stornierteRechnung(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
        original.setBetragNetto(new BigDecimal("1500.00"));
        AusgangsGeschaeftsDokument neu = neuerEntwurf(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
        neu.setMwstSatz(new BigDecimal("0.07"));
        neu.setProjekt(original.getProjekt());
        neu.setAnfrage(original.getAnfrage());

        service.neuAusStorno(14L, 42L, "10.0.0.1");

        ArgumentCaptor<AusgangsGeschaeftsDokumentErstellenDto> captor =
                ArgumentCaptor.forClass(AusgangsGeschaeftsDokumentErstellenDto.class);
        verify(dokumentService).erstellen(captor.capture(), anyLong(), any(), any());
        assertThat(captor.getValue().getBetragNetto()).as("kein Betrag → keine Restbetrags-Prüfung").isNull();
        assertThat(captor.getValue().getPositionenJson()).as("keine Positionen → keine Prüfung über die Summe").isNull();
        assertThat(captor.getValue().getHtmlInhalt()).isEqualTo("<p>Rechnung</p>");
        assertThat(neu.getBetragNetto()).isEqualByComparingTo("1500.00");
        assertThat(neu.getBetragBrutto()).isEqualByComparingTo("1605.00");
        assertThat(neu.getPositionenJson()).isEqualTo(POSITIONEN);
        verify(projektpreisService).aktualisiereProjektPreisAusDokumenten(8L);
        verify(projektpreisService).aktualisiereAnfragePreisAusDokumenten(9L);
    }

    @Test
    @DisplayName("Abschlagsrechnung: Ersatz behält die Abschlagsnummer der stornierten Rechnung")
    void abschlagBehaeltNummer() {
        AusgangsGeschaeftsDokument original = stornierteRechnung(AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG);
        original.setAbschlagsNummer(1);
        AusgangsGeschaeftsDokument neu = neuerEntwurf(AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG);
        neu.setAbschlagsNummer(2);

        service.neuAusStorno(14L, 42L, "10.0.0.1");

        assertThat(neu.getAbschlagsNummer()).isEqualTo(1);
        ArgumentCaptor<AusgangsGeschaeftsDokumentErstellenDto> captor =
                ArgumentCaptor.forClass(AusgangsGeschaeftsDokumentErstellenDto.class);
        verify(dokumentService).erstellen(captor.capture(), anyLong(), any(), any());
        assertThat(captor.getValue().getBetragNetto()).as("Abschlag weiter mit Restbetrags-Prüfung").isEqualByComparingTo("1000.00");
    }

    @Test
    @DisplayName("ID der Stornorechnung: ihr Vorgänger (die stornierte Rechnung) ist die Vorlage")
    void ueberStornorechnung() {
        AusgangsGeschaeftsDokument original = stornierteRechnung(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
        AusgangsGeschaeftsDokument stornoBeleg = dokument(15L, AusgangsGeschaeftsDokumentTyp.STORNO, "ST-2026-015");
        stornoBeleg.setVorgaenger(original);
        given(dokumentRepository.sperreZumErsetzen(15L)).willReturn(Optional.of(stornoBeleg));
        AusgangsGeschaeftsDokument neu = neuerEntwurf(AusgangsGeschaeftsDokumentTyp.RECHNUNG);

        AusgangsGeschaeftsDokument ergebnis = service.neuAusStorno(15L, 42L, "10.0.0.1");

        assertThat(ergebnis).isSameAs(neu);
        assertThat(neu.getErsatzFuer()).isSameAs(original);
        verify(dokumentRepository).sperreZumErsetzen(14L);
    }

    @Test
    @DisplayName("Stornorechnung einer Gutschrift → 400 mit der Typ-Meldung")
    void stornoEinerGutschrift() {
        AusgangsGeschaeftsDokument gutschrift = dokument(14L, AusgangsGeschaeftsDokumentTyp.GUTSCHRIFT, "GU-1");
        gutschrift.setStorniert(true);
        AusgangsGeschaeftsDokument stornoBeleg = dokument(15L, AusgangsGeschaeftsDokumentTyp.STORNO, "ST-1");
        stornoBeleg.setVorgaenger(gutschrift);
        given(dokumentRepository.sperreZumErsetzen(15L)).willReturn(Optional.of(stornoBeleg));
        given(dokumentRepository.sperreZumErsetzen(14L)).willReturn(Optional.of(gutschrift));

        erwarteStatus(() -> service.neuAusStorno(15L, 42L, null), HttpStatus.BAD_REQUEST,
                "Nur Rechnungen lassen sich so neu anlegen. Gutschriften und Stornorechnungen nicht.");
        verifyNoInteractions(dokumentService, projektpreisService);
    }

    @Test
    @DisplayName("Stornorechnung ohne Vorgänger → 404")
    void stornoOhneVorgaenger() {
        given(dokumentRepository.sperreZumErsetzen(15L))
                .willReturn(Optional.of(dokument(15L, AusgangsGeschaeftsDokumentTyp.STORNO, "ST-1")));

        erwarteStatus(() -> service.neuAusStorno(15L, 42L, null), HttpStatus.NOT_FOUND, "Die Rechnung wurde nicht gefunden.");
        verifyNoInteractions(dokumentService, projektpreisService);
    }
}
