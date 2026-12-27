package org.example.kalkulationsprogramm.service;

import org.example.kalkulationsprogramm.service.ansprechpartner.KundeAnsprechpartnerService;
import org.example.kalkulationsprogramm.service.nummern.TestNummern;
import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.AnfrageNotiz;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageFunnelRequestDto;
import org.example.kalkulationsprogramm.repository.AnfrageNotizRepository;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.KundeRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import org.springframework.core.task.TaskExecutor;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import org.example.kalkulationsprogramm.service.terminkalender.AnfrageAntwortFristService;

import static org.mockito.BDDMockito.given;

import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class AnfrageFunnelServiceTest {

    private KundeRepository kundeRepository;
    private AnfrageRepository anfrageRepository;
    private AnfrageNotizRepository anfrageNotizRepository;
    private MitarbeiterRepository mitarbeiterRepository;
    private KundennummerService kundennummerService;
    private DateiSpeicherService dateiSpeicherService;
    private AnfrageFunnelSpamFilterService spamFilterService;
    private AnfrageBestaetigungVersandService bestaetigungVersandService;
    private WebPushService webPushService;
    private TaskExecutor taskExecutor;
    private AnfrageAntwortFristService antwortFristService;

    private AnfrageFunnelService service;

    private Mitarbeiter systemMitarbeiter;
    private Anfrage gespeicherteAnfrage;

    @BeforeEach
    void setUp() {
        kundeRepository = mock(KundeRepository.class);
        anfrageRepository = mock(AnfrageRepository.class);
        anfrageNotizRepository = mock(AnfrageNotizRepository.class);
        mitarbeiterRepository = mock(MitarbeiterRepository.class);
        kundennummerService = mock(KundennummerService.class);
        dateiSpeicherService = mock(DateiSpeicherService.class);
        spamFilterService = mock(AnfrageFunnelSpamFilterService.class);
        given(spamFilterService.pruefe(any())).willReturn(AnfrageFunnelSpamFilterService.Result.ok());
        bestaetigungVersandService = mock(AnfrageBestaetigungVersandService.class);
        webPushService = mock(WebPushService.class);
        taskExecutor = mock(TaskExecutor.class);
        antwortFristService = mock(AnfrageAntwortFristService.class);

        service = new AnfrageFunnelService(
                new AnfrageFunnelKunde(kundeRepository, kundennummerService, mock(KundeAnsprechpartnerService.class)), anfrageRepository,
                anfrageNotizRepository, mitarbeiterRepository, dateiSpeicherService,
                spamFilterService, bestaetigungVersandService, webPushService, taskExecutor,
                antwortFristService, TestNummern.anfragen(anfrageRepository)
        );

        systemMitarbeiter = new Mitarbeiter();
        systemMitarbeiter.setId(99L);
        systemMitarbeiter.setArt(org.example.kalkulationsprogramm.domain.MitarbeiterArt.SYSTEM);
        systemMitarbeiter.setFuehrtZeitkonto(false);
        systemMitarbeiter.setAktiv(false);
        systemMitarbeiter.setVorname("System");
        systemMitarbeiter.setNachname("Webseite");

        given(mitarbeiterRepository.findBySystemKennung(AnfrageFunnelService.SYSTEM_MITARBEITER_KENNUNG))
                .willReturn(Optional.of(systemMitarbeiter));
        given(anfrageRepository.save(any(Anfrage.class)))
                .willAnswer(inv -> {
                    Anfrage a = inv.getArgument(0);
                    a.setId(1L);
                    gespeicherteAnfrage = a;
                    return a;
                });
        // Der afterCommit-Task laedt die Anfrage frisch per ID nach —
        // wir liefern die zuletzt gespeicherte Instanz zurueck.
        given(anfrageRepository.findById(1L))
                .willAnswer(inv -> Optional.ofNullable(gespeicherteAnfrage));
        given(kundeRepository.save(any(Kunde.class))).willAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void legtNeuenKundenMitEigenerRechnungsanschriftAn() {
        given(kundeRepository.findByKundenEmailIgnoreCase("max@example.de")).willReturn(List.of());
        given(kundennummerService.reserviereNaechsteKundennummer()).willReturn("1042");

        AnfrageFunnelRequestDto dto = baseDto();
        dto.setProjektAnschrift("Kleistraße 11, 97072 Würzburg");
        dto.setRechnungsAnschrift("Hauptstraße 5, 80331 München");
        dto.setRechnungsAnschriftGleichProjekt(false);

        Anfrage anfrage = service.verarbeiteFunnelAnfrage(dto, List.of());

        ArgumentCaptor<Kunde> kundeCaptor = ArgumentCaptor.forClass(Kunde.class);
        verify(kundeRepository).save(kundeCaptor.capture());
        Kunde gespeicherter = kundeCaptor.getValue();
        assertThat(gespeicherter.getKundennummer()).isEqualTo("1042");
        assertThat(gespeicherter.getName()).isEqualTo("Max Mustermann");
        assertThat(gespeicherter.getKundenEmails()).containsExactly("max@example.de");
        assertThat(gespeicherter.getStrasse()).isEqualTo("Hauptstraße 5");
        assertThat(gespeicherter.getPlz()).isEqualTo("80331");
        assertThat(gespeicherter.getOrt()).isEqualTo("München");
        assertThat(anfrage.getId()).isEqualTo(1L);
    }

    @Test
    void uebernimmtProjektAnschriftAlsRechnungsadresseWennCheckboxGesetzt() {
        given(kundeRepository.findByKundenEmailIgnoreCase("max@example.de")).willReturn(List.of());
        given(kundennummerService.reserviereNaechsteKundennummer()).willReturn("1042");

        AnfrageFunnelRequestDto dto = baseDto();
        dto.setProjektAnschrift("Kleistraße 11, 97072 Würzburg");
        dto.setRechnungsAnschrift(null);
        dto.setRechnungsAnschriftGleichProjekt(true);

        service.verarbeiteFunnelAnfrage(dto, List.of());

        ArgumentCaptor<Kunde> kundeCaptor = ArgumentCaptor.forClass(Kunde.class);
        verify(kundeRepository).save(kundeCaptor.capture());
        Kunde gespeicherter = kundeCaptor.getValue();
        assertThat(gespeicherter.getStrasse()).isEqualTo("Kleistraße 11");
        assertThat(gespeicherter.getPlz()).isEqualTo("97072");
        assertThat(gespeicherter.getOrt()).isEqualTo("Würzburg");
    }

    @Test
    void legtDenRueckmeldeTerminNachDemSpeichernAn() {
        given(kundeRepository.findByKundenEmailIgnoreCase("max@example.de")).willReturn(List.of());
        given(kundennummerService.reserviereNaechsteKundennummer()).willReturn("1042");

        service.verarbeiteFunnelAnfrage(baseDto(), List.of());

        verify(antwortFristService).legeFristAnNachCommit(1L);
    }

    @Test
    void verwendetBestehendenKundenBeiBekannterEMail() {
        Kunde bestehend = new Kunde();
        bestehend.setId(7L);
        bestehend.setName("Max Mustermann");
        bestehend.setKundennummer("1000");
        bestehend.setKundenEmails(new java.util.ArrayList<>(List.of("max@example.de")));
        given(kundeRepository.findByKundenEmailIgnoreCase("max@example.de")).willReturn(List.of(bestehend));

        AnfrageFunnelRequestDto dto = baseDto();

        service.verarbeiteFunnelAnfrage(dto, List.of());

        verify(kundennummerService, never()).reserviereNaechsteKundennummer();
    }

    @Test
    void speichertReineVorwahlNichtAlsTelefonnummerDesNeuenKunden() {
        given(kundeRepository.findByKundenEmailIgnoreCase("max@example.de")).willReturn(List.of());
        given(kundennummerService.reserviereNaechsteKundennummer()).willReturn("1042");

        AnfrageFunnelRequestDto dto = baseDto();
        dto.setTelefon("0931 ");

        service.verarbeiteFunnelAnfrage(dto, List.of());

        ArgumentCaptor<Kunde> kundeCaptor = ArgumentCaptor.forClass(Kunde.class);
        verify(kundeRepository).save(kundeCaptor.capture());
        assertThat(kundeCaptor.getValue().getTelefon()).isNull();
    }

    @Test
    void ersetztReineVorwahlImBestandDurchDieNeueNummer() {
        Kunde bestehend = new Kunde();
        bestehend.setId(7L);
        bestehend.setName("Max Mustermann");
        bestehend.setTelefon("0931");
        bestehend.setKundenEmails(new java.util.ArrayList<>(List.of("max@example.de")));
        given(kundeRepository.findByKundenEmailIgnoreCase("max@example.de")).willReturn(List.of(bestehend));

        AnfrageFunnelRequestDto dto = baseDto();
        dto.setTelefon(" 0931 7654321 ");

        service.verarbeiteFunnelAnfrage(dto, List.of());

        assertThat(bestehend.getTelefon()).isEqualTo("0931 7654321");
    }

    @Test
    void behaeltVollstaendigeNummerImBestand() {
        Kunde bestehend = new Kunde();
        bestehend.setId(7L);
        bestehend.setName("Max Mustermann");
        bestehend.setTelefon("0931 1234567");
        bestehend.setKundenEmails(new java.util.ArrayList<>(List.of("max@example.de")));
        given(kundeRepository.findByKundenEmailIgnoreCase("max@example.de")).willReturn(List.of(bestehend));

        AnfrageFunnelRequestDto dto = baseDto();
        dto.setTelefon("0931 7654321");

        service.verarbeiteFunnelAnfrage(dto, List.of());

        assertThat(bestehend.getTelefon()).isEqualTo("0931 1234567");
    }

    @Test
    void formattiertBauvorhabenAusServiceUndProjektarten() {
        given(kundeRepository.findByKundenEmailIgnoreCase(any())).willReturn(List.of());
        given(kundennummerService.reserviereNaechsteKundennummer()).willReturn("1042");

        AnfrageFunnelRequestDto dto = baseDto();
        dto.setServiceTyp("Neubau");
        dto.setProjektarten(List.of("Wohnhaus", "Sanierung", "Dachsanierung"));

        ArgumentCaptor<Anfrage> captor = ArgumentCaptor.forClass(Anfrage.class);
        service.verarbeiteFunnelAnfrage(dto, List.of());

        verify(anfrageRepository).save(captor.capture());
        Anfrage a = captor.getValue();
        assertThat(a.getBauvorhaben()).isEqualTo("Neubau - Wohnhaus, Sanierung, Dachsanierung");
        assertThat(a.getKurzbeschreibung()).startsWith("Neubau - Wohnhaus, Sanierung, Dachsanierung");
        assertThat(a.getKurzbeschreibung()).contains("asfdds");
        assertThat(a.getProjektStrasse()).isEqualTo("Kleistraße 11");
        assertThat(a.getProjektPlz()).isEqualTo("97072");
        assertThat(a.getProjektOrt()).isEqualTo("Würzburg");
        assertThat(a.getKundenEmails()).containsExactly("max@example.de");
    }

    @Test
    void legtNotizMitSystemMitarbeiterUndAnfrageTextAn() {
        given(kundeRepository.findByKundenEmailIgnoreCase(any())).willReturn(List.of());
        given(kundennummerService.reserviereNaechsteKundennummer()).willReturn("1042");

        AnfrageFunnelRequestDto dto = baseDto();

        service.verarbeiteFunnelAnfrage(dto, List.of());

        ArgumentCaptor<AnfrageNotiz> captor = ArgumentCaptor.forClass(AnfrageNotiz.class);
        verify(anfrageNotizRepository).save(captor.capture());
        AnfrageNotiz notiz = captor.getValue();
        assertThat(notiz.getMitarbeiter()).isSameAs(systemMitarbeiter);
        verify(mitarbeiterRepository, never()).save(any(Mitarbeiter.class));
        assertThat(systemMitarbeiter.getFuehrtZeitkonto()).isFalse();
        assertThat(notiz.getNotiz()).contains("Anfrage über Webseite");
        assertThat(notiz.getNotiz()).contains("max@example.de");
        assertThat(notiz.getNotiz()).contains("Service: Neubau");
        assertThat(notiz.getNotiz()).contains("Datenschutz akzeptiert");
        assertThat(notiz.getBilder()).isEmpty();
    }

    @Test
    void notizNenntKundenartUndFirmenname() {
        given(kundeRepository.findByKundenEmailIgnoreCase(any())).willReturn(List.of());
        given(kundennummerService.reserviereNaechsteKundennummer()).willReturn("1042");
        AnfrageFunnelRequestDto dto = baseDto();
        dto.setKundenart("OEFFENTLICH");
        dto.setFirmenname(" Stadt Musterstadt ");

        service.verarbeiteFunnelAnfrage(dto, List.of());

        ArgumentCaptor<AnfrageNotiz> captor = ArgumentCaptor.forClass(AnfrageNotiz.class);
        verify(anfrageNotizRepository).save(captor.capture());
        assertThat(captor.getValue().getNotiz())
                .contains("- Kundenart: Öffentlicher Auftraggeber\n", "- Firma: Stadt Musterstadt\n")
                .doesNotContain("USt-IdNr");
    }

    @Test
    void notizOhneNeueFelderNenntPrivatkunde() {
        given(kundeRepository.findByKundenEmailIgnoreCase(any())).willReturn(List.of());
        given(kundennummerService.reserviereNaechsteKundennummer()).willReturn("1042");

        service.verarbeiteFunnelAnfrage(baseDto(), List.of());

        ArgumentCaptor<AnfrageNotiz> captor = ArgumentCaptor.forClass(AnfrageNotiz.class);
        verify(anfrageNotizRepository).save(captor.capture());
        assertThat(captor.getValue().getNotiz()).contains("- Kundenart: Privatkunde\n").doesNotContain("- Firma:");
    }

    @Test
    void triggertBestaetigungsmailAsynchronNachCommitMitFunnelDaten() {
        // Bestaetigungsmail laeuft wie der Spam-Check erst nach dem
        // Transaktions-Commit im Hintergrund-Thread — sonst blockiert
        // SMTP-/DB-Lock-Latenz die Antwort an den Webseiten-Funnel.
        given(kundeRepository.findByKundenEmailIgnoreCase(any())).willReturn(List.of());
        given(kundennummerService.reserviereNaechsteKundennummer()).willReturn("1042");
        doAnswer(inv -> { ((Runnable) inv.getArgument(0)).run(); return null; })
                .when(taskExecutor).execute(any());

        AnfrageFunnelRequestDto dto = baseDto();

        mitAktiverTransaktionUndAfterCommit(() -> service.verarbeiteFunnelAnfrage(dto, List.of()));

        ArgumentCaptor<Anfrage> anfrageCaptor = ArgumentCaptor.forClass(Anfrage.class);
        verify(bestaetigungVersandService).versendeBestaetigung(
                anfrageCaptor.capture(),
                org.mockito.ArgumentMatchers.eq("Max"),
                org.mockito.ArgumentMatchers.eq("Mustermann"),
                org.mockito.ArgumentMatchers.eq("asfdds"));
        assertThat(anfrageCaptor.getValue().getId()).isEqualTo(1L);
    }

    @Test
    void versendetKeineBestaetigungVorDemCommit() {
        // Vor afterCommit darf nichts rausgehen — wird die Funnel-Tx
        // zurueckgerollt, bekommt der Lead sonst eine Mail zu einer
        // Anfrage, die es nie in die DB geschafft hat.
        given(kundeRepository.findByKundenEmailIgnoreCase(any())).willReturn(List.of());
        given(kundennummerService.reserviereNaechsteKundennummer()).willReturn("1042");

        TransactionSynchronizationManager.initSynchronization();
        try {
            service.verarbeiteFunnelAnfrage(baseDto(), List.of());
            verify(bestaetigungVersandService, never()).versendeBestaetigung(any(), any(), any(), any());
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void triggertWebPushFuerNeueAnfrage() {
        given(kundeRepository.findByKundenEmailIgnoreCase(any())).willReturn(List.of());
        given(kundennummerService.reserviereNaechsteKundennummer()).willReturn("1042");

        service.verarbeiteFunnelAnfrage(baseDto(), List.of());

        verify(webPushService).notifyWebseitenAnfrage(
                org.mockito.ArgumentMatchers.contains("Max Mustermann"),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.contains("/zeiterfassung/anfragen?id="));
    }

    @Test
    void pushFehlerBlockiertFunnelNicht() {
        given(kundeRepository.findByKundenEmailIgnoreCase(any())).willReturn(List.of());
        given(kundennummerService.reserviereNaechsteKundennummer()).willReturn("1042");
        doAnswer(inv -> { ((Runnable) inv.getArgument(0)).run(); return null; })
                .when(taskExecutor).execute(any());
        org.mockito.Mockito.doThrow(new RuntimeException("Push down"))
                .when(webPushService).notifyWebseitenAnfrage(any(), any(), any());

        final Anfrage[] ergebnis = new Anfrage[1];
        mitAktiverTransaktionUndAfterCommit(() ->
                ergebnis[0] = service.verarbeiteFunnelAnfrage(baseDto(), List.of()));

        assertThat(ergebnis[0].getId()).isEqualTo(1L);
        verify(bestaetigungVersandService).versendeBestaetigung(any(), any(), any(), any());
    }

    @Test
    void schicktBestaetigungsmailAuchWennSpamfilterAsynchronSpamErkennt() {
        // Spam-Check läuft jetzt asynchron nach Commit — die Bestätigungsmail
        // wird immer versendet, unabhängig vom späteren Spam-Befund.
        given(spamFilterService.pruefe(any()))
                .willReturn(AnfrageFunnelSpamFilterService.Result.spam("Spam"));
        given(kundeRepository.findByKundenEmailIgnoreCase(any())).willReturn(List.of());
        given(kundennummerService.reserviereNaechsteKundennummer()).willReturn("1042");
        doAnswer(inv -> { ((Runnable) inv.getArgument(0)).run(); return null; })
                .when(taskExecutor).execute(any());

        mitAktiverTransaktionUndAfterCommit(() -> service.verarbeiteFunnelAnfrage(baseDto(), List.of()));

        verify(bestaetigungVersandService).versendeBestaetigung(any(), any(), any(), any());
    }

    @Test
    void persistiertAnfrageAuchWennSpamfilterAsynchronSpamErkennt() {
        // Spam-Check läuft asynchron — Anfrage wird immer gespeichert.
        given(spamFilterService.pruefe(any()))
                .willReturn(AnfrageFunnelSpamFilterService.Result.spam("Test-Eingabe"));
        given(kundeRepository.findByKundenEmailIgnoreCase(any())).willReturn(List.of());
        given(kundennummerService.reserviereNaechsteKundennummer()).willReturn("1042");

        Anfrage anfrage = service.verarbeiteFunnelAnfrage(baseDto(), List.of());

        assertThat(anfrage.getId()).isEqualTo(1L);
        verify(anfrageRepository).save(any(Anfrage.class));
    }

    @Test
    void triggertSpamCheckAsynchronNachTransaktionsCommit() {
        // Verifiziert, dass pruefSpamAsync() nach afterCommit() aufgerufen wird.
        given(kundeRepository.findByKundenEmailIgnoreCase(any())).willReturn(List.of());
        given(kundennummerService.reserviereNaechsteKundennummer()).willReturn("1042");
        given(spamFilterService.pruefe(any()))
                .willReturn(AnfrageFunnelSpamFilterService.Result.spam("Test-Spam"));
        // TaskExecutor führt Runnable sofort synchron aus, damit der Spam-Check im Test beobachtbar ist.
        doAnswer(inv -> { ((Runnable) inv.getArgument(0)).run(); return null; })
                .when(taskExecutor).execute(any());

        TransactionSynchronizationManager.initSynchronization();
        try {
            service.verarbeiteFunnelAnfrage(baseDto(), List.of());
            // afterCommit der registrierten Synchronizations auslösen
            for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
                sync.afterCommit();
            }
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }

        verify(spamFilterService).pruefe(any());
    }

    @Test
    void verlangtSystemMitarbeiterAusMigration() {
        given(mitarbeiterRepository.findBySystemKennung(AnfrageFunnelService.SYSTEM_MITARBEITER_KENNUNG))
                .willReturn(Optional.empty());

        assertThatThrownBy(() -> service.verarbeiteFunnelAnfrage(baseDto(), List.of()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("System-Mitarbeiter");
    }

    /**
     * Simuliert eine aktive Spring-Transaktion: registrierte
     * TransactionSynchronizations (Spam-Check, Bestaetigungsmail) werden nach
     * dem Runnable wie beim echten Commit via afterCommit() ausgeloest.
     */
    private void mitAktiverTransaktionUndAfterCommit(Runnable aktion) {
        TransactionSynchronizationManager.initSynchronization();
        try {
            aktion.run();
            for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
                sync.afterCommit();
            }
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    private AnfrageFunnelRequestDto baseDto() {
        AnfrageFunnelRequestDto dto = new AnfrageFunnelRequestDto();
        dto.setServiceTyp("Neubau");
        dto.setProjektarten(List.of("Wohnhaus"));
        dto.setNachricht("asfdds");
        dto.setVorname("Max");
        dto.setNachname("Mustermann");
        dto.setEmail("max@example.de");
        dto.setTelefon("09317654321");
        dto.setProjektAnschrift("Kleistraße 11, 97072 Würzburg");
        dto.setRechnungsAnschriftGleichProjekt(true);
        dto.setDatenschutzAkzeptiert(true);
        dto.setConsentIp("1.2.3.4");
        dto.setDatenschutzVersion("1.0");
        return dto;
    }
}
