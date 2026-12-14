package org.example.kalkulationsprogramm.service;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.AnfrageDokument;
import org.example.kalkulationsprogramm.domain.AnfrageGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.DokumentFreigabe;
import org.example.kalkulationsprogramm.domain.FreigabeStatus;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageErstellenDto;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageListenFilter;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageResponseDto;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageSeiteResponseDto;
import org.example.kalkulationsprogramm.repository.AnfrageDokumentRepository;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.KundeRepository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

class AnfrageServiceTest {

    @Test
    void erstelltAnfrageUndGibtDto() {
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        DateiSpeicherService dateiSpeicherService = mock(DateiSpeicherService.class);
        AnfrageDokumentRepository anfrageDokumentRepository = mock(AnfrageDokumentRepository.class);
        KundeRepository kundeRepository = mock(KundeRepository.class);
        org.springframework.context.ApplicationEventPublisher eventPublisher = mock(org.springframework.context.ApplicationEventPublisher.class);
        AusgangsGeschaeftsDokumentService ausgangsGeschaeftsDokumentService = mock(AusgangsGeschaeftsDokumentService.class);
        AnfrageService service = new AnfrageService(anfrageRepository, dateiSpeicherService, anfrageDokumentRepository,
                kundeRepository,
                mock(org.example.kalkulationsprogramm.repository.EmailRepository.class), mock(org.example.kalkulationsprogramm.repository.EmailReiterRepository.class),
                mock(org.example.kalkulationsprogramm.repository.ProjektRepository.class),
                mock(org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository.class),
                null, eventPublisher, ausgangsGeschaeftsDokumentService,
                mock(DokumentFreigabeService.class),
                new TransactionTemplate(mock(PlatformTransactionManager.class)),
                mock(org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService.class),
                mock(org.example.kalkulationsprogramm.service.terminkalender.AnfrageKalenderBereinigung.class));

        when(anfrageRepository.save(any(Anfrage.class))).thenAnswer(invocation -> {
            Anfrage a = invocation.getArgument(0);
            a.setId(42L);
            return a;
        });

        AnfrageErstellenDto dto = new AnfrageErstellenDto();
        // ß und Fragezeichen bleiben erhalten – früher wurde daraus "ss" bzw. nichts (Issue #272).
        dto.setBauvorhaben("Geländer Straße 5 – auch Tor?");
        dto.setKundenId(99L);
        dto.setAnlegedatum(LocalDate.of(2024, 1, 2));

        Kunde k = new Kunde();
        k.setId(99L);
        k.setName("Max Weiß");
        when(kundeRepository.findById(99L)).thenReturn(Optional.of(k));
        AnfrageResponseDto result = service.erstelleAnfrage(dto);

        assertThat(result.getId()).isEqualTo(42L);
        assertThat(result.getBauvorhaben()).isEqualTo("Geländer Straße 5 – auch Tor?");
        assertThat(result.getKundenName()).isEqualTo("Max Weiß");
        assertThat(result.getAnlegedatum()).isEqualTo(LocalDate.of(2024, 1, 2));

        verify(anfrageRepository, atLeastOnce()).save(any(Anfrage.class));
        // keine weiteren strikten Erwartungen an anfrageDokumentRepository in diesem
        // Test
    }

    @Test
    void findeDtoSetztAnfragesnummerAusGeschaeftsdokument() {
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        DateiSpeicherService dateiSpeicherService = mock(DateiSpeicherService.class);
        AnfrageDokumentRepository anfrageDokumentRepository = mock(AnfrageDokumentRepository.class);
        KundeRepository kundeRepository = mock(KundeRepository.class);
        org.springframework.context.ApplicationEventPublisher eventPublisher = mock(org.springframework.context.ApplicationEventPublisher.class);
        AusgangsGeschaeftsDokumentService ausgangsGeschaeftsDokumentService = mock(AusgangsGeschaeftsDokumentService.class);
        AnfrageService service = new AnfrageService(anfrageRepository, dateiSpeicherService, anfrageDokumentRepository,
                kundeRepository,
                mock(org.example.kalkulationsprogramm.repository.EmailRepository.class), mock(org.example.kalkulationsprogramm.repository.EmailReiterRepository.class),
                mock(org.example.kalkulationsprogramm.repository.ProjektRepository.class),
                mock(org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository.class),
                null, eventPublisher, ausgangsGeschaeftsDokumentService,
                mock(DokumentFreigabeService.class),
                new TransactionTemplate(mock(PlatformTransactionManager.class)),
                mock(org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService.class),
                mock(org.example.kalkulationsprogramm.service.terminkalender.AnfrageKalenderBereinigung.class));

        Anfrage anfrage = new Anfrage();
        anfrage.setId(5L);
        Kunde k = new Kunde();
        k.setName("Kunde");
        anfrage.setKunde(k);
        when(anfrageRepository.findById(5L)).thenReturn(Optional.of(anfrage));

        AnfrageGeschaeftsdokument doc = new AnfrageGeschaeftsdokument();
        doc.setId(11L);
        doc.setGeschaeftsdokumentart("Angebot");
        doc.setDokumentid("ANG-123");
        when(anfrageDokumentRepository.findByAnfrageId(5L)).thenReturn(List.of(doc));
        when(ausgangsGeschaeftsDokumentService.resolveAnfragesnummer(5L)).thenReturn("ANG-123");

        AnfrageResponseDto dto = service.findeDto(5L);
        assertThat(dto).isNotNull();
        assertThat(dto.getAnfragesnummer()).isEqualTo("ANG-123");
    }

