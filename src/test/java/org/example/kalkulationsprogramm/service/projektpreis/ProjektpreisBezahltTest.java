package org.example.kalkulationsprogramm.service.projektpreis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisTestDaten.gebuchteRechnung;
import static org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisTestDaten.nacherfassteRechnung;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Bezahlt- und Beendet-Status eines Projekts aus {@link ProjektpreisService} (Auftragspreis-Regeln stehen
 * in {@link ProjektpreisServiceTest}). Nur Dummy-Daten.
 */
@ExtendWith(MockitoExtension.class)
class ProjektpreisBezahltTest {

    @Mock
    private AusgangsGeschaeftsDokumentRepository dokumentRepository;

    @Mock
    private ProjektRepository projektRepository;

    @Mock
    private AnfrageRepository anfrageRepository;

    @Mock
    private ProjektDokumentRepository projektDokumentRepository;

    private ProjektpreisService service;

    @BeforeEach
    void setUp() {
        service = new ProjektpreisService(dokumentRepository, projektRepository, anfrageRepository,
                projektDokumentRepository);
    }

    @Nested
    class AktualisiereProjektPreisAusDokumenten {

        @Test
        void setztBezahltUndAbgeschlossenWennAlleRechnungenGeschriebenUndBezahltSind() {
            Projekt projekt = new Projekt();
            projekt.setId(1L);
            projekt.setBruttoPreis(BigDecimal.ZERO);
            projekt.setBezahlt(false);
            projekt.setAbgeschlossen(false);

            AusgangsGeschaeftsDokument anfrage = new AusgangsGeschaeftsDokument();
            anfrage.setTyp(AusgangsGeschaeftsDokumentTyp.ANGEBOT);
            anfrage.setBetragBrutto(new BigDecimal("1000.00"));
            anfrage.setStorniert(false);

            AusgangsGeschaeftsDokument rechnung = gebuchteRechnung(
                    AusgangsGeschaeftsDokumentTyp.RECHNUNG, "1000.00");

            when(projektRepository.findById(1L)).thenReturn(Optional.of(projekt));
            when(dokumentRepository.findByProjektIdOrderByDatumDesc(1L))
                    .thenReturn(List.of(anfrage, rechnung));
            when(projektDokumentRepository.existsOffenePostenByProjektId(1L)).thenReturn(false);
            when(projektDokumentRepository.sumBezahlteRechnungenByProjektId(1L))
                    .thenReturn(new BigDecimal("1000.00"));

            service.aktualisiereProjektPreisAusDokumenten(1L);

            assertThat(projekt.isBezahlt()).isTrue();
            assertThat(projekt.isAbgeschlossen()).isTrue();
            verify(projektRepository).save(projekt);
        }

