package org.example.kalkulationsprogramm.service.ansprechpartner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import org.example.kalkulationsprogramm.domain.Anrede;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.KundeAnsprechpartner;
import org.example.kalkulationsprogramm.dto.Kunde.KundeAnsprechpartnerDto;
import org.example.kalkulationsprogramm.dto.ansprechpartner.AnsprechpartnerFelderDto;
import org.example.kalkulationsprogramm.event.EmailAddressChangedEvent;
import org.example.kalkulationsprogramm.repository.KundeAnsprechpartnerRepository;
import org.example.kalkulationsprogramm.repository.KundeRepository;
import org.example.kalkulationsprogramm.service.telefon.RufnummernZuordnungService;

@ExtendWith(MockitoExtension.class)
class KundeAnsprechpartnerServiceTest {

    @Mock KundeAnsprechpartnerRepository repository;
    @Mock KundeRepository kundeRepository;
    @Mock RufnummernZuordnungService rufnummern;
    @Mock ApplicationEventPublisher ereignisse;

    private KundeAnsprechpartnerService service;
    private Kunde kunde;

    @BeforeEach
    void setUp() {
        service = new KundeAnsprechpartnerService(repository, kundeRepository, rufnummern, ereignisse);
        kunde = new Kunde();
        kunde.setId(7L);
        kunde.setName("Musterbau GmbH");
        kunde.setAnrede(Anrede.FIRMA);
        lenient().when(kundeRepository.findeZumAendern(7L)).thenReturn(Optional.of(kunde));
        lenient().when(repository.save(any())).thenAnswer(a -> {
            KundeAnsprechpartner p = a.getArgument(0);
            p.setId(11L);
            return p;
        });
    }

    private static AnsprechpartnerFelderDto eingabe(String anrede, String vorname, String nachname) {
        AnsprechpartnerFelderDto r = new AnsprechpartnerFelderDto();
        r.setAnrede(anrede);
        r.setVorname(vorname);
        r.setNachname(nachname);
        return r;
    }

    private KundeAnsprechpartner person(long id, String vorname, Anrede anrede, boolean haupt) {
        KundeAnsprechpartner a = new KundeAnsprechpartner();
        a.setId(id);
        a.setKunde(kunde);
        a.setVorname(vorname);
        a.setNachname("Mustermann");
        a.setAnrede(anrede);
        a.setHauptansprechpartner(haupt);
        lenient().when(repository.findByIdAndKundeId(id, 7L)).thenReturn(Optional.of(a));
        if (haupt) {
            kunde.uebernimmHauptansprechpartner(vorname + " Mustermann", anrede);
        }
        return a;
    }

    private static void erwarteStatus(Runnable aufruf, HttpStatus status, String meldung) {
        assertThatThrownBy(aufruf::run).isInstanceOfSatisfying(ResponseStatusException.class, e -> {
            assertThat(e.getStatusCode()).isEqualTo(status);
            assertThat(e.getReason()).isEqualTo(meldung);
        });
    }

    @Test
    @DisplayName("Liste: höchstens 200, als DTO; unbekannter Kunde → 404")
    void liste() {
        when(kundeRepository.existsById(7L)).thenReturn(true);
        KundeAnsprechpartner max = person(3L, "Max", Anrede.HERR, true);
        when(repository.findeFuerKunde(7L, PageRequest.of(0, 200))).thenReturn(List.of(max));

        assertThat(service.liste(7L)).singleElement().satisfies(dto -> {
            assertThat(dto.getId()).isEqualTo(3L);
            assertThat(dto.getVorname()).isEqualTo("Max");
            assertThat(dto.isHauptansprechpartner()).isTrue();
        });
        erwarteStatus(() -> service.liste(99L), HttpStatus.NOT_FOUND, "Kunde nicht gefunden.");
    }

