package org.example.kalkulationsprogramm.service.steuer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.SperrbarerTyp;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AusgangsGeschaeftsDokumentResponseDto;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentAuditService;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentService;
import org.example.kalkulationsprogramm.service.DatensatzLockService;
import org.example.kalkulationsprogramm.service.dokumentstand.DokumentStandService;
import org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

/** Umstellen eines noch änderbaren Dokuments auf die Umsatzsteuer der Firmeneinstellung. */
class SteuerartUmstellungServiceTest {

    private static final String KLEIN = "KLEINUNTERNEHMER";

    private final AusgangsGeschaeftsDokumentRepository dokumente = mock(AusgangsGeschaeftsDokumentRepository.class);
    private final FrontendUserProfileRepository benutzer = mock(FrontendUserProfileRepository.class);
    private final DatensatzLockService sperre = mock(DatensatzLockService.class);
    private final AusgangsGeschaeftsDokumentAuditService audit = mock(AusgangsGeschaeftsDokumentAuditService.class);
    private final ProjektpreisService preise = mock(ProjektpreisService.class);
    private final DokumentStandService staende = mock(DokumentStandService.class);
    private final AusgangsGeschaeftsDokumentService dokumentService = mock(AusgangsGeschaeftsDokumentService.class);
    private final AusgangsGeschaeftsDokumentResponseDto antwort = new AusgangsGeschaeftsDokumentResponseDto();
    private final FrontendUserProfile max = new FrontendUserProfile();

    private AusgangsGeschaeftsDokument dokument;

    @BeforeEach
    void setUp() {
        dokument = dokument(5L, AusgangsGeschaeftsDokumentTyp.RECHNUNG);
        when(dokumente.findById(5L)).thenReturn(Optional.of(dokument));
        when(dokumente.save(any())).thenAnswer(aufruf -> aufruf.getArgument(0));
        when(sperre.isHeldBy(SperrbarerTyp.AUSGANG, 5L, 42L)).thenReturn(true);
        when(benutzer.findById(42L)).thenReturn(Optional.of(max));
        when(dokumentService.findById(5L)).thenReturn(antwort);
    }

    private static AusgangsGeschaeftsDokument dokument(long id, AusgangsGeschaeftsDokumentTyp typ) {
        AusgangsGeschaeftsDokument dok = new AusgangsGeschaeftsDokument();
        dok.setId(id);
        dok.setTyp(typ);
        dok.setBetragNetto(new BigDecimal("3200.00"));
        dok.setBetragBrutto(new BigDecimal("3808.00"));
        dok.wendeSteuerartAn(Steuerart.REGEL);
        return dok;
    }

    private AusgangsGeschaeftsDokumentResponseDto stelleUm(String wunsch) {
        return new SteuerartUmstellungService(dokumente, benutzer,
                TestSteuer.ermittlung(Steuerart.KLEINUNTERNEHMER, dokumente), sperre, audit, preise, staende,
                dokumentService).stelleUm(5L, wunsch, 42L, "10.0.0.1");
    }

    private void erwarte(int status, String meldung, String wunsch) {
        assertThatThrownBy(() -> stelleUm(wunsch)).isInstanceOfSatisfying(ResponseStatusException.class, e -> {
            assertThat(e.getStatusCode().value()).isEqualTo(status);
            assertThat(e.getReason()).isEqualTo(meldung);
        });
        verify(dokumente, never()).save(any());
        verifyNoInteractions(audit, preise, staende);
    }

    @Test
    void rechnetBruttoNeuUndSchreibtDenVerlauf() {
        Projekt projekt = new Projekt();
        projekt.setId(8L);
        Anfrage anfrage = new Anfrage();
        anfrage.setId(9L);
        dokument.setProjekt(projekt);
        dokument.setAnfrage(anfrage);

        assertThat(stelleUm(KLEIN)).isSameAs(antwort);

        assertThat(dokument.getSteuerart()).isEqualTo(Steuerart.KLEINUNTERNEHMER);
        assertThat(dokument.getMwstSatz()).isEqualByComparingTo("0");
        assertThat(dokument.getBetragNetto()).isEqualByComparingTo("3200.00");
        assertThat(dokument.getBetragBrutto()).isEqualByComparingTo("3200.00");
        verify(audit).protokolliereAenderung(eq(dokument), eq(max),
                contains("19 % → keine (Kleinunternehmer)"), eq("10.0.0.1"));
        verify(staende).merkeBearbeitung(5L, 42L);
        verify(preise).aktualisiereProjektPreisAusDokumenten(8L);
        verify(preise).aktualisiereAnfragePreisAusDokumenten(9L);
    }

