package org.example.kalkulationsprogramm.service.projektpreis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisTestDaten.gebuchteRechnung;
import static org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisTestDaten.nacherfassteRechnung;
import static org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisTestDaten.storniert;
import static org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisTestDaten.stornoZu;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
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
 * Auftragspreis und Bezahlt-/Beendet-Status eines Projekts sowie Betrag einer Anfrage
 * ({@link ProjektpreisService}). Nur Dummy-Daten.
 */
@ExtendWith(MockitoExtension.class)
class ProjektpreisServiceTest {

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
        void auftragsbestaetigungErsetztIhrAngebot() {
            // AB wird aus dem Angebot erstellt (vorgaenger gesetzt) → das Childobjekt
            // (AB, 8000) ist maßgeblich, das ursprüngliche Angebot (5000) wird ersetzt.
            Projekt projekt = new Projekt();
            projekt.setId(5L);
            projekt.setBruttoPreis(BigDecimal.ZERO);
            projekt.setBezahlt(false);

            AusgangsGeschaeftsDokument anfrage = new AusgangsGeschaeftsDokument();
            anfrage.setId(50L);
            anfrage.setTyp(AusgangsGeschaeftsDokumentTyp.ANGEBOT);
            anfrage.setBetragBrutto(new BigDecimal("5000.00"));
            anfrage.setStorniert(false);

            AusgangsGeschaeftsDokument ab = new AusgangsGeschaeftsDokument();
            ab.setId(51L);
            ab.setTyp(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG);
            ab.setBetragBrutto(new BigDecimal("8000.00"));
            ab.setStorniert(false);
            ab.setVorgaenger(anfrage);

            AusgangsGeschaeftsDokument rechnung = gebuchteRechnung(
                    AusgangsGeschaeftsDokumentTyp.RECHNUNG, "8000.00");

            when(projektRepository.findById(5L)).thenReturn(Optional.of(projekt));
            when(dokumentRepository.findByProjektIdOrderByDatumDesc(5L))
                    .thenReturn(List.of(anfrage, ab, rechnung));
            when(projektDokumentRepository.existsOffenePostenByProjektId(5L)).thenReturn(false);
            when(projektDokumentRepository.sumBezahlteRechnungenByProjektId(5L))
                    .thenReturn(new BigDecimal("8000.00"));

            service.aktualisiereProjektPreisAusDokumenten(5L);

            // Preis = AB (8000), nicht Angebot + AB
            assertThat(projekt.getBruttoPreis()).isEqualByComparingTo("8000.00");
            assertThat(projekt.isBezahlt()).isTrue();
            assertThat(projekt.isAbgeschlossen()).isTrue();
        }

        @Test
        void nachtragsangebotAddiertSichZumAngebot() {
            // Vorgang 1: Angebot → AB (8000). Vorgang 2: Nachtragsangebot (2000),
            // noch nicht in eine AB überführt. Erwartet: 8000 + 2000 = 10000.
            Projekt projekt = new Projekt();
            projekt.setId(6L);
            projekt.setBruttoPreis(BigDecimal.ZERO);
            projekt.setBezahlt(false);

            AusgangsGeschaeftsDokument angebot = new AusgangsGeschaeftsDokument();
            angebot.setId(60L);
            angebot.setTyp(AusgangsGeschaeftsDokumentTyp.ANGEBOT);
            angebot.setBetragBrutto(new BigDecimal("5000.00"));
            angebot.setStorniert(false);

            AusgangsGeschaeftsDokument ab = new AusgangsGeschaeftsDokument();
            ab.setId(61L);
            ab.setTyp(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG);
            ab.setBetragBrutto(new BigDecimal("8000.00"));
            ab.setStorniert(false);
            ab.setVorgaenger(angebot);

            AusgangsGeschaeftsDokument nachtrag = new AusgangsGeschaeftsDokument();
            nachtrag.setId(62L);
            nachtrag.setTyp(AusgangsGeschaeftsDokumentTyp.NACHTRAGSANGEBOT);
            nachtrag.setBetragBrutto(new BigDecimal("2000.00"));
            nachtrag.setStorniert(false);

            when(projektRepository.findById(6L)).thenReturn(Optional.of(projekt));
            when(dokumentRepository.findByProjektIdOrderByDatumDesc(6L))
                    .thenReturn(List.of(angebot, ab, nachtrag));
            when(projektDokumentRepository.existsOffenePostenByProjektId(6L)).thenReturn(false);

            service.aktualisiereProjektPreisAusDokumenten(6L);

            assertThat(projekt.getBruttoPreis()).isEqualByComparingTo("10000.00");
        }