    @Test
    void findeDtoZaehltNurDieEmailVerlaeufeFuerDenReiter() {
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        var emailRepository = mock(org.example.kalkulationsprogramm.repository.EmailRepository.class);
        var reiterRepository = mock(org.example.kalkulationsprogramm.repository.EmailReiterRepository.class);
        AnfrageService service = new AnfrageService(anfrageRepository, mock(DateiSpeicherService.class),
                mock(AnfrageDokumentRepository.class), mock(KundeRepository.class), emailRepository, reiterRepository,
                mock(org.example.kalkulationsprogramm.repository.ProjektRepository.class),
                mock(org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository.class),
                null, mock(org.springframework.context.ApplicationEventPublisher.class),
                mock(AusgangsGeschaeftsDokumentService.class), mock(DokumentFreigabeService.class),
                new TransactionTemplate(mock(PlatformTransactionManager.class)),
                mock(org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService.class),
                mock(org.example.kalkulationsprogramm.service.terminkalender.AnfrageKalenderBereinigung.class));
        Anfrage anfrage = new Anfrage();
        anfrage.setId(5L);
        when(anfrageRepository.findById(5L)).thenReturn(Optional.of(anfrage));
        when(reiterRepository.anzahlVerlaeufe(org.example.kalkulationsprogramm.domain.EmailBezug.ANFRAGE, 5L))
                .thenReturn(140L);

        AnfrageResponseDto dto = service.findeDto(5L);

        assertThat(dto.getEmailAnzahl()).isEqualTo(140L);
        org.mockito.Mockito.verifyNoInteractions(emailRepository);
    }

    @Test
    void loescheEntferntDateienUndAktualisiertProjekt() {
        var kalenderBereinigung = mock(org.example.kalkulationsprogramm.service.terminkalender.AnfrageKalenderBereinigung.class);
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        DateiSpeicherService dateiSpeicherService = mock(DateiSpeicherService.class);
        AnfrageDokumentRepository anfrageDokumentRepository = mock(AnfrageDokumentRepository.class);
        KundeRepository kundeRepository = mock(KundeRepository.class);
        org.springframework.context.ApplicationEventPublisher eventPublisher = mock(org.springframework.context.ApplicationEventPublisher.class);
        AusgangsGeschaeftsDokumentService ausgangsGeschaeftsDokumentService = mock(AusgangsGeschaeftsDokumentService.class);
        AnfrageService service = new AnfrageService(anfrageRepository, dateiSpeicherService, anfrageDokumentRepository,
                kundeRepository,
                mock(org.example.kalkulationsprogramm.repository.EmailRepository.class), mock(org.example.kalkulationsprogramm.repository.EmailReiterRepository.class),
                mock(org.example.kalkulationsprogramm.repository.ProjektRepository.class),
                mock(org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository.class),
                null, eventPublisher, ausgangsGeschaeftsDokumentService,
                mock(DokumentFreigabeService.class),
                new TransactionTemplate(mock(PlatformTransactionManager.class)),
                mock(org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService.class),
                kalenderBereinigung);

        Projekt projekt = new Projekt();
        projekt.setId(9L);

        Anfrage anfrage = new Anfrage();
        anfrage.setId(7L);
        anfrage.setProjekt(projekt);
        when(anfrageRepository.findById(7L)).thenReturn(Optional.of(anfrage));

        AnfrageDokument d1 = new AnfrageDokument();
        d1.setId(1L);
        AnfrageDokument d2 = new AnfrageDokument();
        d2.setId(2L);
        when(anfrageDokumentRepository.findByAnfrageId(7L)).thenReturn(List.of(d1, d2));

        boolean result = service.loesche(7L);

        assertThat(result).isTrue();
        verify(dateiSpeicherService).loescheAnfrageDatei(1L);
        verify(dateiSpeicherService).loescheAnfrageDatei(2L);
        verify(anfrageRepository).delete(anfrage);
        // Rückmelde-Termin weg, übrige Termine ohne Anfrage – sonst scheitert der Fremdschlüssel.
        verify(kalenderBereinigung).vorDemLoeschen(7L);
        verify(dateiSpeicherService).aktualisiereProjektFinanzstatus(9L);
    }

    @Test
    void loescheGibtFalseZurueckWennNichtGefunden() {
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        DateiSpeicherService dateiSpeicherService = mock(DateiSpeicherService.class);
        AnfrageDokumentRepository anfrageDokumentRepository = mock(AnfrageDokumentRepository.class);
        KundeRepository kundeRepository = mock(KundeRepository.class);
        org.springframework.context.ApplicationEventPublisher eventPublisher = mock(org.springframework.context.ApplicationEventPublisher.class);
        AusgangsGeschaeftsDokumentService ausgangsGeschaeftsDokumentService = mock(AusgangsGeschaeftsDokumentService.class);
        AnfrageService service = new AnfrageService(anfrageRepository, dateiSpeicherService, anfrageDokumentRepository,
                kundeRepository,
                mock(org.example.kalkulationsprogramm.repository.EmailRepository.class), mock(org.example.kalkulationsprogramm.repository.EmailReiterRepository.class),
                mock(org.example.kalkulationsprogramm.repository.ProjektRepository.class),
                mock(org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository.class),
                null, eventPublisher, ausgangsGeschaeftsDokumentService,
                mock(DokumentFreigabeService.class),
                new TransactionTemplate(mock(PlatformTransactionManager.class)),
                mock(org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService.class),
                mock(org.example.kalkulationsprogramm.service.terminkalender.AnfrageKalenderBereinigung.class));

        when(anfrageRepository.findById(999L)).thenReturn(Optional.empty());

        boolean result = service.loesche(999L);
        assertThat(result).isFalse();
        verifyNoInteractions(dateiSpeicherService, anfrageDokumentRepository);
    }

