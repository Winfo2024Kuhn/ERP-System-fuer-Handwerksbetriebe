package org.example.kalkulationsprogramm.service.dokumentstand;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.AusgangsDokumentStand;
import org.example.kalkulationsprogramm.domain.AusgangsDokumentStandArt;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.KundenArt;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.example.kalkulationsprogramm.repository.AusgangsDokumentStandRepository;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentAuditService;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentService;
import org.example.kalkulationsprogramm.service.DatensatzLockService;
import org.example.kalkulationsprogramm.service.steuer.Bauleistung13b;
import org.example.kalkulationsprogramm.service.steuer.TestSteuer;
import org.example.kalkulationsprogramm.service.skonto.TestSkonto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Welche Umsatzsteuer ein älterer Stand zurückbringen darf (Issue #566). Nur Dummy-Daten. */
@ExtendWith(MockitoExtension.class)
class DokumentStandWiederherstellenSteuerartTest {

    private static final String ANDERS_ALS_FIRMA = "Dieser Stand hat eine andere Umsatzsteuer, als unter Firma "
            + "eingestellt ist. Er lässt sich nicht wiederherstellen.";

    @Mock AusgangsDokumentStandRepository staende;
    @Mock AusgangsGeschaeftsDokumentRepository dokumente;
    @Mock FrontendUserProfileRepository benutzer;
    @Mock DokumentStandService standService;
    @Mock AusgangsGeschaeftsDokumentService dokumentService;
    @Mock AusgangsGeschaeftsDokumentAuditService audit;
    @Mock DatensatzLockService sperren;

    private final Kunde kunde = new Kunde();
    private final AusgangsGeschaeftsDokument auftrag = new AusgangsGeschaeftsDokument();
    private final AusgangsGeschaeftsDokument entwurf = new AusgangsGeschaeftsDokument();
    private final AusgangsDokumentStand stand = new AusgangsDokumentStand();

    @BeforeEach
    void setUp() {
        kunde.setKundenart(KundenArt.FIRMA);
        kunde.setUstIdNr("DE123456789");
        auftrag.setId(1L);
        auftrag.setTyp(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG);
        entwurf.setId(7L);
        entwurf.setTyp(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
        entwurf.setVorgaenger(auftrag);
        entwurf.setKunde(kunde);
        stand.setId(11L);
        stand.setDokumentId(7L);
        stand.setNummer(2);
        stand.setArt(AusgangsDokumentStandArt.EXPORT);
        stand.setFestgehaltenAm(LocalDateTime.of(2026, 11, 3, 14, 5));
        stand.setBetreff("Früher");
        lenient().when(dokumente.findById(7L)).thenReturn(Optional.of(entwurf));
        lenient().when(dokumente.findByVorgaengerIdOrderByErstelltAmAsc(1L)).thenReturn(List.of(entwurf));
        lenient().when(staende.findByIdAndDokumentId(11L, 7L)).thenReturn(Optional.of(stand));
        lenient().when(dokumentService.aktualisieren(eq(7L), any())).thenReturn(entwurf);
    }

    private void wiederherstellen(Steuerart firma, Steuerart jetzt, Steuerart frueher) {
        entwurf.wendeSteuerartAn(jetzt);
        stand.setSteuerart(frueher);
        stand.setMwstSatz(frueher.getSatz());
        stand.setInhaltFingerabdruck(DokumentStandInhalt.von(stand).fingerabdruck());
        new DokumentStandWiederherstellenService(staende, dokumente, benutzer, standService, dokumentService, audit,
                sperren, TestSteuer.ermittlung(firma, dokumente), TestSkonto.aus()).wiederherstellen(7L, 11L, 42L, null);
    }

    private void assertAbgelehnt(Steuerart firma, Steuerart jetzt, Steuerart frueher, String meldung) {
        assertThatThrownBy(() -> wiederherstellen(firma, jetzt, frueher))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(e.getReason()).isEqualTo(meldung);
                });
        assertThat(entwurf.getSteuerart()).isEqualTo(jetzt);
        verify(standService, never()).festhalten(any(), any(), any(), any());
        verify(dokumentService, never()).aktualisieren(any(), any());
    }

    private void gestellteRechnung(Steuerart art) {
        AusgangsGeschaeftsDokument gestellt = new AusgangsGeschaeftsDokument();
        gestellt.setId(6L);
        gestellt.setTyp(AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG);
        gestellt.setVorgaenger(auftrag);
        gestellt.setGebucht(true);
        gestellt.wendeSteuerartAn(art);
        lenient().when(dokumente.findByVorgaengerIdOrderByErstelltAmAsc(1L)).thenReturn(List.of(gestellt, entwurf));
    }

    @Test
    void bauleistungKommtZurueck_wennDerKundePasst() {
        wiederherstellen(Steuerart.REGEL, Steuerart.REGEL, Steuerart.BAULEISTUNG_13B);

        assertThat(entwurf.getSteuerart()).isEqualTo(Steuerart.BAULEISTUNG_13B);
        assertThat(entwurf.getMwstSatz()).isEqualByComparingTo("0");
    }

    @Test
    void bauleistungKommtNichtZurueck_wennDerKundeNichtMehrPasst() {
        kunde.setUstIdNr(null);
        assertAbgelehnt(Steuerart.REGEL, Steuerart.REGEL, Steuerart.BAULEISTUNG_13B, Bauleistung13b.KEINE_UST_ID_NR);
    }

    @Test
    void standOhneBauleistungKommtZurueck() {
        wiederherstellen(Steuerart.REGEL, Steuerart.BAULEISTUNG_13B, Steuerart.REGEL);

        assertThat(entwurf.getSteuerart()).isEqualTo(Steuerart.REGEL);
        assertThat(entwurf.getMwstSatz()).isEqualByComparingTo("0.19");
    }

    /** Sonst wiese ein Kleinunternehmer wieder 19 % aus (Steuerschuld nach § 14c UStG). */
    @ParameterizedTest
    @EnumSource(value = Steuerart.class, names = {"REGEL", "BAULEISTUNG_13B"})
    void kleinunternehmerHoltKeineAndereUmsatzsteuerZurueck(Steuerart frueher) {
        assertAbgelehnt(Steuerart.KLEINUNTERNEHMER, Steuerart.KLEINUNTERNEHMER, frueher, ANDERS_ALS_FIRMA);
    }

    @Test
    void kleinunternehmer_vonBauleistungNichtAufNeunzehnProzent() {
        assertAbgelehnt(Steuerart.KLEINUNTERNEHMER, Steuerart.BAULEISTUNG_13B, Steuerart.REGEL, ANDERS_ALS_FIRMA);
    }

    @ParameterizedTest
    @EnumSource(value = Steuerart.class, names = {"REGEL", "BAULEISTUNG_13B"})
    void kleinunternehmer_gestellteRechnungImVorgangErlaubtIhreUmsatzsteuer(Steuerart gestellt) {
        gestellteRechnung(gestellt);

        wiederherstellen(Steuerart.KLEINUNTERNEHMER, Steuerart.KLEINUNTERNEHMER, gestellt);

        assertThat(entwurf.getSteuerart()).isEqualTo(gestellt);
    }

    @Test
    void kleinunternehmer_standMitDerFirmeneinstellungKommtZurueck() {
        wiederherstellen(Steuerart.KLEINUNTERNEHMER, Steuerart.BAULEISTUNG_13B, Steuerart.KLEINUNTERNEHMER);

        assertThat(entwurf.getSteuerart()).isEqualTo(Steuerart.KLEINUNTERNEHMER);
    }

    @Test
    void ohneKleinunternehmerKommtAuchEinKleinunternehmerStandZurueck() {
        wiederherstellen(Steuerart.REGEL, Steuerart.REGEL, Steuerart.KLEINUNTERNEHMER);

        assertThat(entwurf.getSteuerart()).isEqualTo(Steuerart.KLEINUNTERNEHMER);
    }
}