        @Test
        void preisAusAbUndNachtragWirdDurchMehrereRechnungenVollstaendigBezahlt() {
            // Integrativ: Preis = AB (8000) + Nachtragsangebot (2000) = 10000.
            // Abschlag (4000) + Schlussrechnung (6000) decken die Summe exakt.
            Projekt projekt = new Projekt();
            projekt.setId(7L);
            projekt.setBruttoPreis(BigDecimal.ZERO);
            projekt.setBezahlt(false);
            projekt.setAbgeschlossen(false);

            AusgangsGeschaeftsDokument angebot = new AusgangsGeschaeftsDokument();
            angebot.setId(70L);
            angebot.setTyp(AusgangsGeschaeftsDokumentTyp.ANGEBOT);
            angebot.setBetragBrutto(new BigDecimal("5000.00"));
            angebot.setStorniert(false);

            AusgangsGeschaeftsDokument ab = new AusgangsGeschaeftsDokument();
            ab.setId(71L);
            ab.setTyp(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG);
            ab.setBetragBrutto(new BigDecimal("8000.00"));
            ab.setStorniert(false);
            ab.setVorgaenger(angebot);

            AusgangsGeschaeftsDokument nachtrag = new AusgangsGeschaeftsDokument();
            nachtrag.setId(72L);
            nachtrag.setTyp(AusgangsGeschaeftsDokumentTyp.NACHTRAGSANGEBOT);
            nachtrag.setBetragBrutto(new BigDecimal("2000.00"));
            nachtrag.setStorniert(false);

            AusgangsGeschaeftsDokument abschlag = gebuchteRechnung(
                    AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG, "4000.00");
            AusgangsGeschaeftsDokument schluss = gebuchteRechnung(
                    AusgangsGeschaeftsDokumentTyp.SCHLUSSRECHNUNG, "6000.00");

            when(projektRepository.findById(7L)).thenReturn(Optional.of(projekt));
            when(dokumentRepository.findByProjektIdOrderByDatumDesc(7L))
                    .thenReturn(List.of(angebot, ab, nachtrag, abschlag, schluss));
            when(projektDokumentRepository.existsOffenePostenByProjektId(7L)).thenReturn(false);
            // Abschlag und Schlussrechnung sind beide bezahlt – inklusive Nachtrag.
            when(projektDokumentRepository.sumBezahlteRechnungenByProjektId(7L))
                    .thenReturn(new BigDecimal("10000.00"));

            service.aktualisiereProjektPreisAusDokumenten(7L);

            assertThat(projekt.getBruttoPreis()).isEqualByComparingTo("10000.00");
            assertThat(projekt.isBezahlt()).isTrue();
            assertThat(projekt.isAbgeschlossen()).isTrue();
        }

        @Test
        void nimmtRechnungssummeAlsPreisWennEsKeinAngebotUndKeineAbGibt() {
            // Reparaturauftrag: Es wird direkt eine Rechnung im Programm geschrieben,
            // ohne vorheriges Angebot/AB. Vorher blieb der Bruttopreis auf 0 stehen
            // und musste von Hand nachgetragen werden.
            Projekt projekt = new Projekt();
            projekt.setId(20L);
            projekt.setBruttoPreis(BigDecimal.ZERO);
            projekt.setBezahlt(false);

            AusgangsGeschaeftsDokument rechnung = gebuchteRechnung(
                    AusgangsGeschaeftsDokumentTyp.RECHNUNG, "1190.00");
            rechnung.setDokumentNummer("2026/07/00001");

            when(projektRepository.findById(20L)).thenReturn(Optional.of(projekt));
            when(dokumentRepository.findByProjektIdOrderByDatumDesc(20L)).thenReturn(List.of(rechnung));
            when(projektDokumentRepository.existsOffenePostenByProjektId(20L)).thenReturn(false);
            when(projektDokumentRepository.sumBezahlteRechnungenByProjektId(20L))
                    .thenReturn(new BigDecimal("1190.00"));

            service.aktualisiereProjektPreisAusDokumenten(20L);

            assertThat(projekt.getBruttoPreis()).isEqualByComparingTo("1190.00");
            assertThat(projekt.isBezahlt()).isTrue();
        }