    @Test
    void alleFiltertAnfragenMitProjektRaus() {
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        DateiSpeicherService dateiSpeicherService = mock(DateiSpeicherService.class);
        AnfrageDokumentRepository anfrageDokumentRepository = mock(AnfrageDokumentRepository.class);
        KundeRepository kundeRepository = mock(KundeRepository.class);
        org.springframework.context.ApplicationEventPublisher eventPublisher = mock(org.springframework.context.ApplicationEventPublisher.class);
        AusgangsGeschaeftsDokumentService ausgangsGeschaeftsDokumentService = mock(AusgangsGeschaeftsDokumentService.class);
        AnfrageService service = new AnfrageService(anfrageRepository, dateiSpeicherService, anfrageDokumentRepository,
                kundeRepository,
                mock(org.example.kalkulationsprogramm.repository.EmailRepository.class), mock(org.example.kalkulationsprogramm.repository.EmailReiterRepository.class),
                mock(org.example.kalkulationsprogramm.repository.ProjektRepository.class),
                mock(org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository.class),
                null, eventPublisher, ausgangsGeschaeftsDokumentService,
                mock(DokumentFreigabeService.class),
                new TransactionTemplate(mock(PlatformTransactionManager.class)),
                mock(org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService.class),
                mock(org.example.kalkulationsprogramm.service.terminkalender.AnfrageKalenderBereinigung.class));

        Anfrage a1 = new Anfrage();
        a1.setId(1L);
        Kunde k1 = new Kunde();
        k1.setName("A1");
        a1.setKunde(k1);

        Anfrage a2 = new Anfrage();
        a2.setId(2L);
        Kunde k2 = new Kunde();
        k2.setName("A2");
        a2.setKunde(k2);
        Projekt p = new Projekt();
        p.setId(10L);
        a2.setProjekt(p);

        when(anfrageRepository.findAllWithKundenEmails()).thenReturn(List.of(a1, a2));

        List<AnfrageResponseDto> result = service.alle();
        assertThat(result).hasSize(1);
        assertThat(result.getFirst().getKundenName()).isEqualTo("A1");
    }

