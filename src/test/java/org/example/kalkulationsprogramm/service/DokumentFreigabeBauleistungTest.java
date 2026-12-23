package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.DokumentFreigabe;
import org.example.kalkulationsprogramm.domain.FreigabeQuellTyp;
import org.example.kalkulationsprogramm.domain.FreigabeStatus;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.DokumentFreigabeRepository;
import org.example.kalkulationsprogramm.service.steuer.DokumentSteuer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

/** Online-Annahme folgt der beim Versand eingefrorenen Steuerart (§ 13b UStG, Issue #566). */
@ExtendWith(MockitoExtension.class)
class DokumentFreigabeBauleistungTest {

    private static final String SATZ_13B = "Steuerschuldnerschaft des Leistungsempfängers (§ 13b UStG).";

    @Mock
    private DokumentFreigabeRepository repository;
    @Mock
    private AusgangsGeschaeftsDokumentRepository dokumente;
    @Mock
    private AusgangsGeschaeftsDokumentService dokumentService;
    @Mock
    private AusgangsGeschaeftsDokumentAuditService auditService;

    @InjectMocks
    private DokumentFreigabeService service;

    private final AusgangsGeschaeftsDokument angebot = new AusgangsGeschaeftsDokument();

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "publicBaseUrl", "https://freigabe.musterbetrieb.example/");
        ReflectionTestUtils.setField(service, "hashSalt", "TEST_SALT");
        angebot.setId(123L);
        angebot.setTyp(AusgangsGeschaeftsDokumentTyp.ANGEBOT);
        angebot.setDokumentNummer("ANG-2026-0001");
        angebot.setPositionenJson("{\"blocks\":[]}");
        angebot.setBetragNetto(new BigDecimal("1000.00"));
        angebot.setBetragBrutto(new BigDecimal("1000.00"));
        angebot.wendeSteuerartAn(Steuerart.BAULEISTUNG_13B);
        lenient().when(dokumente.findById(123L)).thenReturn(Optional.of(angebot));
        lenient().when(repository.save(any())).thenAnswer(aufruf -> aufruf.getArgument(0));
    }

    private DokumentFreigabe versendet() {
        DokumentFreigabe freigabe = service.erstelleFuerAusgangsGeschaeftsDokument(angebot, "max@example.com", null);
        freigabe.setStatus(FreigabeStatus.PENDING);
        lenient().when(repository.findByUuid(freigabe.getUuid())).thenReturn(Optional.of(freigabe));
        return freigabe;
    }

    /** Freigabe aus der Zeit vor V475: Satz eingefroren, Steuerart nicht. */
    private DokumentFreigabe altFreigabe() {
        DokumentFreigabe freigabe = new DokumentFreigabe();
        freigabe.setUuid("uuid-alt");
        freigabe.setQuellTyp(FreigabeQuellTyp.AUSGANGS_DOKUMENT);
        freigabe.setQuellDokumentId(123L);
        freigabe.setDokumentNummer("ANG-2026-0001");
        freigabe.setDokumentArt("Angebot");
        freigabe.setDokumentBetrag(new BigDecimal("1000.00"));
        freigabe.setStatus(FreigabeStatus.PENDING);
        freigabe.setErstelltAm(LocalDateTime.now().minusHours(1));
        freigabe.setAblaufDatum(LocalDateTime.now().plusDays(14));
        freigabe.setPositionenSnapshot("{\"blocks\":[]}");
        freigabe.setBasisNetto(new BigDecimal("1000.00"));
        freigabe.setMwstSatz(new BigDecimal("0.0000"));
        freigabe.setHashOriginal("a".repeat(64));
        lenient().when(repository.findByUuid("uuid-alt")).thenReturn(Optional.of(freigabe));
        return freigabe;
    }

    private DokumentSteuer steuerDerAuftragsbestaetigung(DokumentFreigabe freigabe) {
        when(dokumente.save(any())).thenAnswer(aufruf -> aufruf.getArgument(0));
        service.akzeptiere(freigabe.getUuid(), "192.0.2.10", "UA", "max@example.com", "Max", "Mustermann",
                "Max Mustermann");
        ArgumentCaptor<DokumentSteuer> steuer = ArgumentCaptor.forClass(DokumentSteuer.class);
        verify(dokumentService).erstelleZuAngenommenemPreis(any(), steuer.capture());
        return steuer.getValue();
    }

    @Test
    void versandFriertDieSteuerartEin() {
        DokumentFreigabe freigabe = versendet();

        assertThat(freigabe.getSteuerart()).isEqualTo(Steuerart.BAULEISTUNG_13B);
        assertThat(freigabe.getMwstSatz()).isEqualByComparingTo("0");
    }

    @Test
    void auftragsbestaetigungBleibtBauleistung_auchNachUmgestelltemAngebot() {
        DokumentFreigabe freigabe = versendet();
        angebot.wendeSteuerartAn(Steuerart.KLEINUNTERNEHMER);

        assertThat(steuerDerAuftragsbestaetigung(freigabe)).isEqualTo(DokumentSteuer.fuer(Steuerart.BAULEISTUNG_13B));
    }

    @Test
    void auftragsbestaetigungBleibtBeiSteuer_wennDanachBauleistungEingeschaltetWurde() {
        angebot.wendeSteuerartAn(Steuerart.REGEL);
        DokumentFreigabe freigabe = versendet();
        angebot.wendeSteuerartAn(Steuerart.BAULEISTUNG_13B);

        DokumentSteuer steuer = steuerDerAuftragsbestaetigung(freigabe);
        assertThat(steuer.steuerart()).isEqualTo(Steuerart.REGEL);
        assertThat(steuer.satz()).isEqualByComparingTo("0.19");
    }

    @Test
    void ansichtZeigtDenEingefrorenenPflichtsatz() {
        when(dokumentService.baueKundenPositionen(any())).thenReturn(List.of());
        DokumentFreigabe freigabe = versendet();
        angebot.wendeSteuerartAn(Steuerart.REGEL);

        var ansicht = service.ladePositionsAnsicht(freigabe);

        assertThat(ansicht.steuerHinweis()).isEqualTo(SATZ_13B);
        assertThat(ansicht.mwstProzent()).isEqualByComparingTo("0");
        assertThat(ansicht.basisBrutto()).isEqualByComparingTo("1000.00");
    }

    @Test
    void verlaufNenntKeinBruttoBeiBauleistung() {
        DokumentFreigabe freigabe = versendet();
        freigabe.setAkzeptierterBetrag(new BigDecimal("1200.00"));

        assertThat(DokumentFreigabeService.annahmeNachweisFuerVerlauf(freigabe, false, List.of()))
                .contains(" Verbindlicher Betrag: 1200,00 €.").doesNotContain("brutto");
    }

    @Test
    void gewaehlteWahlpositionWirdOhneSteuerGerechnet() {
        when(dokumentService.sammleOptionaleAlternativIds(any())).thenReturn(Set.of("alt-1"));
        when(dokumentService.summeAusgewaehlterAlternativenNetto(any(), any())).thenReturn(new BigDecimal("200.00"));
        when(dokumentService.bereitePositionenFuerTypwechsel(any())).thenAnswer(aufruf -> aufruf.getArgument(0));
        when(dokumente.save(any())).thenAnswer(aufruf -> aufruf.getArgument(0));
        DokumentFreigabe freigabe = versendet();
        angebot.wendeSteuerartAn(Steuerart.REGEL);

        DokumentFreigabe angenommen = service.akzeptiere(freigabe.getUuid(), "192.0.2.10", "UA", "max@example.com",
                "Max", "Mustermann", "Max Mustermann", List.of("alt-1"));

        assertThat(angenommen.getAkzeptierterBetrag()).isEqualByComparingTo("1200.00");
    }

    @Test
    void altFreigabeOhneSteuerartFolgtDemDokument() {
        angebot.wendeSteuerartAn(Steuerart.KLEINUNTERNEHMER);

        assertThat(steuerDerAuftragsbestaetigung(altFreigabe()))
                .isEqualTo(DokumentSteuer.fuer(Steuerart.KLEINUNTERNEHMER));
    }

    @Test
    void altFreigabeMitNullProzentWirdNieBauleistung() {
        when(dokumentService.baueKundenPositionen(any())).thenReturn(List.of());
        DokumentFreigabe alt = altFreigabe();

        assertThat(service.ladePositionsAnsicht(alt).steuerHinweis())
                .isEqualTo(Steuerart.KLEINUNTERNEHMER.getHinweis());
        assertThat(steuerDerAuftragsbestaetigung(alt)).isEqualTo(DokumentSteuer.fuer(Steuerart.KLEINUNTERNEHMER));
    }

    @Test
    void ohneSnapshotZeigtDieAnsichtDasDokumentVonHeute_mitDessenPflichtsatz() {
        when(dokumentService.baueKundenPositionen(any())).thenReturn(List.of());
        DokumentFreigabe uralt = altFreigabe();
        uralt.setPositionenSnapshot(null);
        uralt.setMwstSatz(null);

        assertThat(service.ladePositionsAnsicht(uralt).steuerHinweis()).isEqualTo(SATZ_13B);
    }

    @Test
    void altFreigabeOhneSteuerart_hashBleibtNachrechenbar_mitSteuerartAendertErSich() {
        DokumentFreigabe alt = altFreigabe();
        // Von Hand nach der Regel gebildet, die vor V475 galt
        String erwartet = org.apache.commons.codec.digest.DigestUtils.sha256Hex(
                "AUSGANGS_DOKUMENT|123|ANG-2026-0001|Angebot|1000.00||{\"blocks\":[]}|TEST_SALT");
        assertThat(hash(alt)).isEqualTo(erwartet);

        alt.setSteuerart(Steuerart.BAULEISTUNG_13B);
        String bauleistung = hash(alt);
        alt.setSteuerart(Steuerart.KLEINUNTERNEHMER);
        assertThat(bauleistung).isNotEqualTo(erwartet).isNotEqualTo(hash(alt));
    }

    private String hash(DokumentFreigabe freigabe) {
        return ReflectionTestUtils.invokeMethod(service, "berechneHashOriginal", freigabe);
    }
}