    @Test
    @DisplayName("Der erste Ansprechpartner wird Hauptansprechpartner, der Kunde bekommt Name und Anrede")
    void ersterWirdHaupt() {
        when(repository.countByKundeId(7L)).thenReturn(0L);

        KundeAnsprechpartnerDto dto = service.anlegen(7L, eingabe("FRAU", " Erika ", "Musterfrau"));

        assertThat(dto.getId()).isEqualTo(11L);
        assertThat(dto.isHauptansprechpartner()).isTrue();
        assertThat(kunde.getAnsprechspartner()).isEqualTo("Erika Musterfrau");
        assertThat(kunde.anredeAnschreiben()).isEqualTo(Anrede.FRAU);
        assertThat(kunde.getAnrede()).as("Anrede am Kunden bleibt").isEqualTo(Anrede.FIRMA);
        verify(rufnummern).verwerfeCache();
        verifyNoInteractions(ereignisse);
    }

    @Test
    @DisplayName("Jeder weitere ist kein Hauptansprechpartner – auch wenn der Kunde gerade keinen hat")
    void weitereSindNichtHaupt() {
        when(repository.countByKundeId(7L)).thenReturn(1L);

        assertThat(service.anlegen(7L, eingabe("HERR", "Max", "Mustermann")).isHauptansprechpartner()).isFalse();
        assertThat(kunde.getAnsprechspartner()).isNull();
    }

    @Test
    @DisplayName("Eine neue E-Mail wird als neue Kundenadresse gemeldet, eine unveränderte nicht")
    void meldetNeueAdresse() {
        AnsprechpartnerFelderDto r = eingabe(null, "Max", "Mustermann");
        r.setEmail("Max.Mustermann@example.com");
        service.anlegen(7L, r);

        ArgumentCaptor<EmailAddressChangedEvent> ereignis = ArgumentCaptor.forClass(EmailAddressChangedEvent.class);
        verify(ereignisse).publishEvent(ereignis.capture());
        assertThat(ereignis.getValue().getEntityType()).isEqualTo(EmailAddressChangedEvent.EntityType.KUNDE);
        assertThat(ereignis.getValue().getEntityId()).isEqualTo(7L);
        assertThat(ereignis.getValue().getNewAddresses()).containsExactly("max.mustermann@example.com");

        person(3L, "Max", null, false).setEmail("max.mustermann@example.com");
        service.aendern(7L, 3L, r);
        verify(ereignisse).publishEvent(any(EmailAddressChangedEvent.class));
    }

    @Test
    @DisplayName("Grenzen und Fehler beim Anlegen: 200 Personen, unbekannter und gesperrter Kunde, leerer Nachname")
    void anlegenFehler() {
        when(repository.countByKundeId(7L)).thenReturn(200L);
        erwarteStatus(() -> service.anlegen(7L, eingabe(null, null, "Mustermann")), HttpStatus.BAD_REQUEST,
                "Höchstens 200 Ansprechpartner je Kunde.");
        erwarteStatus(() -> service.anlegen(99L, eingabe(null, null, "Mustermann")), HttpStatus.NOT_FOUND,
                "Kunde nicht gefunden.");
        erwarteStatus(() -> service.anlegen(7L, eingabe(null, null, " ")), HttpStatus.BAD_REQUEST,
                "Bitte einen Nachnamen eintragen.");
        kunde.setGesperrtAm(LocalDateTime.now());
        assertThatThrownBy(() -> service.anlegen(7L, eingabe(null, null, "Mustermann")))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
        verify(repository, never()).save(any());
        verifyNoInteractions(rufnummern, ereignisse);
    }

    @Test
    @DisplayName("Ändern: beim Hauptansprechpartner ziehen Name und Anrede am Kunden mit, die Markierung bleibt")
    void aendern() {
        person(3L, "Max", Anrede.HERR, true);

        KundeAnsprechpartnerDto dto = service.aendern(7L, 3L, eingabe(null, "Erika", "Musterfrau"));

        assertThat(dto.isHauptansprechpartner()).isTrue();
        assertThat(kunde.getAnsprechspartner()).isEqualTo("Erika Musterfrau");
        assertThat(kunde.anredeAnschreiben()).as("ohne Anrede „Damen und Herren“, nicht die des Kunden").isNull();
    }

    @Test
    @DisplayName("Ändern einer anderen Person lässt den Kunden in Ruhe")
    void aendernNichtHaupt() {
        person(3L, "Max", Anrede.HERR, true);
        person(4L, "Moritz", Anrede.HERR, false);

        assertThat(service.aendern(7L, 4L, eingabe("FRAU", "Erika", "Musterfrau")).isHauptansprechpartner()).isFalse();
        assertThat(kunde.getAnsprechspartner()).isEqualTo("Max Mustermann");
    }

