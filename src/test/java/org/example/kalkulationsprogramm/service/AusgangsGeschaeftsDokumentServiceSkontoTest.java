package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Skonto;
import org.example.kalkulationsprogramm.domain.SkontoModus;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AusgangsGeschaeftsDokumentErstellenDto;
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AusgangsGeschaeftsDokumentUpdateDto;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.repository.KundeRepository;
import org.example.kalkulationsprogramm.repository.LeistungRepository;
import org.example.kalkulationsprogramm.repository.ProduktkategorieRepository;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.example.kalkulationsprogramm.repository.ZeitbuchungRepository;
import org.example.kalkulationsprogramm.service.kundenzahlung.TestKundenzahlung;
import org.example.kalkulationsprogramm.service.nummern.TestNummern;
import org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService;
import org.example.kalkulationsprogramm.service.skonto.SkontoVorgaben;
import org.example.kalkulationsprogramm.service.skonto.TestSkonto;
import org.example.kalkulationsprogramm.service.steuer.TestSteuer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Skonto auf dem Weg vom Anlegen über den Entwurf und das Buchen bis in den offenen Posten (Issue #472). */
class AusgangsGeschaeftsDokumentServiceSkontoTest {

    private static final Skonto ZWEI_PROZENT = new Skonto(new BigDecimal("2"), 10);

    private final AusgangsGeschaeftsDokumentRepository dokumente = mock(AusgangsGeschaeftsDokumentRepository.class);
    private final ProjektDokumentRepository posten = mock(ProjektDokumentRepository.class);
    private final ProjektRepository projekte = mock(ProjektRepository.class);
    private final AusgangsGeschaeftsDokumentAuditService audit = mock(AusgangsGeschaeftsDokumentAuditService.class);
    private final FrontendUserProfileRepository profile = mock(FrontendUserProfileRepository.class);
    private final List<AusgangsGeschaeftsDokument> tabelle = new ArrayList<>();

    private AusgangsGeschaeftsDokumentService service(SkontoModus modus) {
        SkontoVorgaben skonto = TestSkonto.vorgaben(modus, "2", 10);
        AnfrageRepository anfragen = mock(AnfrageRepository.class);
        ProjektpreisService preise = new ProjektpreisService(dokumente, projekte, anfragen, posten);
        lenient().when(dokumente.findById(any())).thenAnswer(a -> tabelle.stream()
                .filter(d -> d.getId().equals(a.getArgument(0))).findFirst());
        lenient().doAnswer(a -> {
            AusgangsGeschaeftsDokument dokument = a.getArgument(0);
            if (dokument.getId() == null) {
                dokument.setId(100L + tabelle.size());
                tabelle.add(dokument);
            }
            return dokument;
        }).when(dokumente).save(any());
        return new AusgangsGeschaeftsDokumentService("uploads", dokumente, TestNummern.dokumente(dokumente), projekte,
                anfragen, mock(KundeRepository.class), profile,
                mock(LeistungRepository.class), mock(ProduktkategorieRepository.class), posten,
                mock(ZeitbuchungRepository.class), audit, preise,
                TestSteuer.ermittlung(Steuerart.REGEL, dokumente), skonto,
                TestKundenzahlung.gutschriften(posten, dokumente, preise));
    }

    private static AusgangsGeschaeftsDokumentErstellenDto neu(AusgangsGeschaeftsDokumentTyp typ) {
        AusgangsGeschaeftsDokumentErstellenDto dto = new AusgangsGeschaeftsDokumentErstellenDto();
        dto.setTyp(typ);
        dto.setBetragNetto(new BigDecimal("1000.00"));
        return dto;
    }

    @Test
    void angebotUndRechnungBekommenDieVorgabeOhneAngabe() {
        AusgangsGeschaeftsDokumentService service = service(SkontoModus.FUER_ALLE);

        assertThat(service.erstellen(neu(AusgangsGeschaeftsDokumentTyp.RECHNUNG)).skonto()).isEqualTo(ZWEI_PROZENT);
        assertThat(service.erstellen(neu(AusgangsGeschaeftsDokumentTyp.ANGEBOT)).skonto()).isEqualTo(ZWEI_PROZENT);
        assertThat(service(SkontoModus.AUS).erstellen(neu(AusgangsGeschaeftsDokumentTyp.ANGEBOT)).skonto())
                .isEqualTo(Skonto.KEINES);
    }

    /** Angebot → Auftragsbestätigung → Rechnung; auch wenn Skonto inzwischen ausgeschaltet ist. */
    @ParameterizedTest
    @EnumSource(value = AusgangsGeschaeftsDokumentTyp.class,
            names = { "RECHNUNG", "TEILRECHNUNG", "ABSCHLAGSRECHNUNG", "SCHLUSSRECHNUNG" })
    void zugesagtesSkontoLaeuftDurchDieKetteUndBrauchtZumAbschaltenEineBestaetigung(
            AusgangsGeschaeftsDokumentTyp typ) {
        AusgangsGeschaeftsDokument angebot =
                service(SkontoModus.FUER_ALLE).erstellen(neu(AusgangsGeschaeftsDokumentTyp.ANGEBOT));
        AusgangsGeschaeftsDokumentService service = service(SkontoModus.AUS);
        AusgangsGeschaeftsDokument ab =
                service.erstellen(zu(angebot, AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG));
        AusgangsGeschaeftsDokument rechnung = service.erstellen(zu(ab, typ));

        assertThat(ab.skonto()).isEqualTo(ZWEI_PROZENT);
        assertThat(rechnung.skonto()).isEqualTo(ZWEI_PROZENT);
        assertThat(service.findById(rechnung.getId()).getSkontoZusage()).satisfies(zusage -> {
            assertThat(zusage.dokumentNummer()).isEqualTo(ab.getDokumentNummer());
            assertThat(zusage.dokumentArt()).isEqualTo("Auftragsbestätigung");
            assertThat(zusage.prozent()).isEqualByComparingTo("2");
            assertThat(zusage.tage()).isEqualTo(10);
        });

        AusgangsGeschaeftsDokumentUpdateDto aus = new AusgangsGeschaeftsDokumentUpdateDto();
        aus.setSkontoAktiv(false);
        assertThatThrownBy(() -> service.aktualisieren(rechnung.getId(), aus)).isInstanceOfSatisfying(
                ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
        assertThat(rechnung.skonto()).isEqualTo(ZWEI_PROZENT);

        aus.setSkontoAbweichungBestaetigt(true);
        service.aktualisieren(rechnung.getId(), aus);
        aus.setSkontoAbweichungBestaetigt(null);
        service.aktualisieren(rechnung.getId(), aus);
        assertThat(rechnung.skonto()).isEqualTo(Skonto.KEINES);
    }

    /** Wer weniger Skonto gibt als zugesagt, steht mit beiden Werten und dem Dokument der Zusage im Protokoll. */
    @Test
    void bestaetigteAbweichungStehtEinmalImProtokoll() {
        FrontendUserProfile max = new FrontendUserProfile();
        when(profile.findById(42L)).thenReturn(Optional.of(max));
        AusgangsGeschaeftsDokumentService service = service(SkontoModus.FUER_ALLE);
        AusgangsGeschaeftsDokument angebot = service.erstellen(neu(AusgangsGeschaeftsDokumentTyp.ANGEBOT));
        AusgangsGeschaeftsDokument rechnung =
                service.erstellen(zu(angebot, AusgangsGeschaeftsDokumentTyp.RECHNUNG));
        AusgangsGeschaeftsDokumentUpdateDto aus = new AusgangsGeschaeftsDokumentUpdateDto();
        aus.setSkontoAktiv(false);
        aus.setSkontoAbweichungBestaetigt(true);

        service.aktualisieren(rechnung.getId(), aus, 42L, "127.0.0.1");
        service.aktualisieren(rechnung.getId(), aus, 42L, "127.0.0.1");

        String zugesagt = "Zugesagt im Angebot " + angebot.getDokumentNummer() + ": 2 % in 10 Tagen.";
        verify(audit).protokolliereAenderung(rechnung, max, "Weniger Skonto als zugesagt, von Hand bestätigt: "
                + "vorher 2 % in 10 Tagen, jetzt keines. " + zugesagt, "127.0.0.1");

        // Gleich beim Anlegen bestätigt, auch auf einer Auftragsbestätigung
        AusgangsGeschaeftsDokumentErstellenDto ab = zu(angebot, AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG);
        ab.setSkontoAktiv(true);
        ab.setSkontoProzent(BigDecimal.ONE);
        ab.setSkontoTage(10);
        ab.setSkontoAbweichungBestaetigt(true);
        AusgangsGeschaeftsDokument angelegt = service.erstellen(ab, 42L, "127.0.0.1");
        verify(audit).protokolliereAenderung(angelegt, max, "Weniger Skonto als zugesagt, von Hand bestätigt: "
                + "vorher 2 % in 10 Tagen, jetzt 1 % in 10 Tagen. " + zugesagt, "127.0.0.1");
        verify(audit, times(2)).protokolliereAenderung(any(), any(), any(), any());
    }

    private static AusgangsGeschaeftsDokumentErstellenDto zu(AusgangsGeschaeftsDokument vorgaenger,
            AusgangsGeschaeftsDokumentTyp typ) {
        AusgangsGeschaeftsDokumentErstellenDto dto = neu(typ);
        dto.setBetragNetto(new BigDecimal(typ == AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG ? "100.00" : "1000.00"));
        dto.setVorgaengerId(vorgaenger.getId());
        return dto;
    }

    @Test
    void entwurfLaesstSichAendernUndBehaeltDasSkontoOhneAngabe() {
        AusgangsGeschaeftsDokumentService service = service(SkontoModus.FUER_ALLE);
        AusgangsGeschaeftsDokument entwurf = service.erstellen(neu(AusgangsGeschaeftsDokumentTyp.RECHNUNG));

        AusgangsGeschaeftsDokumentUpdateDto nurBetreff = new AusgangsGeschaeftsDokumentUpdateDto();
        nurBetreff.setBetreff("Geländer");
        service.aktualisieren(entwurf.getId(), nurBetreff);
        assertThat(entwurf.skonto()).isEqualTo(ZWEI_PROZENT);

        AusgangsGeschaeftsDokumentUpdateDto drei = new AusgangsGeschaeftsDokumentUpdateDto();
        drei.setSkontoAktiv(true);
        drei.setSkontoProzent(new BigDecimal("3"));
        drei.setSkontoTage(14);
        service.aktualisieren(entwurf.getId(), drei);
        assertThat(entwurf.skonto()).isEqualTo(new Skonto(new BigDecimal("3"), 14));

        AusgangsGeschaeftsDokumentUpdateDto aus = new AusgangsGeschaeftsDokumentUpdateDto();
        aus.setSkontoAktiv(false);
        service.aktualisieren(entwurf.getId(), aus);
        assertThat(entwurf.skonto()).isEqualTo(Skonto.KEINES);
    }

    @Test
    void ausgeschaltetGibtEsKeinNeuesSkontoNurDerErsatzBehaeltSeines() {
        AusgangsGeschaeftsDokumentService service = service(SkontoModus.AUS);
        AusgangsGeschaeftsDokument storniert = new AusgangsGeschaeftsDokument();
        storniert.setTyp(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
        storniert.wendeSteuerartAn(Steuerart.REGEL);
        storniert.uebernimmSkonto(ZWEI_PROZENT);

        assertThat(service.erstellen(neu(AusgangsGeschaeftsDokumentTyp.RECHNUNG)).skonto()).isEqualTo(Skonto.KEINES);
        assertThat(service.erstellen(neu(AusgangsGeschaeftsDokumentTyp.RECHNUNG), null, null, storniert).skonto())
                .isEqualTo(ZWEI_PROZENT);

        AusgangsGeschaeftsDokumentErstellenDto mitSkonto = neu(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
        mitSkonto.setSkontoAktiv(true);
        mitSkonto.setSkontoProzent(new BigDecimal("2"));
        mitSkonto.setSkontoTage(10);
        assertThatThrownBy(() -> service.erstellen(mitSkonto)).isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));
    }

    /** Der Ersatz soll dem Kunden dasselbe anbieten wie die stornierte Rechnung. */
    @Test
    void ersatzNachStornoBehaeltDasSkonto() {
        AusgangsGeschaeftsDokument storniert = new AusgangsGeschaeftsDokument();
        storniert.setTyp(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
        storniert.wendeSteuerartAn(Steuerart.REGEL);
        storniert.uebernimmSkonto(new Skonto(new BigDecimal("3"), 14));

        assertThat(service(SkontoModus.JE_KUNDE).erstellen(neu(AusgangsGeschaeftsDokumentTyp.RECHNUNG), null, null,
                storniert).skonto()).isEqualTo(new Skonto(new BigDecimal("3"), 14));
    }

    @Test
    void buchenUebernimmtSkontoUndBetragInDenOffenenPosten() {
        AusgangsGeschaeftsDokumentService service = service(SkontoModus.JE_KUNDE);
        Projekt projekt = new Projekt();
        projekt.setId(1L);
        when(projekte.findById(1L)).thenReturn(Optional.of(projekt));
        AusgangsGeschaeftsDokument rechnung = service.erstellen(neu(AusgangsGeschaeftsDokumentTyp.RECHNUNG));
        rechnung.setProjekt(projekt);

        service.buchen(rechnung.getId());

        ArgumentCaptor<ProjektGeschaeftsdokument> captor = ArgumentCaptor.forClass(ProjektGeschaeftsdokument.class);
        verify(posten).save(captor.capture());
        ProjektGeschaeftsdokument offen = captor.getValue();
        assertThat(offen.skonto()).isEqualTo(ZWEI_PROZENT);
        assertThat(offen.getBruttoBetrag()).isEqualByComparingTo("1190.00");
        assertThat(offen.skonto().betragMitSkonto(offen.getOffenerBetrag())).isEqualByComparingTo("1166.20");
        assertThat(offen.skonto().frist(offen.getRechnungsdatum())).isEqualTo(LocalDate.now().plusDays(10));
    }
}
