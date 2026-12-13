package org.example.kalkulationsprogramm.service.dokumentbetrag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentAuditService;
import org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * Nachtrag fehlender Beträge bei Angeboten und Auftragsbestätigungen (Fall: AB aus der digitalen
 * Annahme ohne Betrag). Nur Dummy-Daten.
 */
@ExtendWith(MockitoExtension.class)
class FehlendeDokumentbetraegeNachtragTest {

    private static final String POSITIONEN = """
            {"blocks":[{"type":"SERVICE","title":"Gartentor","quantity":2,"price":1000.00}]}""";

    @Mock
    private AusgangsGeschaeftsDokumentRepository repository;
    @Mock
    private AusgangsGeschaeftsDokumentAuditService auditService;
    @Mock
    private ProjektpreisService projektpreisService;
    @Mock
    private PlatformTransactionManager transaktionen;

    private FehlendeDokumentbetraegeNachtrag nachtrag;

    @BeforeEach
    void setUp() {
        nachtrag = new FehlendeDokumentbetraegeNachtrag(repository, auditService, projektpreisService,
                transaktionen, true);
    }

    @Test
    void ergaenztBetraegeAusDenPositionenUndRechnetDenProjektpreisNeu() {
        Projekt projekt = new Projekt();
        projekt.setId(7L);
        AusgangsGeschaeftsDokument angebot = new AusgangsGeschaeftsDokument();
        angebot.setId(10L);
        angebot.setTyp(AusgangsGeschaeftsDokumentTyp.ANGEBOT);
        angebot.setMwstSatz(new BigDecimal("0.19"));
        AusgangsGeschaeftsDokument ab = ab(11L, projekt);
        ab.setMwstSatz(null);
        ab.setVorgaenger(angebot);
        ab.setDigitalAngenommen(true);

        when(repository.findIdsOhneBruttoBetrag(anyCollection(), eq(0L), any(Pageable.class)))
                .thenReturn(List.of(11L));
        when(repository.findById(11L)).thenReturn(Optional.of(ab));
        when(repository.save(ab)).thenReturn(ab);

        var ergebnis = nachtrag.nachtragen();

        assertThat(ab.getBetragNetto()).isEqualByComparingTo("2000.00");
        assertThat(ab.getBetragBrutto()).isEqualByComparingTo("2380.00");
        // Positionen und MwSt-Satz bleiben unverändert – nur die Betragsspalten kommen dazu.
        assertThat(ab.getPositionenJson()).isEqualTo(POSITIONEN);
        assertThat(ab.getMwstSatz()).isNull();
        // Gesperrtes (digital angenommenes) Dokument: Änderung steht im GoBD-Verlauf.
        ArgumentCaptor<String> grund = ArgumentCaptor.forClass(String.class);
        verify(auditService).protokolliereAenderung(eq(ab), isNull(), grund.capture(), isNull());
        assertThat(grund.getValue()).contains("2000.00").contains("2380.00");
        verify(projektpreisService).aktualisiereProjektPreisAusDokumenten(7L);
        assertThat(ergebnis.ergaenzt()).isEqualTo(1);
        assertThat(ergebnis.projektePreisNeu()).isEqualTo(1);
    }

    @Test
    void sucheBeschraenktSichAufAngebotNachtragsangebotUndAb() {
        when(repository.findIdsOhneBruttoBetrag(anyCollection(), anyLong(), any(Pageable.class)))
                .thenReturn(List.of());

        nachtrag.nachtragen();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<java.util.Collection<AusgangsGeschaeftsDokumentTyp>> typen =
                ArgumentCaptor.forClass(java.util.Collection.class);
        verify(repository).findIdsOhneBruttoBetrag(typen.capture(), eq(0L), any(Pageable.class));
        assertThat(typen.getValue()).containsExactlyInAnyOrder(AusgangsGeschaeftsDokumentTyp.ANGEBOT,
                AusgangsGeschaeftsDokumentTyp.NACHTRAGSANGEBOT, AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG);
    }

    @Test
    void zweiterLaufFindetNichtsMehrUndAendertNichts() {
        when(repository.findIdsOhneBruttoBetrag(anyCollection(), anyLong(), any(Pageable.class)))
                .thenReturn(List.of());

        var ergebnis = nachtrag.nachtragen();

        assertThat(ergebnis.ergaenzt()).isZero();
        verify(repository, never()).save(any());
        verifyNoInteractions(auditService, projektpreisService);
    }

    @Test
    void dokumentMitInzwischenGesetztemBetragBleibtUnveraendert() {
        AusgangsGeschaeftsDokument ab = ab(12L, null);
        ab.setBetragBrutto(new BigDecimal("100.00"));
        when(repository.findIdsOhneBruttoBetrag(anyCollection(), eq(0L), any(Pageable.class)))
                .thenReturn(List.of(12L));
        when(repository.findById(12L)).thenReturn(Optional.of(ab));

        var ergebnis = nachtrag.nachtragen();

        assertThat(ergebnis.ergaenzt()).isZero();
        verify(repository, never()).save(any());
    }

    @Test
    void dokumentOhneLesbarePositionenBleibtOhneBetragUndBlockiertNicht() {
        AusgangsGeschaeftsDokument kaputt = ab(13L, null);
        kaputt.setPositionenJson("kein json");
        when(repository.findIdsOhneBruttoBetrag(anyCollection(), eq(0L), any(Pageable.class)))
                .thenReturn(List.of(13L));
        when(repository.findById(13L)).thenReturn(Optional.of(kaputt));

        var ergebnis = nachtrag.nachtragen();

        assertThat(kaputt.getBetragBrutto()).isNull();
        assertThat(ergebnis.ergaenzt()).isZero();
        assertThat(ergebnis.ohneBetrag()).isEqualTo(1);
        verify(repository, never()).save(any());
    }