    @Test
    void erstelltAnfrageOhneKundenIdOhneFehler() {
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        DateiSpeicherService dateiSpeicherService = mock(DateiSpeicherService.class);
        AnfrageDokumentRepository anfrageDokumentRepository = mock(AnfrageDokumentRepository.class);
        KundeRepository kundeRepository = mock(KundeRepository.class);
        org.springframework.context.ApplicationEventPublisher eventPublisher = mock(org.springframework.context.ApplicationEventPublisher.class);
        AusgangsGeschaeftsDokumentService ausgangsGeschaeftsDokumentService = mock(AusgangsGeschaeftsDokumentService.class);
        AnfrageService service = new AnfrageService(anfrageRepository, dateiSpeicherService, anfrageDokumentRepository,
                kundeRepository,
                mock(org.example.kalkulationsprogramm.repository.EmailRepository.class), mock(org.example.kalkulationsprogramm.repository.EmailReiterRepository.class),
                mock(org.example.kalkulationsprogramm.repository.ProjektRepository.class),
                mock(org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository.class),
                null, eventPublisher, ausgangsGeschaeftsDokumentService,
                mock(DokumentFreigabeService.class),
                new TransactionTemplate(mock(PlatformTransactionManager.class)),
                mock(org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService.class),
                mock(org.example.kalkulationsprogramm.service.terminkalender.AnfrageKalenderBereinigung.class));

        when(anfrageRepository.save(any(Anfrage.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(kundeRepository.findById(anyLong())).thenReturn(java.util.Optional.empty());

        AnfrageErstellenDto dto = new AnfrageErstellenDto();
        dto.setBauvorhaben("BV");
        dto.setKunde(null); // keine Pflicht
        dto.setKundenId(null);

        AnfrageResponseDto response = service.erstelleAnfrage(dto);

        assertThat(response).isNotNull();
        verify(anfrageRepository).save(any(Anfrage.class));
        verify(kundeRepository, never()).findById(anyLong());
    }

    /** Gespeicherte Anfrage mit Text aus dem Webseiten-Formular. */
    private Anfrage anfrageMitBeschreibung(AnfrageRepository anfrageRepository) {
        Anfrage anfrage = anfrageMit(42L, LocalDateTime.of(2026, 10, 1, 9, 0));
        anfrage.setBauvorhaben("Geländer Musterweg");
        anfrage.setProjektStrasse("Musterweg 1");
        anfrage.setKurzbeschreibung("Geländer 12 m, verzinkt, bitte Angebot");
        anfrage.setBetrag(new java.math.BigDecimal("1585.08")); // aus dem Angebot
        when(anfrageRepository.findById(42L)).thenReturn(Optional.of(anfrage));
        return anfrage;
    }

    @Test
    void beendetUmschaltenBehaeltBeschreibung() {
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        AnfrageService service = neueServiceMitAnfragen(anfrageRepository);
        Anfrage anfrage = anfrageMitBeschreibung(anfrageRepository);

        AnfrageResponseDto beendet = service.setzeAbgeschlossen(42L, true);

        assertThat(beendet.isAbgeschlossen()).isTrue();
        assertThat(anfrage.getKurzbeschreibung()).isEqualTo("Geländer 12 m, verzinkt, bitte Angebot");
        assertThat(anfrage.getBauvorhaben()).isEqualTo("Geländer Musterweg");
        verify(anfrageRepository).save(anfrage);

        assertThat(service.setzeAbgeschlossen(42L, false).isAbgeschlossen()).isFalse();
        assertThat(anfrage.getKurzbeschreibung()).isEqualTo("Geländer 12 m, verzinkt, bitte Angebot");
    }

    @Test
    void beendetUmschaltenUnbekannteAnfrageLiefertNull() {
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        AnfrageService service = neueServiceMitAnfragen(anfrageRepository);
        when(anfrageRepository.findById(99L)).thenReturn(Optional.empty());

        assertThat(service.setzeAbgeschlossen(99L, true)).isNull();
        verify(anfrageRepository, never()).save(any(Anfrage.class));
    }

    /** Regression: "Änderungen speichern" und der alte Beendet-Haken schickten keine Beschreibung mit. */
    @Test
    void aktualisierenOhneBeschreibungLaesstBeschreibungUndAdresseStehen() {
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        AnfrageService service = neueServiceMitAnfragen(anfrageRepository);
        Anfrage anfrage = anfrageMitBeschreibung(anfrageRepository);

        AnfrageErstellenDto dto = new AnfrageErstellenDto();
        dto.setAbgeschlossen(true);

        AnfrageResponseDto ergebnis = service.aktualisiereAnfrage(42L, dto);

        assertThat(ergebnis.isAbgeschlossen()).isTrue();
        assertThat(anfrage.getKurzbeschreibung()).isEqualTo("Geländer 12 m, verzinkt, bitte Angebot");
        assertThat(anfrage.getBauvorhaben()).isEqualTo("Geländer Musterweg");
        assertThat(anfrage.getProjektStrasse()).isEqualTo("Musterweg 1");
        assertThat(anfrage.getBetrag()).isEqualByComparingTo("1585.08");
    }

    @Test
    void aktualisierenUebernimmtMitgeschickteFelderUndLeertMitLeeremText() {
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        AnfrageService service = neueServiceMitAnfragen(anfrageRepository);
        Anfrage anfrage = anfrageMitBeschreibung(anfrageRepository);

        AnfrageErstellenDto dto = new AnfrageErstellenDto();
        dto.setBauvorhaben("Treppe Musterweg");
        dto.setProjektStrasse("");
        dto.setProjektPlz("12345");
        dto.setProjektOrt("Musterstadt");
        dto.setKurzbeschreibung("");
        dto.setAnlegedatum(LocalDate.of(2026, 10, 2));
        dto.setKundenEmails(List.of("max@example.com"));

        service.aktualisiereAnfrage(42L, dto);

        assertThat(anfrage.getBauvorhaben()).isEqualTo("Treppe Musterweg");
        assertThat(anfrage.getProjektStrasse()).isEmpty();
        assertThat(anfrage.getProjektPlz()).isEqualTo("12345");
        assertThat(anfrage.getProjektOrt()).isEqualTo("Musterstadt");
        assertThat(anfrage.getKurzbeschreibung()).isEmpty();
        assertThat(anfrage.getAnlegedatum()).isEqualTo(LocalDate.of(2026, 10, 2));
        assertThat(anfrage.getKundenEmails()).containsExactly("max@example.com");
    }

    @Test
    void aktualisierenUnbekannteAnfrageLiefertNull() {
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        AnfrageService service = neueServiceMitAnfragen(anfrageRepository);
        when(anfrageRepository.findById(99L)).thenReturn(Optional.empty());

        assertThat(service.aktualisiereAnfrage(99L, new AnfrageErstellenDto())).isNull();
    }

    /** Der Betrag kommt nur aus den Geschäftsdokumenten, nie aus dem Anlege-Dialog. */
    @Test
    void erstellenSpeichertBeschreibungAberKeinenBetrag() {
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        AnfrageService service = neueServiceMitAnfragen(anfrageRepository);
        when(anfrageRepository.save(any(Anfrage.class))).thenAnswer(inv -> inv.getArgument(0));

        AnfrageErstellenDto dto = new AnfrageErstellenDto();
        dto.setBauvorhaben("Geländer Musterweg");
        dto.setKurzbeschreibung("Geländer 12 m");
        dto.setAbgeschlossen(false);

        AnfrageResponseDto ergebnis = service.erstelleAnfrage(dto);

        assertThat(ergebnis.getBetrag()).isNull();
        assertThat(ergebnis.getKurzbeschreibung()).isEqualTo("Geländer 12 m");
        assertThat(ergebnis.getAnlegedatum()).isEqualTo(LocalDate.now());
    }

    private AnfrageService neueServiceMitAnfragen(AnfrageRepository anfrageRepository) {
        return neueServiceMitAnfragen(anfrageRepository, mock(DokumentFreigabeService.class));
    }

    private AnfrageService neueServiceMitAnfragen(AnfrageRepository anfrageRepository,
            DokumentFreigabeService dokumentFreigabeService) {
        DateiSpeicherService dateiSpeicherService = mock(DateiSpeicherService.class);
        AnfrageDokumentRepository anfrageDokumentRepository = mock(AnfrageDokumentRepository.class);
        KundeRepository kundeRepository = mock(KundeRepository.class);
        org.springframework.context.ApplicationEventPublisher eventPublisher = mock(org.springframework.context.ApplicationEventPublisher.class);
        AusgangsGeschaeftsDokumentService ausgangsGeschaeftsDokumentService = mock(AusgangsGeschaeftsDokumentService.class);
        return new AnfrageService(anfrageRepository, dateiSpeicherService, anfrageDokumentRepository,
                kundeRepository,
                mock(org.example.kalkulationsprogramm.repository.EmailRepository.class), mock(org.example.kalkulationsprogramm.repository.EmailReiterRepository.class),
                mock(org.example.kalkulationsprogramm.repository.ProjektRepository.class),
                mock(org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository.class),
                null, eventPublisher, ausgangsGeschaeftsDokumentService,
                dokumentFreigabeService, new TransactionTemplate(mock(PlatformTransactionManager.class)),
                mock(org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService.class),
                mock(org.example.kalkulationsprogramm.service.terminkalender.AnfrageKalenderBereinigung.class));
    }

    private Anfrage anfrageMit(long id, LocalDateTime createdAt) {
        Anfrage a = new Anfrage();
        a.setId(id);
        Kunde k = new Kunde();
        k.setName("Max Mustermann " + id);
        a.setKunde(k);
        a.setCreatedAt(createdAt);
        return a;
    }

    @Test
    void sucheSeitePaginiertUndLiefertGesamt() {
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        AnfrageService service = neueServiceMitAnfragen(anfrageRepository);

        List<Anfrage> dreizehn = new ArrayList<>();
        for (int i = 0; i < 13; i++) {
            dreizehn.add(anfrageMit(i + 1, LocalDateTime.of(2024, 1, 1, 0, 0).plusHours(i)));
        }
        when(anfrageRepository.findAllWithKundenEmails()).thenReturn(dreizehn);

        AnfrageSeiteResponseDto seite = service.sucheSeite(null, null, null, null, null, false, 0, 12);

        assertThat(seite.gesamt()).isEqualTo(13);
        assertThat(seite.seite()).isZero();
        assertThat(seite.seitenGroesse()).isEqualTo(12);
        assertThat(seite.anfragen()).hasSize(12);
    }

    @Test
    void sucheSeiteAusserhalbBereichLiefertLeerenSliceMitKorrektemGesamt() {
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        AnfrageService service = neueServiceMitAnfragen(anfrageRepository);

        when(anfrageRepository.findAllWithKundenEmails()).thenReturn(List.of(
                anfrageMit(1, LocalDateTime.of(2024, 1, 1, 0, 0)),
                anfrageMit(2, LocalDateTime.of(2024, 1, 2, 0, 0))));

        AnfrageSeiteResponseDto seite = service.sucheSeite(null, null, null, null, null, false, 5, 12);

        assertThat(seite.anfragen()).isEmpty();
        assertThat(seite.gesamt()).isEqualTo(2);
        assertThat(seite.seite()).isEqualTo(5);
    }

    @Test
    void sucheSeiteSortiertNeuesteZuerst() {
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        AnfrageService service = neueServiceMitAnfragen(anfrageRepository);

        Anfrage alt = anfrageMit(1L, LocalDateTime.of(2024, 1, 1, 0, 0));
        Anfrage neu = anfrageMit(2L, LocalDateTime.of(2024, 6, 1, 0, 0));
        Anfrage mittel = anfrageMit(3L, LocalDateTime.of(2024, 3, 1, 0, 0));
        when(anfrageRepository.findAllWithKundenEmails()).thenReturn(List.of(alt, neu, mittel));

        AnfrageSeiteResponseDto seite = service.sucheSeite(null, null, null, null, null, false, 0, 12);

        assertThat(seite.anfragen()).extracting(AnfrageResponseDto::getId)
                .containsExactly(2L, 3L, 1L);
    }

    @Test
    void sucheSeiteFiltertAnfragenMitProjektWennNurOhneProjekt() {
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        AnfrageService service = neueServiceMitAnfragen(anfrageRepository);

        Anfrage offen = anfrageMit(1L, LocalDateTime.of(2024, 1, 1, 0, 0));
        Anfrage zugeordnet = anfrageMit(2L, LocalDateTime.of(2024, 2, 1, 0, 0));
        Projekt p = new Projekt();
        p.setId(99L);
        zugeordnet.setProjekt(p);
        when(anfrageRepository.findAllWithKundenEmails()).thenReturn(List.of(offen, zugeordnet));

        AnfrageSeiteResponseDto seite = service.sucheSeite(null, null, null, null, null, true, 0, 12);

        assertThat(seite.gesamt()).isEqualTo(1);
        assertThat(seite.anfragen()).extracting(AnfrageResponseDto::getId).containsExactly(1L);
    }

    /**
     * Kernfall des Bugfixes: Der Angebots-Status-Filter muss VOR der Paginierung greifen.
     * Sonst bleibt ein Treffer, der erst auf Seite 2 liegt, für den Nutzer unsichtbar.
     */
    @Test
    void sucheSeiteFiltertNachFreigabeStatusVorDerPaginierung() {
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        DokumentFreigabeService dokumentFreigabeService = mock(DokumentFreigabeService.class);
        AnfrageService service = neueServiceMitAnfragen(anfrageRepository, dokumentFreigabeService);

        List<Anfrage> vierzehn = new ArrayList<>();
        for (int i = 0; i < 14; i++) {
            vierzehn.add(anfrageMit(i + 1, LocalDateTime.of(2024, 1, 1, 0, 0).plusHours(i)));
        }
        when(anfrageRepository.findAllWithKundenEmails()).thenReturn(vierzehn);
        // Anfrage 1 ist die älteste und läge bei Seitengröße 12 auf Seite 2.
        when(dokumentFreigabeService.findJuengsteProAnfrage(anyList()))
                .thenReturn(java.util.Map.of(1L, freigabeMit(FreigabeStatus.PENDING)));

        AnfrageSeiteResponseDto seite = service.sucheSeite(
                null, null, null, null, null, false, "pending", 0, 12);

        assertThat(seite.gesamt()).isEqualTo(1);
        assertThat(seite.anfragen()).extracting(AnfrageResponseDto::getId).containsExactly(1L);
    }

    @Test
    void sucheSeiteBehandeltExpiredUndRevokedAlsAbgelaufen() {
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        DokumentFreigabeService dokumentFreigabeService = mock(DokumentFreigabeService.class);
        AnfrageService service = neueServiceMitAnfragen(anfrageRepository, dokumentFreigabeService);

        when(anfrageRepository.findAllWithKundenEmails()).thenReturn(List.of(
                anfrageMit(1L, LocalDateTime.of(2024, 1, 1, 0, 0)),
                anfrageMit(2L, LocalDateTime.of(2024, 1, 2, 0, 0)),
                anfrageMit(3L, LocalDateTime.of(2024, 1, 3, 0, 0))));
        when(dokumentFreigabeService.findJuengsteProAnfrage(anyList())).thenReturn(java.util.Map.of(
                1L, freigabeMit(FreigabeStatus.EXPIRED),
                2L, freigabeMit(FreigabeStatus.REVOKED),
                3L, freigabeMit(FreigabeStatus.ACCEPTED)));

        AnfrageSeiteResponseDto seite = service.sucheSeite(
                null, null, null, null, null, false, "expired", 0, 12);

        assertThat(seite.gesamt()).isEqualTo(2);
        assertThat(seite.anfragen()).extracting(AnfrageResponseDto::getId).containsExactly(2L, 1L);
    }

    @Test
    void sucheSeiteIgnoriertUnbekanntenUndLeerenFreigabeFilter() {
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        DokumentFreigabeService dokumentFreigabeService = mock(DokumentFreigabeService.class);
        AnfrageService service = neueServiceMitAnfragen(anfrageRepository, dokumentFreigabeService);

        when(anfrageRepository.findAllWithKundenEmails()).thenReturn(List.of(
                anfrageMit(1L, LocalDateTime.of(2024, 1, 1, 0, 0)),
                anfrageMit(2L, LocalDateTime.of(2024, 1, 2, 0, 0))));

        assertThat(service.sucheSeite(null, null, null, null, null, false, "all", 0, 12).gesamt())
                .isEqualTo(2);
        assertThat(service.sucheSeite(null, null, null, null, null, false, "'; DROP TABLE anfrage; --", 0, 12)
                .gesamt()).isEqualTo(2);
        assertThat(service.sucheSeite(null, null, null, null, null, false, "   ", 0, 12).gesamt())
                .isEqualTo(2);
        verify(dokumentFreigabeService, never()).findJuengsteProAnfrage(anyList());
    }

    private AnfrageService serviceMitDreiAnfragen(AnfrageRepository anfrageRepository) {
        Anfrage offenWebseite = anfrageMit(1L, LocalDateTime.of(2024, 1, 1, 0, 0));
        Anfrage beendetManuell = anfrageMit(2L, LocalDateTime.of(2024, 1, 2, 0, 0));
        beendetManuell.setAbgeschlossen(true);
        Anfrage offenManuell = anfrageMit(3L, LocalDateTime.of(2024, 1, 3, 0, 0));
        when(anfrageRepository.findAllWithKundenEmails())
                .thenReturn(List.of(offenWebseite, beendetManuell, offenManuell));
        when(anfrageRepository.findFunnelAnfrageIds(AnfrageFunnelService.SYSTEM_MITARBEITER_KENNUNG))
                .thenReturn(List.of(1L));
        return neueServiceMitAnfragen(anfrageRepository);
    }

    private List<Long> ids(AnfrageSeiteResponseDto seite) {
        return seite.anfragen().stream().map(AnfrageResponseDto::getId).toList();
    }

    @Test
    void sucheSeiteGefiltertNachStatus() {
        AnfrageService service = serviceMitDreiAnfragen(mock(AnfrageRepository.class));

        assertThat(ids(service.sucheSeiteGefiltert(null, null, null, null, null, false,
                new AnfrageListenFilter(null, "offen", null, null), 0, 12))).containsExactly(3L, 1L);
        assertThat(ids(service.sucheSeiteGefiltert(null, null, null, null, null, false,
                new AnfrageListenFilter(null, "BEENDET", null, null), 0, 12))).containsExactly(2L);
        assertThat(ids(service.sucheSeiteGefiltert(null, null, null, null, null, false,
                new AnfrageListenFilter(null, "alle", null, null), 0, 12))).containsExactly(3L, 2L, 1L);
    }

    @Test
    void sucheSeiteGefiltertNachHerkunftUndMarkiertWebseite() {
        AnfrageService service = serviceMitDreiAnfragen(mock(AnfrageRepository.class));

        AnfrageSeiteResponseDto webseite = service.sucheSeiteGefiltert(null, null, null, null, null, false,
                new AnfrageListenFilter(null, null, "webseite", null), 0, 12);
        assertThat(ids(webseite)).containsExactly(1L);
        assertThat(webseite.anfragen().get(0).getAusWebseite()).isTrue();

        AnfrageSeiteResponseDto manuell = service.sucheSeiteGefiltert(null, null, null, null, null, false,
                new AnfrageListenFilter(null, null, "manuell", null), 0, 12);
        assertThat(ids(manuell)).containsExactly(3L, 2L);
        assertThat(manuell.anfragen()).extracting(AnfrageResponseDto::getAusWebseite).containsOnly(false);
    }

    @Test
    void sucheSeiteGefiltertSortiertNachAnlegezeitpunkt() {
        AnfrageService service = serviceMitDreiAnfragen(mock(AnfrageRepository.class));

        assertThat(ids(service.sucheSeiteGefiltert(null, null, null, null, null, false,
                new AnfrageListenFilter(null, null, null, "alt"), 0, 12))).containsExactly(1L, 2L, 3L);
        // Unbekannte Werte fallen auf „neueste zuerst" und „nicht einschränken" zurück.
        assertThat(ids(service.sucheSeiteGefiltert(null, null, null, null, null, false,
                new AnfrageListenFilter(null, "<script>alert(1)</script>", "'; DROP TABLE anfrage; --", "x"), 0, 12)))
                .containsExactly(3L, 2L, 1L);
        assertThat(ids(service.sucheSeiteGefiltert(null, null, null, null, null, false, null, 0, 12)))
                .containsExactly(3L, 2L, 1L);
    }

    @Test
    void sucheSeiteGefiltertFragtWebseitenIdsNurBeiTreffernAb() {
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        when(anfrageRepository.findAllWithKundenEmails()).thenReturn(List.of());
        AnfrageService service = neueServiceMitAnfragen(anfrageRepository);

        assertThat(service.sucheSeiteGefiltert(null, null, null, null, null, false,
                new AnfrageListenFilter(null, null, "webseite", null), 0, 12).gesamt()).isZero();
        verify(anfrageRepository, never()).findFunnelAnfrageIds(org.mockito.ArgumentMatchers.anyString());
    }

    private DokumentFreigabe freigabeMit(FreigabeStatus status) {
        DokumentFreigabe freigabe = new DokumentFreigabe();
        freigabe.setStatus(status);
        return freigabe;
    }

    /**
     * Ein Kunde, der noch an anderen Daten haengt (Lieferantenrechnung, Kalender
     * ...), darf das Loeschen der Anfrage nicht mitreissen: Anfrage in einer
     * Transaktion (committet), Kunde in einer zweiten (zurueckgerollt).
     */
    @Test
    void loeschenMitKunde_kundeNochVerwendet_anfrageTrotzdemGeloescht() {
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        AnfrageDokumentRepository anfrageDokumentRepository = mock(AnfrageDokumentRepository.class);
        KundeRepository kundeRepository = mock(KundeRepository.class);
        org.example.kalkulationsprogramm.repository.EmailRepository emailRepository =
                mock(org.example.kalkulationsprogramm.repository.EmailRepository.class);
        org.example.kalkulationsprogramm.repository.ProjektRepository projektRepository =
                mock(org.example.kalkulationsprogramm.repository.ProjektRepository.class);
        org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository ausgangsRepository =
                mock(org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository.class);
        PlatformTransactionManager transaktionen = mock(PlatformTransactionManager.class);
        AnfrageService service = new AnfrageService(anfrageRepository, mock(DateiSpeicherService.class),
                anfrageDokumentRepository, kundeRepository, emailRepository, mock(org.example.kalkulationsprogramm.repository.EmailReiterRepository.class), projektRepository, ausgangsRepository,
                null, mock(org.springframework.context.ApplicationEventPublisher.class),
                mock(AusgangsGeschaeftsDokumentService.class), mock(DokumentFreigabeService.class),
                new TransactionTemplate(transaktionen),
                mock(org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService.class),
                mock(org.example.kalkulationsprogramm.service.terminkalender.AnfrageKalenderBereinigung.class));

        Kunde kunde = new Kunde();
        kunde.setId(7L);
        kunde.setName("Max Mustermann");
        Anfrage anfrage = new Anfrage();
        anfrage.setId(42L);
        anfrage.setKunde(kunde);
        when(anfrageRepository.findById(42L)).thenReturn(Optional.of(anfrage));
        when(kundeRepository.findById(7L)).thenReturn(Optional.of(kunde));
        // Kunde haengt noch an einer Lieferantenrechnung o.ae.
        doThrow(new org.springframework.dao.DataIntegrityViolationException("fk_kunde"))
                .when(kundeRepository).flush();

        AnfrageService.LoeschResult ergebnis = service.loescheMitPruefung(42L, true);

        assertThat(ergebnis.ok()).isTrue();
        assertThat(ergebnis.kundeMitgeloescht()).isFalse();
        verify(anfrageRepository).delete(anfrage);
        // Zwei getrennte Transaktionen: die Anfrage committet, der Kunde zurueckgerollt
        verify(transaktionen, times(2)).getTransaction(any());
        verify(transaktionen, times(1)).commit(any());
        verify(transaktionen, times(1)).rollback(any());
    }

    @Test
    void loeschenMitKunde_kundeVerwaist_wirdMitgeloescht() {
        var kalenderBereinigung = mock(org.example.kalkulationsprogramm.service.terminkalender.AnfrageKalenderBereinigung.class);
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        KundeRepository kundeRepository = mock(KundeRepository.class);
        AnfrageService service = new AnfrageService(anfrageRepository, mock(DateiSpeicherService.class),
                mock(AnfrageDokumentRepository.class), kundeRepository,
                mock(org.example.kalkulationsprogramm.repository.EmailRepository.class), mock(org.example.kalkulationsprogramm.repository.EmailReiterRepository.class),
                mock(org.example.kalkulationsprogramm.repository.ProjektRepository.class),
                mock(org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository.class),
                null, mock(org.springframework.context.ApplicationEventPublisher.class),
                mock(AusgangsGeschaeftsDokumentService.class), mock(DokumentFreigabeService.class),
                new TransactionTemplate(mock(PlatformTransactionManager.class)),
                mock(org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService.class),
                kalenderBereinigung);

        Kunde kunde = new Kunde();
        kunde.setId(7L);
        Anfrage anfrage = new Anfrage();
        anfrage.setId(42L);
        anfrage.setKunde(kunde);
        when(anfrageRepository.findById(42L)).thenReturn(Optional.of(anfrage));
        when(kundeRepository.findById(7L)).thenReturn(Optional.of(kunde));

        AnfrageService.LoeschResult ergebnis = service.loescheMitPruefung(42L, true);

        assertThat(ergebnis.ok()).isTrue();
        assertThat(ergebnis.kundeMitgeloescht()).isTrue();
        verify(kalenderBereinigung).vorDemLoeschen(42L);
        verify(kundeRepository).delete(kunde);
    }

    private static org.example.kalkulationsprogramm.domain.Email anfrageMail(Anfrage anfrage, boolean automatisch) {
        org.example.kalkulationsprogramm.domain.Email mail = new org.example.kalkulationsprogramm.domain.Email();
        mail.assignToAnfrage(anfrage);
        mail.setDirection(org.example.kalkulationsprogramm.domain.EmailDirection.OUT);
        mail.setAutomatischeBestaetigung(automatisch);
        return mail;
    }

    private static AnfrageService serviceMitMails(AnfrageRepository anfrageRepository,
            org.example.kalkulationsprogramm.repository.EmailRepository emailRepository) {
        return new AnfrageService(anfrageRepository, mock(DateiSpeicherService.class),
                mock(AnfrageDokumentRepository.class), mock(KundeRepository.class), emailRepository, mock(org.example.kalkulationsprogramm.repository.EmailReiterRepository.class),
                mock(org.example.kalkulationsprogramm.repository.ProjektRepository.class),
                mock(org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository.class),
                null, mock(org.springframework.context.ApplicationEventPublisher.class),
                mock(AusgangsGeschaeftsDokumentService.class), mock(DokumentFreigabeService.class),
                new TransactionTemplate(mock(PlatformTransactionManager.class)),
                mock(org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService.class),
                mock(org.example.kalkulationsprogramm.service.terminkalender.AnfrageKalenderBereinigung.class));
    }

    /** Webseiten-Anfrage mit nur der automatischen Eingangsbestätigung lässt sich löschen (Issue #272). */
    @Test
    void loeschen_nurAutomatischeBestaetigung_anfrageGeloeschtMailBleibtOhneZuordnung() {
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        var emailRepository = mock(org.example.kalkulationsprogramm.repository.EmailRepository.class);
        AnfrageService service = serviceMitMails(anfrageRepository, emailRepository);
        Anfrage anfrage = new Anfrage();
        anfrage.setId(42L);
        var bestaetigung = anfrageMail(anfrage, true);
        when(anfrageRepository.findById(42L)).thenReturn(Optional.of(anfrage));
        when(emailRepository.findByAnfrageOrderBySentAtDesc(anfrage)).thenReturn(List.of(bestaetigung));

        AnfrageService.LoeschResult ergebnis = service.loescheMitPruefung(42L, false);

        assertThat(ergebnis.ok()).isTrue();
        verify(anfrageRepository).delete(anfrage);
        verify(emailRepository).save(bestaetigung);
        assertThat(bestaetigung.getAnfrage()).isNull();
        assertThat(bestaetigung.getZuordnungTyp())
                .isEqualTo(org.example.kalkulationsprogramm.domain.EmailZuordnungTyp.KEINE);
    }

    /** Echte Korrespondenz sperrt das Löschen weiterhin – auch neben der Bestätigung. */
    @Test
    void loeschen_echteMailNebenBestaetigung_bleibtGesperrt() {
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        var emailRepository = mock(org.example.kalkulationsprogramm.repository.EmailRepository.class);
        AnfrageService service = serviceMitMails(anfrageRepository, emailRepository);
        Anfrage anfrage = new Anfrage();
        anfrage.setId(42L);
        var bestaetigung = anfrageMail(anfrage, true);
        when(anfrageRepository.findById(42L)).thenReturn(Optional.of(anfrage));
        when(emailRepository.findByAnfrageOrderBySentAtDesc(anfrage))
                .thenReturn(List.of(anfrageMail(anfrage, false), bestaetigung));

        AnfrageService.LoeschResult ergebnis = service.loescheMitPruefung(42L, false);

        assertThat(ergebnis.ok()).isFalse();
        assertThat(ergebnis.grund()).isEqualTo(AnfrageService.LoeschGrund.EMAIL_VORHANDEN);
        verify(anfrageRepository, never()).delete(any(Anfrage.class));
        assertThat(bestaetigung.getAnfrage()).isSameAs(anfrage);
    }
}