        @Test
        void nimmtSummeDerNacherfasstenRechnungenAlsPreisWennKeineInternenDokumenteExistieren() {
            // Rechnungen wurden außerhalb des Programms geschrieben und über
            // "Offene Posten → Manuell erfassen" nachgetragen.
            Projekt projekt = new Projekt();
            projekt.setId(21L);
            projekt.setBruttoPreis(BigDecimal.ZERO);
            projekt.setBezahlt(false);

            when(projektRepository.findById(21L)).thenReturn(Optional.of(projekt));
            when(dokumentRepository.findByProjektIdOrderByDatumDesc(21L)).thenReturn(List.of());
            when(projektDokumentRepository.findRechnungenFuerPreisberechnung(21L)).thenReturn(List.of(
                    nacherfassteRechnung("RE-2026-001", "500.00"),
                    nacherfassteRechnung("RE-2026-002", "300.00")));
            when(projektDokumentRepository.existsOffenePostenByProjektId(21L)).thenReturn(false);

            service.aktualisiereProjektPreisAusDokumenten(21L);

            assertThat(projekt.getBruttoPreis()).isEqualByComparingTo("800.00");
        }

        @Test
        void zaehltDieselbeRechnungsnummerNurEinmal() {
            // Eine im Programm gebuchte Rechnung erzeugt zusätzlich einen
            // Offene-Posten-Eintrag mit derselben Nummer – der darf nicht doppelt zählen.
            Projekt projekt = new Projekt();
            projekt.setId(22L);
            projekt.setBruttoPreis(BigDecimal.ZERO);
            projekt.setBezahlt(false);

            AusgangsGeschaeftsDokument rechnung = new AusgangsGeschaeftsDokument();
            rechnung.setTyp(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
            rechnung.setDokumentNummer("2026/07/00042");
            rechnung.setBetragBrutto(new BigDecimal("1000.00"));
            rechnung.setStorniert(false);

            when(projektRepository.findById(22L)).thenReturn(Optional.of(projekt));
            when(dokumentRepository.findByProjektIdOrderByDatumDesc(22L)).thenReturn(List.of(rechnung));
            when(projektDokumentRepository.findRechnungenFuerPreisberechnung(22L)).thenReturn(List.of(
                    nacherfassteRechnung("2026/07/00042", "1000.00")));
            when(projektDokumentRepository.existsOffenePostenByProjektId(22L)).thenReturn(false);

            service.aktualisiereProjektPreisAusDokumenten(22L);

            assertThat(projekt.getBruttoPreis()).isEqualByComparingTo("1000.00");
        }

        @Test
        void angebotHatVorrangVorDerRechnungssumme() {
            // Solange ein Angebot/AB existiert, ist dessen Preis maßgeblich – auch wenn
            // bisher nur ein Abschlag berechnet wurde.
            Projekt projekt = new Projekt();
            projekt.setId(23L);
            projekt.setBruttoPreis(BigDecimal.ZERO);
            projekt.setBezahlt(false);

            AusgangsGeschaeftsDokument angebot = new AusgangsGeschaeftsDokument();
            angebot.setId(230L);
            angebot.setTyp(AusgangsGeschaeftsDokumentTyp.ANGEBOT);
            angebot.setBetragBrutto(new BigDecimal("5000.00"));
            angebot.setStorniert(false);

            AusgangsGeschaeftsDokument abschlag = new AusgangsGeschaeftsDokument();
            abschlag.setTyp(AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG);
            abschlag.setDokumentNummer("2026/07/00007");
            abschlag.setBetragBrutto(new BigDecimal("2000.00"));
            abschlag.setStorniert(false);

            when(projektRepository.findById(23L)).thenReturn(Optional.of(projekt));
            when(dokumentRepository.findByProjektIdOrderByDatumDesc(23L)).thenReturn(List.of(angebot, abschlag));

            service.aktualisiereProjektPreisAusDokumenten(23L);

            assertThat(projekt.getBruttoPreis()).isEqualByComparingTo("5000.00");
            assertThat(projekt.isBezahlt()).isFalse();
        }

        @Test
        void abOhneBetragUndAbschlagBehaltenDenAuftragspreisDerAb() {
            // Fehlerfall „AB ohne Betrag + Abschlag“: Die AB aus der digitalen Annahme hatte keinen
            // gespeicherten Betrag, zählte als 0 – nach dem Abschlag stand der Abschlag
            // als Auftragspreis da. Jetzt zählt die AB mit dem Betrag aus ihren Positionen.
            Projekt projekt = new Projekt();
            projekt.setId(27L);
            projekt.setBruttoPreis(new BigDecimal("2380.00"));
            projekt.setBezahlt(false);

            AusgangsGeschaeftsDokument angebot = new AusgangsGeschaeftsDokument();
            angebot.setId(270L);
            angebot.setTyp(AusgangsGeschaeftsDokumentTyp.ANGEBOT);
            angebot.setBetragNetto(new BigDecimal("2000.00"));
            angebot.setBetragBrutto(new BigDecimal("2380.00"));
            angebot.setMwstSatz(new BigDecimal("0.19"));

            AusgangsGeschaeftsDokument ab = new AusgangsGeschaeftsDokument();
            ab.setId(271L);
            ab.setTyp(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG);
            ab.setVorgaenger(angebot);
            ab.setDigitalAngenommen(true);
            ab.setPositionenJson("""
                    {"blocks":[{"type":"SERVICE","title":"Gartentor","quantity":2,"price":1000.00}]}""");

            AusgangsGeschaeftsDokument abschlag = gebuchteRechnung(
                    AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG, "952.00");
            abschlag.setVorgaenger(ab);

            when(projektRepository.findById(27L)).thenReturn(Optional.of(projekt));
            when(dokumentRepository.findByProjektIdOrderByDatumDesc(27L))
                    .thenReturn(List.of(angebot, ab, abschlag));
            when(projektDokumentRepository.existsOffenePostenByProjektId(27L)).thenReturn(false);
            when(projektDokumentRepository.sumBezahlteRechnungenByProjektId(27L))
                    .thenReturn(new BigDecimal("952.00"));

            service.aktualisiereProjektPreisAusDokumenten(27L);

            assertThat(projekt.getBruttoPreis()).isEqualByComparingTo("2380.00");
            assertThat(projekt.isBezahlt()).isFalse();
        }

        @Test
        void schlussrechnungNiedrigerAlsAbSetztDieRechnungssummeUndIstBezahlt() {
            // AB 8.000, Abschlag + Schlussrechnung = 7.800, alles bezahlt.
            // Die Schlussrechnung ist die Endabrechnung – sie gilt, auch wenn sie günstiger ist.
            Projekt projekt = new Projekt();
            projekt.setId(28L);
            projekt.setBruttoPreis(new BigDecimal("8000.00"));
            projekt.setBezahlt(false);
            projekt.setAbgeschlossen(false);

            AusgangsGeschaeftsDokument ab = new AusgangsGeschaeftsDokument();
            ab.setId(280L);
            ab.setTyp(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG);
            ab.setBetragBrutto(new BigDecimal("8000.00"));

            AusgangsGeschaeftsDokument abschlag = gebuchteRechnung(
                    AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG, "3000.00");
            abschlag.setVorgaenger(ab);
            AusgangsGeschaeftsDokument schluss = gebuchteRechnung(
                    AusgangsGeschaeftsDokumentTyp.SCHLUSSRECHNUNG, "4800.00");
            schluss.setVorgaenger(ab);

            when(projektRepository.findById(28L)).thenReturn(Optional.of(projekt));
            when(dokumentRepository.findByProjektIdOrderByDatumDesc(28L))
                    .thenReturn(List.of(ab, abschlag, schluss));
            when(projektDokumentRepository.existsOffenePostenByProjektId(28L)).thenReturn(false);
            when(projektDokumentRepository.sumBezahlteRechnungenByProjektId(28L))
                    .thenReturn(new BigDecimal("7800.00"));

            service.aktualisiereProjektPreisAusDokumenten(28L);

            assertThat(projekt.getBruttoPreis()).isEqualByComparingTo("7800.00");
            assertThat(projekt.isBezahlt()).isTrue();
            assertThat(projekt.isAbgeschlossen()).isTrue();
        }

        @Test
        void stornierteSchlussrechnungIstKeineEndabrechnung() {
            // Die Schlussrechnung wurde storniert (STORNO-Dokument dazu), nur der Abschlag
            // steht noch: Der Auftragspreis bleibt die AB, nichts zählt doppelt.
            Projekt projekt = new Projekt();
            projekt.setId(29L);
            projekt.setBruttoPreis(BigDecimal.ZERO);
            projekt.setBezahlt(false);

            AusgangsGeschaeftsDokument ab = new AusgangsGeschaeftsDokument();
            ab.setId(290L);
            ab.setTyp(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG);
            ab.setBetragBrutto(new BigDecimal("5000.00"));

            AusgangsGeschaeftsDokument abschlag = gebuchteRechnung(
                    AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG, "2000.00");
            abschlag.setVorgaenger(ab);
            AusgangsGeschaeftsDokument schluss = gebuchteRechnung(
                    AusgangsGeschaeftsDokumentTyp.SCHLUSSRECHNUNG, "2500.00");
            schluss.setVorgaenger(ab);
            schluss.setStorniert(true);
            AusgangsGeschaeftsDokument storno = gebuchteRechnung(
                    AusgangsGeschaeftsDokumentTyp.STORNO, "-2500.00");
            storno.setVorgaenger(schluss);

            when(projektRepository.findById(29L)).thenReturn(Optional.of(projekt));
            when(dokumentRepository.findByProjektIdOrderByDatumDesc(29L))
                    .thenReturn(List.of(ab, abschlag, schluss, storno));

            service.aktualisiereProjektPreisAusDokumenten(29L);

            assertThat(projekt.getBruttoPreis()).isEqualByComparingTo("5000.00");
            assertThat(projekt.isBezahlt()).isFalse();
        }

        @Test
        void abschlaegeUeberDerAbSetzenDieHoehereRechnungssumme() {
            // Noch keine Schlussrechnung, aber schon mehr abgerechnet als die AB:
            // dann gilt der höhere Betrag.
            Projekt projekt = new Projekt();
            projekt.setId(34L);
            projekt.setBruttoPreis(BigDecimal.ZERO);
            projekt.setBezahlt(false);

            AusgangsGeschaeftsDokument ab = new AusgangsGeschaeftsDokument();
            ab.setId(340L);
            ab.setTyp(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG);
            ab.setBetragBrutto(new BigDecimal("3000.00"));

            AusgangsGeschaeftsDokument teil1 = gebuchteRechnung(
                    AusgangsGeschaeftsDokumentTyp.TEILRECHNUNG, "2000.00");
            teil1.setVorgaenger(ab);
            AusgangsGeschaeftsDokument teil2 = gebuchteRechnung(
                    AusgangsGeschaeftsDokumentTyp.TEILRECHNUNG, "1500.00");
            teil2.setVorgaenger(ab);

            when(projektRepository.findById(34L)).thenReturn(Optional.of(projekt));
            when(dokumentRepository.findByProjektIdOrderByDatumDesc(34L))
                    .thenReturn(List.of(ab, teil1, teil2));

            service.aktualisiereProjektPreisAusDokumenten(34L);

            assertThat(projekt.getBruttoPreis()).isEqualByComparingTo("3500.00");
        }

        @Test
        void vonHandBeendetesProjektNimmtDieRechnungssumme() {
            // Nur Abschläge geschrieben, aber der Benutzer hat das Projekt selbst beendet:
            // mehr wird nicht mehr berechnet, also gilt die Summe der Rechnungen.
            Projekt projekt = new Projekt();
            projekt.setId(35L);
            projekt.setBruttoPreis(new BigDecimal("5000.00"));
            projekt.setAbgeschlossen(true);
            projekt.setAbgeschlossenManuell(true);

            AusgangsGeschaeftsDokument ab = new AusgangsGeschaeftsDokument();
            ab.setId(350L);
            ab.setTyp(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG);
            ab.setBetragBrutto(new BigDecimal("5000.00"));
            AusgangsGeschaeftsDokument abschlag = gebuchteRechnung(
                    AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG, "4500.00");
            abschlag.setVorgaenger(ab);

            when(projektRepository.findById(35L)).thenReturn(Optional.of(projekt));
            when(dokumentRepository.findByProjektIdOrderByDatumDesc(35L)).thenReturn(List.of(ab, abschlag));
            when(projektDokumentRepository.existsOffenePostenByProjektId(35L)).thenReturn(false);
            when(projektDokumentRepository.sumBezahlteRechnungenByProjektId(35L))
                    .thenReturn(new BigDecimal("4500.00"));

            service.aktualisiereProjektPreisAusDokumenten(35L);

            assertThat(projekt.getBruttoPreis()).isEqualByComparingTo("4500.00");
            assertThat(projekt.isBezahlt()).isTrue();
            assertThat(projekt.isAbgeschlossen()).isTrue();
        }

        @Test
        void automatischBeendetesProjektZaehltNichtAlsVonHandBeendet() {
            // abgeschlossen ohne Handentscheidung setzt die Automatik selbst – das darf
            // nicht auf den Preis zurückwirken.
            Projekt projekt = new Projekt();
            projekt.setId(36L);
            projekt.setBruttoPreis(new BigDecimal("5000.00"));
            projekt.setAbgeschlossen(true);
            projekt.setAbgeschlossenManuell(false);

            AusgangsGeschaeftsDokument ab = new AusgangsGeschaeftsDokument();
            ab.setId(360L);
            ab.setTyp(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG);
            ab.setBetragBrutto(new BigDecimal("5000.00"));
            AusgangsGeschaeftsDokument abschlag = gebuchteRechnung(
                    AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG, "4500.00");
            abschlag.setVorgaenger(ab);

            when(projektRepository.findById(36L)).thenReturn(Optional.of(projekt));
            when(dokumentRepository.findByProjektIdOrderByDatumDesc(36L)).thenReturn(List.of(ab, abschlag));

            service.aktualisiereProjektPreisAusDokumenten(36L);

            assertThat(projekt.getBruttoPreis()).isEqualByComparingTo("5000.00");
        }

        @Test
        void zaehltStornierteRechnungNichtUeberIhrenOffenenPostenEintrag() {
            // Beim Stornieren bleibt der Offene-Posten-Eintrag mit derselben Nummer
            // bestehen. Er darf den stornierten Betrag nicht als "nacherfasste"
            // Rechnung zurück in den Auftragspreis holen.
            Projekt projekt = new Projekt();
            projekt.setId(24L);
            projekt.setBruttoPreis(BigDecimal.ZERO);
            projekt.setBezahlt(false);

            AusgangsGeschaeftsDokument storniert = new AusgangsGeschaeftsDokument();
            storniert.setTyp(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
            storniert.setDokumentNummer("2026/07/00013");
            storniert.setBetragBrutto(new BigDecimal("3000.00"));
            storniert.setStorniert(true);

            when(projektRepository.findById(24L)).thenReturn(Optional.of(projekt));
            when(dokumentRepository.findByProjektIdOrderByDatumDesc(24L)).thenReturn(List.of(storniert));
            // Der Offene-Posten-Eintrag der stornierten Rechnung existiert weiterhin
            when(projektDokumentRepository.findRechnungenFuerPreisberechnung(24L)).thenReturn(List.of(
                    nacherfassteRechnung("2026/07/00013", "3000.00")));

            service.aktualisiereProjektPreisAusDokumenten(24L);

            assertThat(projekt.getBruttoPreis()).isEqualByComparingTo("0.00");
            assertThat(projekt.isBezahlt()).isFalse();
        }

        @Test
        void ignoriertNacherfassteRechnungOhneNummer() {
            // Ohne Dokumentnummer lässt sich weder gegen die internen Dokumente
            // abgleichen noch eine Dublette erkennen – solche Einträge zählen nicht mit.
            Projekt projekt = new Projekt();
            projekt.setId(25L);
            projekt.setBruttoPreis(BigDecimal.ZERO);
            projekt.setBezahlt(false);

            when(projektRepository.findById(25L)).thenReturn(Optional.of(projekt));
            when(dokumentRepository.findByProjektIdOrderByDatumDesc(25L)).thenReturn(List.of());
            when(projektDokumentRepository.findRechnungenFuerPreisberechnung(25L)).thenReturn(List.of(
                    nacherfassteRechnung(null, "400.00"),
                    nacherfassteRechnung("RE-2026-007", "600.00")));
            when(projektDokumentRepository.existsOffenePostenByProjektId(25L)).thenReturn(false);

            service.aktualisiereProjektPreisAusDokumenten(25L);

            assertThat(projekt.getBruttoPreis()).isEqualByComparingTo("600.00");
        }

        @Test
        void unverknuepfteRechnungNebenAbUndAbschlagBeendetDenAuftragNicht() {
            // AB 10.000, Abschlag 4.000 auf die AB, dazu eine kleine Materialrechnung ohne
            // Vorgänger: keine Endabrechnung, der Auftragspreis bleibt die AB.
            Projekt projekt = new Projekt();
            projekt.setId(41L);
            projekt.setBruttoPreis(BigDecimal.ZERO);
            projekt.setBezahlt(false);

            AusgangsGeschaeftsDokument ab = new AusgangsGeschaeftsDokument();
            ab.setId(410L);
            ab.setTyp(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG);
            ab.setBetragBrutto(new BigDecimal("10000.00"));
            AusgangsGeschaeftsDokument abschlag = gebuchteRechnung(
                    AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG, "4000.00");
            abschlag.setVorgaenger(ab);
            AusgangsGeschaeftsDokument material = gebuchteRechnung(AusgangsGeschaeftsDokumentTyp.RECHNUNG, "300.00");

            when(projektRepository.findById(41L)).thenReturn(Optional.of(projekt));
            when(dokumentRepository.findByProjektIdOrderByDatumDesc(41L))
                    .thenReturn(List.of(ab, abschlag, material));
            when(projektDokumentRepository.existsOffenePostenByProjektId(41L)).thenReturn(false);
            when(projektDokumentRepository.sumBezahlteRechnungenByProjektId(41L))
                    .thenReturn(new BigDecimal("4300.00"));

            service.aktualisiereProjektPreisAusDokumenten(41L);

            assertThat(projekt.getBruttoPreis()).isEqualByComparingTo("10000.00");
            assertThat(projekt.isBezahlt()).isFalse();
        }

        @Test
        void vonHandBeendetMitStornosNimmtNurDieAktivenTeilrechnungen() {
            // Von Hand beendet mit stornierten Teilrechnungen: Rechnung und zwei Teilrechnungen storniert
            // (je mit STORNO-Dokument, ihre Offenen Posten bleiben stehen), zwei aktive Teilrechnungen,
            // keine Schlussrechnung. Der Benutzer hat das Projekt selbst beendet → Summe der aktiven
            // Teilrechnungen 1.000 + 2.000; die stornierten zählen nicht.
            Projekt projekt = new Projekt();
            projekt.setId(40L);
            projekt.setBruttoPreis(new BigDecimal("3000.00"));
            projekt.setBezahlt(true);
            projekt.setAbgeschlossen(true);
            projekt.setAbgeschlossenManuell(true);

            AusgangsGeschaeftsDokument ab = new AusgangsGeschaeftsDokument();
            ab.setId(400L);
            ab.setTyp(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG);
            ab.setBetragBrutto(new BigDecimal("5000.00"));

            AusgangsGeschaeftsDokument rechnungStorniert = storniert(
                    AusgangsGeschaeftsDokumentTyp.RECHNUNG, "RE-D-1", "3000.00", ab);
            AusgangsGeschaeftsDokument teilStorniert1 = storniert(
                    AusgangsGeschaeftsDokumentTyp.TEILRECHNUNG, "TR-D-1", "1000.00", ab);
            AusgangsGeschaeftsDokument teilStorniert2 = storniert(
                    AusgangsGeschaeftsDokumentTyp.TEILRECHNUNG, "TR-D-2", "2000.00", ab);
            AusgangsGeschaeftsDokument storno1 = stornoZu(rechnungStorniert, "ST-D-1");
            AusgangsGeschaeftsDokument storno2 = stornoZu(teilStorniert1, "ST-D-2");
            AusgangsGeschaeftsDokument storno3 = stornoZu(teilStorniert2, "ST-D-3");
            AusgangsGeschaeftsDokument teil1 = gebuchteRechnung(AusgangsGeschaeftsDokumentTyp.TEILRECHNUNG, "1000.00");
            teil1.setDokumentNummer("TR-D-3");
            teil1.setVorgaenger(ab);
            AusgangsGeschaeftsDokument teil2 = gebuchteRechnung(AusgangsGeschaeftsDokumentTyp.TEILRECHNUNG, "2000.00");
            teil2.setDokumentNummer("TR-D-4");
            teil2.setVorgaenger(ab);

            when(projektRepository.findById(40L)).thenReturn(Optional.of(projekt));
            when(dokumentRepository.findByProjektIdOrderByDatumDesc(40L)).thenReturn(List.of(ab,
                    rechnungStorniert, teilStorniert1, teilStorniert2, storno1, storno2, storno3, teil1, teil2));
            // Offene Posten: auch die der stornierten Rechnungen stehen noch da.
            when(projektDokumentRepository.findRechnungenFuerPreisberechnung(40L)).thenReturn(List.of(
                    nacherfassteRechnung("RE-D-1", "3000.00"),
                    nacherfassteRechnung("TR-D-1", "1000.00"),
                    nacherfassteRechnung("TR-D-2", "2000.00"),
                    nacherfassteRechnung("TR-D-3", "1000.00"),
                    nacherfassteRechnung("TR-D-4", "2000.00")));
            when(projektDokumentRepository.existsOffenePostenByProjektId(40L)).thenReturn(false);
            when(projektDokumentRepository.sumBezahlteRechnungenByProjektId(40L))
                    .thenReturn(new BigDecimal("3000.00"));

            service.aktualisiereProjektPreisAusDokumenten(40L);

            assertThat(projekt.getBruttoPreis()).isEqualByComparingTo("3000.00");
            assertThat(projekt.isBezahlt()).isTrue();
            assertThat(projekt.isAbgeschlossen()).isTrue();
        }

        @Test
        void ignoriertNullProjektId() {
            service.aktualisiereProjektPreisAusDokumenten(null);

            verifyNoInteractions(projektRepository);
        }

        @Test
        void ignoriertNichtGefundenesProjekt() {
            when(projektRepository.findById(99L)).thenReturn(Optional.empty());

            service.aktualisiereProjektPreisAusDokumenten(99L);

            verify(projektRepository, never()).save(any());
        }
    }

    @Nested
    class TrageFehlendePreiseNach {

        @Test
        void zaehltNurProjekteDieDurchDenNachlaufEinenPreisBekommen() {
            // Projekt 30 hat eine Rechnung → bekommt einen Preis.
            // Projekt 31 hat gar keine Dokumente → bleibt ohne Preis.
            Projekt mitRechnung = new Projekt();
            mitRechnung.setId(30L);
            mitRechnung.setBruttoPreis(BigDecimal.ZERO);

            Projekt ohneDokumente = new Projekt();
            ohneDokumente.setId(31L);
            ohneDokumente.setBruttoPreis(BigDecimal.ZERO);

            AusgangsGeschaeftsDokument rechnung = new AusgangsGeschaeftsDokument();
            rechnung.setTyp(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
            rechnung.setDokumentNummer("2026/07/00099");
            rechnung.setBetragBrutto(new BigDecimal("750.00"));
            rechnung.setStorniert(false);

            when(projektRepository.findIdsOhneBruttoPreis()).thenReturn(List.of(30L, 31L));
            when(projektRepository.findById(30L)).thenReturn(Optional.of(mitRechnung));
            when(projektRepository.findById(31L)).thenReturn(Optional.of(ohneDokumente));
            when(dokumentRepository.findByProjektIdOrderByDatumDesc(30L)).thenReturn(List.of(rechnung));
            when(dokumentRepository.findByProjektIdOrderByDatumDesc(31L)).thenReturn(List.of());
            when(projektDokumentRepository.existsOffenePostenByProjektId(30L)).thenReturn(false);

            var ergebnis = service.trageFehlendePreiseNach();

            assertThat(ergebnis.geprueft()).isEqualTo(2);
            assertThat(ergebnis.nachgetragen()).isEqualTo(1);
            assertThat(mitRechnung.getBruttoPreis()).isEqualByComparingTo("750.00");
            assertThat(ohneDokumente.getBruttoPreis()).isEqualByComparingTo("0.00");
        }

        @Test
        void machtNichtsWennAlleProjekteEinenPreisHaben() {
            when(projektRepository.findIdsOhneBruttoPreis()).thenReturn(List.of());

            var ergebnis = service.trageFehlendePreiseNach();

            assertThat(ergebnis.geprueft()).isZero();
            assertThat(ergebnis.nachgetragen()).isZero();
            verify(projektRepository, never()).save(any());
        }
    }

    @Nested
    class AktualisiereAnfragePreisAusDokumenten {

        @Test
        void haeltBetragAktuellWennAbPreisSichAendert() {
            // Anfrage hatte bereits einen Betrag (5000); die aus dem Angebot
            // erstellte AB hat einen geänderten Preis (8000) → Betrag wird aktualisiert.
            Anfrage anfrage = new Anfrage();
            anfrage.setId(80L);
            anfrage.setBetrag(new BigDecimal("5000.00"));

            AusgangsGeschaeftsDokument angebot = new AusgangsGeschaeftsDokument();
            angebot.setId(800L);
            angebot.setTyp(AusgangsGeschaeftsDokumentTyp.ANGEBOT);
            angebot.setBetragBrutto(new BigDecimal("5000.00"));
            angebot.setStorniert(false);

            AusgangsGeschaeftsDokument ab = new AusgangsGeschaeftsDokument();
            ab.setId(801L);
            ab.setTyp(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG);
            ab.setBetragBrutto(new BigDecimal("8000.00"));
            ab.setStorniert(false);
            ab.setVorgaenger(angebot);

            when(anfrageRepository.findById(80L)).thenReturn(Optional.of(anfrage));
            when(dokumentRepository.findByAnfrageIdOrderByDatumDesc(80L))
                    .thenReturn(List.of(angebot, ab));

            service.aktualisiereAnfragePreisAusDokumenten(80L);

            assertThat(anfrage.getBetrag()).isEqualByComparingTo("8000.00");
            verify(anfrageRepository).save(anfrage);
        }

        @Test
        void behaeltManuellenBetragWennKeineDokumenteVorhanden() {
            // Ohne (preisrelevante) Dokumente bleibt ein manuell erfasster Betrag erhalten.
            Anfrage anfrage = new Anfrage();
            anfrage.setId(81L);
            anfrage.setBetrag(new BigDecimal("1234.00"));

            when(anfrageRepository.findById(81L)).thenReturn(Optional.of(anfrage));
            when(dokumentRepository.findByAnfrageIdOrderByDatumDesc(81L))
                    .thenReturn(List.of());

            service.aktualisiereAnfragePreisAusDokumenten(81L);

            assertThat(anfrage.getBetrag()).isEqualByComparingTo("1234.00");
            verify(anfrageRepository).save(anfrage);
        }

        @Test
        void ignoriertNullAnfrageId() {
            service.aktualisiereAnfragePreisAusDokumenten(null);

            verifyNoInteractions(anfrageRepository);
        }
    }
}