    @Test
    void schonUmgestellt_aendertNichts() {
        dokument.wendeSteuerartAn(Steuerart.KLEINUNTERNEHMER);

        assertThat(stelleUm(KLEIN)).isSameAs(antwort);

        verify(dokumente, never()).save(any());
        verifyNoInteractions(audit);
    }

    @Test
    void unbekanntesDokument() {
        when(dokumente.findById(5L)).thenReturn(Optional.empty());
        erwarte(404, "Dokument nicht gefunden.", KLEIN);
    }

    @Test
    void ohneBearbeitenSperre() {
        when(sperre.isHeldBy(any(), anyLong(), any())).thenReturn(false);
        erwarte(409, "Dokument wird gerade von einem anderen Benutzer bearbeitet.", KLEIN);
    }

    @Test
    void ungueltigeAngaben() {
        for (String wunsch : new String[] {null, "", "kleinunternehmer", "'; DROP TABLE x; --", "<script>"}) {
            erwarte(400, "Bitte eine gültige Art der Umsatzsteuer angeben.", wunsch);
        }
    }

    @Test
    void andereArtAlsDieEinstellung() {
        erwarte(400, "Diese Art der Umsatzsteuer passt nicht zur Einstellung unter Firma.", "REGEL");
    }

    @Test
    void gebuchtOderVerschickt() {
        String meldung = "Dieses Dokument ist schon verschickt oder gebucht und lässt sich nicht mehr umstellen.";
        dokument.setVersandDatum(LocalDate.of(2026, 10, 1));
        erwarte(400, meldung, KLEIN);
        dokument.setVersandDatum(null);
        dokument.setGebucht(true);
        erwarte(400, meldung, KLEIN);
    }

    @Test
    void gutschriftUndStornoBleibenBeimOriginal() {
        dokument.setTyp(AusgangsGeschaeftsDokumentTyp.GUTSCHRIFT);
        erwarte(400, SteuerartUmstellungService.VOM_ORIGINAL, KLEIN);
        dokument.setTyp(AusgangsGeschaeftsDokumentTyp.STORNO);
        erwarte(400, SteuerartUmstellungService.VOM_ORIGINAL, KLEIN);
    }

    @Test
    void ersatzrechnungLaesstSichUmstellen() {
        dokument.setErsatzFuer(dokument(1L, AusgangsGeschaeftsDokumentTyp.RECHNUNG));

        stelleUm(KLEIN);

        assertThat(dokument.getSteuerart()).isEqualTo(Steuerart.KLEINUNTERNEHMER);
        assertThat(dokument.getBetragBrutto()).isEqualByComparingTo("3200.00");
    }

    @Test
    void zurSteuerDerGestelltenRechnung_auchGegenDieFirmeneinstellung() {
        AusgangsGeschaeftsDokument ab = vorgangMitGestellterRechnung();
        dokument.wendeSteuerartAn(Steuerart.KLEINUNTERNEHMER);
        dokument.setBetragBrutto(new BigDecimal("3200.00"));

        stelleUm("REGEL");

        assertThat(dokument.getSteuerart()).isEqualTo(Steuerart.REGEL);
        assertThat(dokument.getBetragBrutto()).isEqualByComparingTo("3808.00");
        assertThat(ab.getSteuerart()).isEqualTo(Steuerart.REGEL);
    }

    @Test
    void verlaufNenntDenGespeichertenAltsatz() {
        dokument.setMwstSatz(new BigDecimal("0.1353"));

        stelleUm(KLEIN);

        verify(audit).protokolliereAenderung(eq(dokument), eq(max),
                contains("13,53 % → keine (Kleinunternehmer)"), eq("10.0.0.1"));
    }

    @Test
    void andereRechnungImVorgangSperrt() {
        vorgangMitGestellterRechnung();

        erwarte(400, "In diesem Auftrag gibt es schon eine Rechnung mit anderer Umsatzsteuer. "
                + "Klär das bitte mit deinem Steuerberater.", KLEIN);
    }

    private AusgangsGeschaeftsDokument vorgangMitGestellterRechnung() {
        AusgangsGeschaeftsDokument ab = dokument(1L, AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG);
        AusgangsGeschaeftsDokument abschlag = dokument(2L, AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG);
        abschlag.setVorgaenger(ab);
        abschlag.setGebucht(true);
        dokument.setVorgaenger(ab);
        when(dokumente.findByVorgaengerIdOrderByErstelltAmAsc(1L)).thenReturn(List.of(abschlag, dokument));
        return ab;
    }
}