    @Test
    void bearbeitbaresAngebotBekommtKeinenAuditEintragAberDieAnfrageEinenNeuenPreis() {
        Anfrage anfrage = new Anfrage();
        anfrage.setId(5L);
        AusgangsGeschaeftsDokument angebot = ab(14L, null);
        angebot.setTyp(AusgangsGeschaeftsDokumentTyp.ANGEBOT);
        angebot.setAnfrage(anfrage);
        when(repository.findIdsOhneBruttoBetrag(anyCollection(), eq(0L), any(Pageable.class)))
                .thenReturn(List.of(14L));
        when(repository.findById(14L)).thenReturn(Optional.of(angebot));
        when(repository.save(angebot)).thenReturn(angebot);

        nachtrag.nachtragen();

        assertThat(angebot.getBetragBrutto()).isEqualByComparingTo("2380.00");
        verifyNoInteractions(auditService);
        verify(projektpreisService).aktualisiereAnfragePreisAusDokumenten(5L);
    }

    @Test
    void gespeicherterNettobetragBleibtUndNurBruttoKommtDazu() {
        AusgangsGeschaeftsDokument ab = ab(15L, null);
        ab.setBetragNetto(new BigDecimal("100.00"));
        when(repository.findIdsOhneBruttoBetrag(anyCollection(), eq(0L), any(Pageable.class)))
                .thenReturn(List.of(15L));
        when(repository.findById(15L)).thenReturn(Optional.of(ab));
        when(repository.save(ab)).thenReturn(ab);

        nachtrag.nachtragen();

        assertThat(ab.getBetragNetto()).isEqualByComparingTo("100.00");
        assertThat(ab.getBetragBrutto()).isEqualByComparingTo("119.00");
    }

    @Test
    void scheitertDerProjektpreisRolltDasDokumentZurueckUndDerRestLaeuftDurch() {
        Projekt kaputtesProjekt = new Projekt();
        kaputtesProjekt.setId(8L);
        Projekt gutesProjekt = new Projekt();
        gutesProjekt.setId(9L);
        AusgangsGeschaeftsDokument erstes = ab(20L, kaputtesProjekt);
        AusgangsGeschaeftsDokument zweites = ab(21L, gutesProjekt);
        when(repository.findIdsOhneBruttoBetrag(anyCollection(), eq(0L), any(Pageable.class)))
                .thenReturn(List.of(20L, 21L));
        when(repository.findById(20L)).thenReturn(Optional.of(erstes));
        when(repository.findById(21L)).thenReturn(Optional.of(zweites));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        doThrow(new IllegalStateException("kaputt"))
                .when(projektpreisService).aktualisiereProjektPreisAusDokumenten(8L);

        var ergebnis = nachtrag.nachtragen();

        // Betrag und Projektpreis laufen in derselben Transaktion: scheitert der Preis, rollt auch
        // der Betrag zurück. Das Dokument bleibt ohne Betrag und kommt beim nächsten Start wieder dran.
        InOrder reihenfolge = inOrder(projektpreisService, transaktionen);
        reihenfolge.verify(projektpreisService).aktualisiereProjektPreisAusDokumenten(8L);
        reihenfolge.verify(transaktionen).rollback(any());
        reihenfolge.verify(projektpreisService).aktualisiereProjektPreisAusDokumenten(9L);
        reihenfolge.verify(transaktionen).commit(any());
        verify(transaktionen, times(1)).commit(any());
        assertThat(ergebnis.ergaenzt()).isEqualTo(1);
        assertThat(ergebnis.fehlgeschlagen()).isEqualTo(1);
        assertThat(ergebnis.projektePreisNeu()).isEqualTo(1);
    }

    @Test
    void scheitertEinDokumentLaufenDieUebrigenTrotzdem() {
        Projekt projekt = new Projekt();
        projekt.setId(9L);
        AusgangsGeschaeftsDokument gutes = ab(23L, projekt);
        when(repository.findIdsOhneBruttoBetrag(anyCollection(), eq(0L), any(Pageable.class)))
                .thenReturn(List.of(22L, 23L));
        when(repository.findById(22L)).thenThrow(new IllegalStateException("kaputt"));
        when(repository.findById(23L)).thenReturn(Optional.of(gutes));
        when(repository.save(gutes)).thenReturn(gutes);

        var ergebnis = nachtrag.nachtragen();

        assertThat(gutes.getBetragBrutto()).isEqualByComparingTo("2380.00");
        verify(projektpreisService).aktualisiereProjektPreisAusDokumenten(9L);
        assertThat(ergebnis.ergaenzt()).isEqualTo(1);
        assertThat(ergebnis.fehlgeschlagen()).isEqualTo(1);
    }

    @Test
    void ausgeschaltetLaeuftDerGeplanteNachtragNicht() {
        new FehlendeDokumentbetraegeNachtrag(repository, auditService, projektpreisService, transaktionen, false)
                .geplant();

        verifyNoInteractions(repository);
    }

    private static AusgangsGeschaeftsDokument ab(Long id, Projekt projekt) {
        AusgangsGeschaeftsDokument ab = new AusgangsGeschaeftsDokument();
        ab.setId(id);
        ab.setTyp(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG);
        ab.setMwstSatz(new BigDecimal("0.19"));
        ab.setPositionenJson(POSITIONEN);
        ab.setProjekt(projekt);
        return ab;
    }
}
