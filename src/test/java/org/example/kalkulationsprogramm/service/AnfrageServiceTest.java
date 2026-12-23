package org.example.kalkulationsprogramm.service;

import org.example.kalkulationsprogramm.service.nummern.TestNummern;
import org.example.kalkulationsprogramm.service.steuer.TestSteuer;
import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageErstellenDto;
import org.example.kalkulationsprogramm.mapper.AnfrageDtoMapper;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageResponseDto;
import org.example.kalkulationsprogramm.repository.AnfrageDokumentRepository;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.KundeRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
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
        AnfrageService service = new AnfrageService(anfrageRepository,
                dateiSpeicherService,
                kundeRepository,
                mock(org.example.kalkulationsprogramm.repository.EmailReiterRepository.class),
                eventPublisher,
                mock(org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService.class),
                new AnfrageDtoMapper(anfrageDokumentRepository, ausgangsGeschaeftsDokumentService, TestSteuer.nettopreise(Steuerart.REGEL)),
                TestNummern.anfragen(anfrageRepository));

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
    void findeDtoZaehltNurDieEmailVerlaeufeFuerDenReiter() {
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        var reiterRepository = mock(org.example.kalkulationsprogramm.repository.EmailReiterRepository.class);
        AnfrageService service = new AnfrageService(anfrageRepository,
                mock(DateiSpeicherService.class),
                mock(KundeRepository.class),
                reiterRepository,
                mock(org.springframework.context.ApplicationEventPublisher.class),
                mock(org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService.class),
                new AnfrageDtoMapper(mock(AnfrageDokumentRepository.class), mock(AusgangsGeschaeftsDokumentService.class), TestSteuer.nettopreise(Steuerart.REGEL)),
                TestNummern.anfragen(anfrageRepository));
        Anfrage anfrage = new Anfrage();
        anfrage.setId(5L);
        when(anfrageRepository.findById(5L)).thenReturn(Optional.of(anfrage));
        when(reiterRepository.anzahlVerlaeufe(org.example.kalkulationsprogramm.domain.EmailBezug.ANFRAGE, 5L))
                .thenReturn(140L);

        AnfrageResponseDto dto = service.findeDto(5L);

        assertThat(dto.getEmailAnzahl()).isEqualTo(140L);
    }

    @Test
    void erstelltAnfrageOhneKundenIdOhneFehler() {
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        DateiSpeicherService dateiSpeicherService = mock(DateiSpeicherService.class);
        AnfrageDokumentRepository anfrageDokumentRepository = mock(AnfrageDokumentRepository.class);
        KundeRepository kundeRepository = mock(KundeRepository.class);
        org.springframework.context.ApplicationEventPublisher eventPublisher = mock(org.springframework.context.ApplicationEventPublisher.class);
        AusgangsGeschaeftsDokumentService ausgangsGeschaeftsDokumentService = mock(AusgangsGeschaeftsDokumentService.class);
        AnfrageService service = new AnfrageService(anfrageRepository,
                dateiSpeicherService,
                kundeRepository,
                mock(org.example.kalkulationsprogramm.repository.EmailReiterRepository.class),
                eventPublisher,
                mock(org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService.class),
                new AnfrageDtoMapper(anfrageDokumentRepository, ausgangsGeschaeftsDokumentService, TestSteuer.nettopreise(Steuerart.REGEL)),
                TestNummern.anfragen(anfrageRepository));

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
        return new AnfrageService(anfrageRepository, mock(DateiSpeicherService.class), mock(KundeRepository.class),
                mock(org.example.kalkulationsprogramm.repository.EmailReiterRepository.class),
                mock(org.springframework.context.ApplicationEventPublisher.class),
                mock(org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService.class),
                new AnfrageDtoMapper(mock(AnfrageDokumentRepository.class),
                        mock(AusgangsGeschaeftsDokumentService.class), TestSteuer.nettopreise(Steuerart.REGEL)),
                TestNummern.anfragen(anfrageRepository));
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

    /** Fehlt für die eigene Nummer der Kunde, darf kein Bild ohne Anfrage auf der Platte liegen bleiben. */
    @Test
    void ohneMoeglicheNummerWirdKeinBildGespeichert() {
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        DateiSpeicherService dateiSpeicherService = mock(DateiSpeicherService.class);
        KundeRepository kundeRepository = mock(KundeRepository.class);
        TestNummern nummern = new TestNummern(mock(org.example.kalkulationsprogramm.repository.ProjektRepository.class),
                mock(org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository.class), anfrageRepository)
                .regel(new org.example.kalkulationsprogramm.service.nummern.NummernRegelWerte(
                        org.example.kalkulationsprogramm.domain.NummernBereich.ANFRAGE,
                        org.example.kalkulationsprogramm.domain.NummernFormat.MUSTER, "{JJJJ}-{KN}-{NR}", "", "",
                        org.example.kalkulationsprogramm.domain.NummernZeitraum.JAHR,
                        org.example.kalkulationsprogramm.domain.NummernZaehlbereich.KUNDE, 1, false, java.util.Map.of()));
        AnfrageService service = new AnfrageService(anfrageRepository, dateiSpeicherService, kundeRepository,
                mock(org.example.kalkulationsprogramm.repository.EmailReiterRepository.class),
                mock(org.springframework.context.ApplicationEventPublisher.class),
                mock(org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService.class),
                new AnfrageDtoMapper(mock(AnfrageDokumentRepository.class), mock(AusgangsGeschaeftsDokumentService.class), TestSteuer.nettopreise(Steuerart.REGEL)),
                nummern.anfrageNummern);
        when(anfrageRepository.save(any(Anfrage.class))).thenAnswer(i -> i.getArgument(0));
        when(dateiSpeicherService.speichereBild(any())).thenReturn("/bilder/tor.jpg");
        var bild = new org.springframework.mock.web.MockMultipartFile("bild", "tor.jpg", "image/jpeg", new byte[] { 1 });
        AnfrageErstellenDto dto = new AnfrageErstellenDto();
        dto.setBauvorhaben("Tor");
        dto.setAnlegedatum(LocalDate.of(2026, 12, 1));

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.erstelleAnfrage(dto, bild))
                .hasMessageContaining("Bitte zuerst einen Kunden auswählen.");
        verify(dateiSpeicherService, never()).speichereBild(any());
        verify(anfrageRepository, never()).save(any());

        Kunde kunde = new Kunde();
        kunde.setId(7L);
        kunde.setKundennummer("1042");
        when(kundeRepository.findById(7L)).thenReturn(Optional.of(kunde));
        dto.setKundenId(7L);
        AnfrageResponseDto angelegt = service.erstelleAnfrage(dto, bild);
        assertThat(angelegt.getAnfragenummer()).isEqualTo("2026-1042-1");
        assertThat(angelegt.getBildUrl()).isEqualTo("/bilder/tor.jpg");
    }
}