        @Test
        void beendetProjektNichtSobaldEineRechnungGeschriebenWird() {
            // Fehlerfall: Die Rechnung ist gerade erst erstellt (noch nicht gebucht),
            // es gibt also noch keinen Offenen Posten und keine Zahlung. Früher wurde
            // das Projekt trotzdem sofort als bezahlt und beendet markiert.
            Projekt projekt = new Projekt();
            projekt.setId(30L);
            projekt.setBruttoPreis(BigDecimal.ZERO);
            projekt.setBezahlt(false);
            projekt.setAbgeschlossen(false);

            AusgangsGeschaeftsDokument angebot = new AusgangsGeschaeftsDokument();
            angebot.setTyp(AusgangsGeschaeftsDokumentTyp.ANGEBOT);
            angebot.setBetragBrutto(new BigDecimal("1000.00"));
            angebot.setStorniert(false);

            AusgangsGeschaeftsDokument rechnung = new AusgangsGeschaeftsDokument();
            rechnung.setTyp(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
            rechnung.setBetragBrutto(new BigDecimal("1000.00"));
            rechnung.setStorniert(false);
            rechnung.setGebucht(false);

            when(projektRepository.findById(30L)).thenReturn(Optional.of(projekt));
            when(dokumentRepository.findByProjektIdOrderByDatumDesc(30L))
                    .thenReturn(List.of(angebot, rechnung));
            when(projektDokumentRepository.existsOffenePostenByProjektId(30L)).thenReturn(false);
            // Selbst wenn die bezahlte Summe passt, verhindert schon der Entwurf das Beenden.
            when(projektDokumentRepository.sumBezahlteRechnungenByProjektId(30L))
                    .thenReturn(new BigDecimal("1000.00"));

            service.aktualisiereProjektPreisAusDokumenten(30L);

            assertThat(projekt.isBezahlt()).isFalse();
            assertThat(projekt.isAbgeschlossen()).isFalse();
            verify(projektRepository).save(projekt);
        }

        @Test
        void oeffnetFaelschlichBeendetesProjektWiederWennRechnungNurEntwurfIst() {
            // Projekte, die der alte Fehler schon beim Schreiben der Rechnung beendet
            // hat, gehen bei der nächsten Neuberechnung wieder auf.
            Projekt projekt = new Projekt();
            projekt.setId(31L);
            projekt.setBruttoPreis(new BigDecimal("1000.00"));
            projekt.setBezahlt(true);
            projekt.setAbgeschlossen(true);

            AusgangsGeschaeftsDokument rechnung = new AusgangsGeschaeftsDokument();
            rechnung.setTyp(AusgangsGeschaeftsDokumentTyp.SCHLUSSRECHNUNG);
            rechnung.setBetragBrutto(new BigDecimal("1000.00"));
            rechnung.setStorniert(false);
            rechnung.setGebucht(false);

            when(projektRepository.findById(31L)).thenReturn(Optional.of(projekt));
            when(dokumentRepository.findByProjektIdOrderByDatumDesc(31L)).thenReturn(List.of(rechnung));
            when(projektDokumentRepository.existsOffenePostenByProjektId(31L)).thenReturn(false);

            service.aktualisiereProjektPreisAusDokumenten(31L);

            assertThat(projekt.isBezahlt()).isFalse();
            assertThat(projekt.isAbgeschlossen()).isFalse();
        }

        @Test
        void beendetProjektNichtSolangeDerNachtragNochNichtBezahltIst() {
            // AB (8000) + Nachtragsangebot (2000) = 10000. Die bezahlte Rechnung deckt
            // nur die AB ab – der Nachtrag ist weder berechnet noch bezahlt.
            Projekt projekt = new Projekt();
            projekt.setId(32L);
            projekt.setBruttoPreis(BigDecimal.ZERO);
            projekt.setBezahlt(false);
            projekt.setAbgeschlossen(false);

            AusgangsGeschaeftsDokument ab = new AusgangsGeschaeftsDokument();
            ab.setId(320L);
            ab.setTyp(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG);
            ab.setBetragBrutto(new BigDecimal("8000.00"));
            ab.setStorniert(false);

            AusgangsGeschaeftsDokument nachtrag = new AusgangsGeschaeftsDokument();
            nachtrag.setId(321L);
            nachtrag.setTyp(AusgangsGeschaeftsDokumentTyp.NACHTRAGSANGEBOT);
            nachtrag.setBetragBrutto(new BigDecimal("2000.00"));
            nachtrag.setStorniert(false);

            // Die Rechnung gehört zum Vorgang der AB – der Nachtrag ist noch nicht abgerechnet.
            AusgangsGeschaeftsDokument rechnung = gebuchteRechnung(
                    AusgangsGeschaeftsDokumentTyp.RECHNUNG, "8000.00");
            rechnung.setVorgaenger(ab);

            when(projektRepository.findById(32L)).thenReturn(Optional.of(projekt));
            when(dokumentRepository.findByProjektIdOrderByDatumDesc(32L))
                    .thenReturn(List.of(ab, nachtrag, rechnung));
            when(projektDokumentRepository.existsOffenePostenByProjektId(32L)).thenReturn(false);
            when(projektDokumentRepository.sumBezahlteRechnungenByProjektId(32L))
                    .thenReturn(new BigDecimal("8000.00"));

            service.aktualisiereProjektPreisAusDokumenten(32L);

            assertThat(projekt.getBruttoPreis()).isEqualByComparingTo("10000.00");
            assertThat(projekt.isBezahlt()).isFalse();
            assertThat(projekt.isAbgeschlossen()).isFalse();
        }

        @Test
        void beendetProjektNichtWennRechnungenGebuchtAberNochNichtVollBezahltSind() {
            // Alle Rechnungen geschrieben und gebucht, kein Offener Posten mehr unbezahlt,
            // aber die bezahlte Summe reicht nicht – etwa weil ein Offener Posten fehlt
            // oder sein Betrag vom Rechnungsbetrag abweicht. Dann bleibt das Projekt offen.
            Projekt projekt = new Projekt();
            projekt.setId(33L);
            projekt.setBruttoPreis(BigDecimal.ZERO);
            projekt.setBezahlt(false);
            projekt.setAbgeschlossen(false);

            AusgangsGeschaeftsDokument angebot = new AusgangsGeschaeftsDokument();
            angebot.setTyp(AusgangsGeschaeftsDokumentTyp.ANGEBOT);
            angebot.setBetragBrutto(new BigDecimal("5000.00"));
            angebot.setStorniert(false);

            AusgangsGeschaeftsDokument teil = gebuchteRechnung(
                    AusgangsGeschaeftsDokumentTyp.TEILRECHNUNG, "2000.00");
            AusgangsGeschaeftsDokument schluss = gebuchteRechnung(
                    AusgangsGeschaeftsDokumentTyp.SCHLUSSRECHNUNG, "3000.00");

            when(projektRepository.findById(33L)).thenReturn(Optional.of(projekt));
            when(dokumentRepository.findByProjektIdOrderByDatumDesc(33L))
                    .thenReturn(List.of(angebot, teil, schluss));
            when(projektDokumentRepository.existsOffenePostenByProjektId(33L)).thenReturn(false);
            when(projektDokumentRepository.sumBezahlteRechnungenByProjektId(33L))
                    .thenReturn(new BigDecimal("2000.00"));

            service.aktualisiereProjektPreisAusDokumenten(33L);

            assertThat(projekt.isBezahlt()).isFalse();
            assertThat(projekt.isAbgeschlossen()).isFalse();
        }

        @Test
        void beendetProjektNichtErneutWennBenutzerDenHakenSelbstEntferntHat() {
            Projekt projekt = new Projekt();
            projekt.setId(10L);
            projekt.setBruttoPreis(BigDecimal.ZERO);
            projekt.setBezahlt(false);
            projekt.setAbgeschlossen(false);
            // Benutzer hat den Haken "Beendet" von Hand entfernt.
            projekt.setAbgeschlossenManuell(true);

            AusgangsGeschaeftsDokument angebot = new AusgangsGeschaeftsDokument();
            angebot.setTyp(AusgangsGeschaeftsDokumentTyp.ANGEBOT);
            angebot.setBetragBrutto(new BigDecimal("1000.00"));
            angebot.setStorniert(false);

            AusgangsGeschaeftsDokument rechnung = gebuchteRechnung(
                    AusgangsGeschaeftsDokumentTyp.RECHNUNG, "1000.00");

            when(projektRepository.findById(10L)).thenReturn(Optional.of(projekt));
            when(dokumentRepository.findByProjektIdOrderByDatumDesc(10L))
                    .thenReturn(List.of(angebot, rechnung));
            when(projektDokumentRepository.existsOffenePostenByProjektId(10L)).thenReturn(false);
            when(projektDokumentRepository.sumBezahlteRechnungenByProjektId(10L))
                    .thenReturn(new BigDecimal("1000.00"));

            service.aktualisiereProjektPreisAusDokumenten(10L);

            // Bezahlt-Status läuft weiter automatisch, der Haken bleibt aber offen.
            assertThat(projekt.isBezahlt()).isTrue();
            assertThat(projekt.isAbgeschlossen()).isFalse();
            verify(projektRepository).save(projekt);
        }

        @Test
        void oeffnetManuellBeendetesProjektNichtWiederWennOffenePostenAuftauchen() {
            Projekt projekt = new Projekt();
            projekt.setId(11L);
            projekt.setBruttoPreis(BigDecimal.ZERO);
            projekt.setBezahlt(false);
            // Benutzer hat den Haken "Beendet" von Hand gesetzt.
            projekt.setAbgeschlossen(true);
            projekt.setAbgeschlossenManuell(true);

            AusgangsGeschaeftsDokument angebot = new AusgangsGeschaeftsDokument();
            angebot.setTyp(AusgangsGeschaeftsDokumentTyp.ANGEBOT);
            angebot.setBetragBrutto(new BigDecimal("5000.00"));
            angebot.setStorniert(false);

            when(projektRepository.findById(11L)).thenReturn(Optional.of(projekt));
            when(dokumentRepository.findByProjektIdOrderByDatumDesc(11L)).thenReturn(List.of(angebot));
            when(projektDokumentRepository.existsOffenePostenByProjektId(11L)).thenReturn(true);

            service.aktualisiereProjektPreisAusDokumenten(11L);

            assertThat(projekt.isBezahlt()).isFalse();
            assertThat(projekt.isAbgeschlossen()).isTrue();
            verify(projektRepository).save(projekt);
        }

        @Test
        void setztNichtBezahltWennRechnungssummeAusreichtAberNochOffenePostenExistieren() {
            Projekt projekt = new Projekt();
            projekt.setId(2L);
            projekt.setBruttoPreis(BigDecimal.ZERO);
            projekt.setBezahlt(false);
            projekt.setAbgeschlossen(false);

            AusgangsGeschaeftsDokument anfrage = new AusgangsGeschaeftsDokument();
            anfrage.setTyp(AusgangsGeschaeftsDokumentTyp.ANGEBOT);
            anfrage.setBetragBrutto(new BigDecimal("5000.00"));
            anfrage.setStorniert(false);

            AusgangsGeschaeftsDokument rechnung = new AusgangsGeschaeftsDokument();
            rechnung.setTyp(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
            rechnung.setBetragBrutto(new BigDecimal("5000.00"));
            rechnung.setStorniert(false);

            when(projektRepository.findById(2L)).thenReturn(Optional.of(projekt));
            when(dokumentRepository.findByProjektIdOrderByDatumDesc(2L))
                    .thenReturn(List.of(anfrage, rechnung));
            // Noch offene Posten vorhanden!
            when(projektDokumentRepository.existsOffenePostenByProjektId(2L)).thenReturn(true);

            service.aktualisiereProjektPreisAusDokumenten(2L);

            assertThat(projekt.isBezahlt()).isFalse();
            assertThat(projekt.isAbgeschlossen()).isFalse();
            verify(projektRepository).save(projekt);
        }

        @Test
        void setztNichtBezahltWennRechnungssummeNichtAusreicht() {
            Projekt projekt = new Projekt();
            projekt.setId(3L);
            projekt.setBruttoPreis(BigDecimal.ZERO);
            projekt.setBezahlt(false);
            projekt.setAbgeschlossen(false);

            AusgangsGeschaeftsDokument anfrage = new AusgangsGeschaeftsDokument();
            anfrage.setTyp(AusgangsGeschaeftsDokumentTyp.ANGEBOT);
            anfrage.setBetragBrutto(new BigDecimal("10000.00"));
            anfrage.setStorniert(false);

            AusgangsGeschaeftsDokument rechnung = new AusgangsGeschaeftsDokument();
            rechnung.setTyp(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
            rechnung.setBetragBrutto(new BigDecimal("5000.00"));
            rechnung.setStorniert(false);

            when(projektRepository.findById(3L)).thenReturn(Optional.of(projekt));
            when(dokumentRepository.findByProjektIdOrderByDatumDesc(3L))
                    .thenReturn(List.of(anfrage, rechnung));

            service.aktualisiereProjektPreisAusDokumenten(3L);

            assertThat(projekt.isBezahlt()).isFalse();
            assertThat(projekt.isAbgeschlossen()).isFalse();
        }

        @Test
        void oeffnetProjektWiederWennOffenePostenHinzukommen() {
            Projekt projekt = new Projekt();
            projekt.setId(4L);
            projekt.setBruttoPreis(BigDecimal.ZERO);
            projekt.setBezahlt(true);
            projekt.setAbgeschlossen(true);

            AusgangsGeschaeftsDokument anfrage = new AusgangsGeschaeftsDokument();
            anfrage.setTyp(AusgangsGeschaeftsDokumentTyp.ANGEBOT);
            anfrage.setBetragBrutto(new BigDecimal("2000.00"));
            anfrage.setStorniert(false);

            AusgangsGeschaeftsDokument rechnung = new AusgangsGeschaeftsDokument();
            rechnung.setTyp(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
            rechnung.setBetragBrutto(new BigDecimal("2000.00"));
            rechnung.setStorniert(false);

            when(projektRepository.findById(4L)).thenReturn(Optional.of(projekt));
            when(dokumentRepository.findByProjektIdOrderByDatumDesc(4L))
                    .thenReturn(List.of(anfrage, rechnung));
            // Offene Posten wurden hinzugefügt
            when(projektDokumentRepository.existsOffenePostenByProjektId(4L)).thenReturn(true);

            service.aktualisiereProjektPreisAusDokumenten(4L);

            assertThat(projekt.isBezahlt()).isFalse();
            assertThat(projekt.isAbgeschlossen()).isFalse();
        }

        @Test
        void behaeltBezahltStatusWennProjektPreisHatAberKeineDokumente() {
            // Ein Altprojekt mit hinterlegtem Preis und bezahlter Rechnung darf durch
            // einen beliebigen Datei-Upload nicht auf "nicht bezahlt" zurückfallen.
            Projekt projekt = new Projekt();
            projekt.setId(26L);
            projekt.setBruttoPreis(new BigDecimal("2000.00"));
            projekt.setBezahlt(true);

            when(projektRepository.findById(26L)).thenReturn(Optional.of(projekt));
            when(dokumentRepository.findByProjektIdOrderByDatumDesc(26L)).thenReturn(List.of());
            when(projektDokumentRepository.findRechnungenFuerPreisberechnung(26L)).thenReturn(List.of(
                    nacherfassteRechnung("RE-2026-008", "2000.00")));
            when(projektDokumentRepository.existsOffenePostenByProjektId(26L)).thenReturn(false);
            when(projektDokumentRepository.sumBezahlteRechnungenByProjektId(26L))
                    .thenReturn(new BigDecimal("2000.00"));

            service.aktualisiereProjektPreisAusDokumenten(26L);

            assertThat(projekt.getBruttoPreis()).isEqualByComparingTo("2000.00");
            assertThat(projekt.isBezahlt()).isTrue();
        }

    }
}
