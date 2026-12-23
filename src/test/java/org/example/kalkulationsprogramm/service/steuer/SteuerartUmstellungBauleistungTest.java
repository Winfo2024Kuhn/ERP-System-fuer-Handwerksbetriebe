package org.example.kalkulationsprogramm.service.steuer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.KundenArt;
import org.example.kalkulationsprogramm.domain.SperrbarerTyp;
import org.example.kalkulationsprogramm.domain.Steuerart;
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

/** Schalter „Bauleistung an Baubetrieb (§ 13b)“ umlegen (Issue #566). */
class SteuerartUmstellungBauleistungTest {

    private static final String BAULEISTUNG = "BAULEISTUNG_13B";

    private final AusgangsGeschaeftsDokumentRepository dokumente = mock(AusgangsGeschaeftsDokumentRepository.class);
    private final DatensatzLockService sperre = mock(DatensatzLockService.class);
    private final AusgangsGeschaeftsDokumentAuditService audit = mock(AusgangsGeschaeftsDokumentAuditService.class);
    private final Kunde kunde = new Kunde();
    private AusgangsGeschaeftsDokument dokument;

    @BeforeEach
    void setUp() {
        kunde.setKundenart(KundenArt.FIRMA);
        kunde.setUstIdNr("DE123456789");
        dokument = dokument(5L, AusgangsGeschaeftsDokumentTyp.RECHNUNG);
        when(dokumente.findById(5L)).thenReturn(Optional.of(dokument));
        when(dokumente.save(any())).thenAnswer(aufruf -> aufruf.getArgument(0));
        when(sperre.isHeldBy(SperrbarerTyp.AUSGANG, 5L, 42L)).thenReturn(true);
    }

    private AusgangsGeschaeftsDokument dokument(long id, AusgangsGeschaeftsDokumentTyp typ) {
        AusgangsGeschaeftsDokument dok = new AusgangsGeschaeftsDokument();
        dok.setId(id);
        dok.setTyp(typ);
        dok.setKunde(kunde);
        dok.setBetragNetto(new BigDecimal("1000.00"));
        dok.setBetragBrutto(new BigDecimal("1190.00"));
        dok.wendeSteuerartAn(Steuerart.REGEL);
        return dok;
    }

    private void stelleUm(Steuerart firma, String wunsch) {
        new SteuerartUmstellungService(dokumente, mock(FrontendUserProfileRepository.class),
                TestSteuer.ermittlung(firma, dokumente), sperre, audit, mock(ProjektpreisService.class),
                mock(DokumentStandService.class), mock(AusgangsGeschaeftsDokumentService.class))
                .stelleUm(5L, wunsch, 42L, "192.0.2.10");
    }

    private void erwarte400(Steuerart firma, String wunsch, String meldung) {
        assertThatThrownBy(() -> stelleUm(firma, wunsch)).isInstanceOfSatisfying(ResponseStatusException.class, e -> {
            assertThat(e.getStatusCode().value()).isEqualTo(400);
            assertThat(e.getReason()).isEqualTo(meldung);
        });
        verify(dokumente, never()).save(any());
        verifyNoInteractions(audit);
    }

    @Test
    void einschalten_bruttoGleichNettoUndVerlauf() {
        stelleUm(Steuerart.REGEL, BAULEISTUNG);

        assertThat(dokument.getSteuerart()).isEqualTo(Steuerart.BAULEISTUNG_13B);
        assertThat(dokument.getMwstSatz()).isEqualByComparingTo("0");
        assertThat(dokument.getBetragNetto()).isEqualByComparingTo("1000.00");
        assertThat(dokument.getBetragBrutto()).isEqualByComparingTo("1000.00");
        verify(audit).protokolliereAenderung(eq(dokument), any(),
                contains("19 % → keine (Bauleistung § 13b)"), eq("192.0.2.10"));
    }

    @Test
    void ausschalten_gehtAuchOhneUstIdNr() {
        dokument.wendeSteuerartAn(Steuerart.BAULEISTUNG_13B);
        dokument.setBetragBrutto(new BigDecimal("1000.00"));
        kunde.setUstIdNr(null);

        stelleUm(Steuerart.REGEL, "REGEL");

        assertThat(dokument.getSteuerart()).isEqualTo(Steuerart.REGEL);
        assertThat(dokument.getBetragBrutto()).isEqualByComparingTo("1190.00");
        verify(audit).protokolliereAenderung(eq(dokument), any(),
                contains("keine (Bauleistung § 13b) → 19 %"), eq("192.0.2.10"));
    }

    @Test
    void jederSperrgrundKommtAls400() {
        kunde.setUstIdNr(null);
        erwarte400(Steuerart.REGEL, BAULEISTUNG, "Beim Kunden fehlt die USt-IdNr. Trag sie beim Kunden ein.");
        kunde.setKundenart(KundenArt.PRIVAT);
        erwarte400(Steuerart.REGEL, BAULEISTUNG, "Geht nur bei Kunden, die als Firma angelegt sind.");
        dokument.setKunde(null);
        erwarte400(Steuerart.REGEL, BAULEISTUNG, "Wähl zuerst einen Kunden aus.");
    }

    @Test
    void kleinunternehmerKannNichtEinschalten() {
        erwarte400(Steuerart.KLEINUNTERNEHMER, BAULEISTUNG, SteuerartUmstellungService.PASST_NICHT);
    }

    @Test
    void kleinunternehmerKommtVonBauleistungNurAufKleinunternehmer() {
        dokument.wendeSteuerartAn(Steuerart.BAULEISTUNG_13B);
        dokument.setBetragBrutto(new BigDecimal("1000.00"));
        erwarte400(Steuerart.KLEINUNTERNEHMER, "REGEL", SteuerartUmstellungService.PASST_NICHT);

        stelleUm(Steuerart.KLEINUNTERNEHMER, "KLEINUNTERNEHMER");

        assertThat(dokument.getSteuerart()).isEqualTo(Steuerart.KLEINUNTERNEHMER);
        assertThat(dokument.getBetragBrutto()).isEqualByComparingTo("1000.00");
    }

    @Test
    void gestellteRechnungBindet_inBeideRichtungen() {
        AusgangsGeschaeftsDokument ab = dokument(1L, AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG);
        AusgangsGeschaeftsDokument abschlag = dokument(2L, AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG);
        abschlag.setVorgaenger(ab);
        abschlag.setGebucht(true);
        dokument.setVorgaenger(ab);
        when(dokumente.findByVorgaengerIdOrderByErstelltAmAsc(1L)).thenReturn(List.of(abschlag, dokument));
        erwarte400(Steuerart.REGEL, BAULEISTUNG, SteuerartErmittlung.SPERRGRUND_ANDERE_RECHNUNG);

        abschlag.wendeSteuerartAn(Steuerart.BAULEISTUNG_13B);
        dokument.wendeSteuerartAn(Steuerart.BAULEISTUNG_13B);
        erwarte400(Steuerart.REGEL, "REGEL", SteuerartErmittlung.SPERRGRUND_ANDERE_RECHNUNG);
    }

    @Test
    void gebuchtUndGutschriftBleiben() {
        dokument.setGebucht(true);
        erwarte400(Steuerart.REGEL, BAULEISTUNG, SteuerartUmstellungService.GESPERRT);
        dokument.setGebucht(false);
        dokument.setTyp(AusgangsGeschaeftsDokumentTyp.GUTSCHRIFT);
        erwarte400(Steuerart.REGEL, BAULEISTUNG, SteuerartUmstellungService.VOM_ORIGINAL);
    }
}