    @Test
    @DisplayName("Wechsel: erst die alte Markierung löschen und schreiben, dann die neue setzen; Antwort ist die ganze Liste")
    void wechsel() {
        KundeAnsprechpartner alt = person(3L, "Max", Anrede.HERR, true);
        KundeAnsprechpartner neu = person(4L, "Erika", Anrede.FRAU, false);
        when(repository.findByKundeIdAndHauptansprechpartnerTrue(7L)).thenReturn(List.of(alt));
        when(repository.findeFuerKunde(eq(7L), any())).thenReturn(List.of(neu, alt));

        List<KundeAnsprechpartnerDto> liste = service.macheZumHaupt(7L, 4L);

        assertThat(alt.isHauptansprechpartner()).isFalse();
        assertThat(neu.isHauptansprechpartner()).isTrue();
        assertThat(kunde.getAnsprechspartner()).isEqualTo("Erika Mustermann");
        assertThat(kunde.anredeAnschreiben()).isEqualTo(Anrede.FRAU);
        assertThat(liste).extracting(KundeAnsprechpartnerDto::getId).containsExactly(4L, 3L);
        InOrder reihenfolge = inOrder(kundeRepository, repository);
        reihenfolge.verify(kundeRepository).findeZumAendern(7L);
        reihenfolge.verify(repository).findByKundeIdAndHauptansprechpartnerTrue(7L);
        reihenfolge.verify(repository).flush();
    }

    @Test
    @DisplayName("Hauptansprechpartner löschen: niemand rückt nach, Dokumente nehmen wieder den Kunden")
    void loeschenHaupt() {
        KundeAnsprechpartner max = person(3L, "Max", Anrede.HERR, true);
        kunde.setAnrede(Anrede.FAMILIE);

        service.loeschen(7L, 3L);

        verify(repository).delete(max);
        assertThat(kunde.getAnsprechspartner()).isNull();
        assertThat(kunde.anredeAnschreiben()).isEqualTo(Anrede.FAMILIE);
        verify(rufnummern).verwerfeCache();
    }

    @Test
    @DisplayName("Fremder Ansprechpartner → 404, unbekannter Kunde → „Kunde nicht gefunden.“")
    void nichtGefunden() {
        when(repository.findByIdAndKundeId(5L, 7L)).thenReturn(Optional.empty());
        for (Runnable aufruf : List.<Runnable>of(() -> service.aendern(7L, 5L, eingabe(null, null, "Mustermann")),
                () -> service.macheZumHaupt(7L, 5L), () -> service.loeschen(7L, 5L))) {
            erwarteStatus(aufruf, HttpStatus.NOT_FOUND, "Ansprechpartner nicht gefunden.");
        }
        erwarteStatus(() -> service.loeschen(99L, 5L), HttpStatus.NOT_FOUND, "Kunde nicht gefunden.");
    }

    @Test
    @DisplayName("Website-Anfrage: Hauptansprechpartner ohne Adress-Ereignis")
    void ausWebsiteAnfrage() {
        service.legeErstenAn(kunde, "Max", "Mustermann");

        ArgumentCaptor<KundeAnsprechpartner> gespeichert = ArgumentCaptor.forClass(KundeAnsprechpartner.class);
        verify(repository).save(gespeichert.capture());
        assertThat(gespeichert.getValue().isHauptansprechpartner()).isTrue();
        assertThat(gespeichert.getValue().getVorname()).isEqualTo("Max");
        assertThat(kunde.getAnsprechspartner()).isEqualTo("Max Mustermann");
        verifyNoInteractions(ereignisse);
    }

    @Test
    @DisplayName("Datenschutz: alle Personen weg, der Kunde hat keinen Ansprechpartner mehr")
    void entferneAlle() {
        person(3L, "Max", Anrede.HERR, true);

        service.entferneAlle(kunde);

        InOrder reihenfolge = inOrder(kundeRepository, repository);
        reihenfolge.verify(kundeRepository).findeZumAendern(7L);
        reihenfolge.verify(repository).loescheAlleVonKunde(7L);
        assertThat(kunde.getAnsprechspartner()).isNull();
        verify(rufnummern).verwerfeCache();
    }
}
