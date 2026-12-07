package org.example.kalkulationsprogramm.service.telefon;

import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.Sprachnachricht;
import org.example.kalkulationsprogramm.domain.TelefonAnruf;
import org.example.kalkulationsprogramm.domain.TelefonAnrufArt;
import org.example.kalkulationsprogramm.domain.TelefonZuordnung;
import org.example.kalkulationsprogramm.dto.Telefon.SprachnachrichtDto;
import org.example.kalkulationsprogramm.dto.Telefon.TelefonAnrufDto;
import org.example.kalkulationsprogramm.repository.KontaktRufnummerRepository;
import org.example.kalkulationsprogramm.repository.SprachnachrichtRepository;
import org.example.kalkulationsprogramm.repository.SteuerberaterKontaktRepository;
import org.example.kalkulationsprogramm.repository.TelefonAnrufRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Einzelabruf eines Anrufs bzw. einer Sprachnachricht (Link aus der Glocke, Eintrag steht nicht auf
 * der ersten Seite): gleiche Abbildung wie die Liste, unbekannte IDs → 404 mit verständlicher Meldung.
 */
@ExtendWith(MockitoExtension.class)
class TelefonServiceEinzelabrufTest {

    @Mock TelefonAnrufRepository anrufRepository;
    @Mock SprachnachrichtRepository nachrichtRepository;
    @Mock KontaktRufnummerRepository kontaktRufnummerRepository;
    @Mock SteuerberaterKontaktRepository steuerberaterRepository;
    @Mock RufnummernZuordnungService zuordnung;
    @Mock SprachnachrichtDateiablage ablage;

    private TelefonService service() {
        return new TelefonService(anrufRepository, nachrichtRepository, kontaktRufnummerRepository,
                steuerberaterRepository, zuordnung, ablage, Clock.systemDefaultZone());
    }

    private static Kunde kunde() {
        Kunde k = new Kunde();
        k.setId(5L);
        k.setName("Max Mustermann");
        k.setKundennummer("K-1");
        k.setOrt("Würzburg");
        return k;
    }

    private static TelefonAnruf anruf(long id, TelefonAnrufArt art) {
        TelefonAnruf a = new TelefonAnruf();
        a.setId(id);
        a.setZeitpunkt(LocalDateTime.of(2026, 9, 29, 11, 55));
        a.setArt(art);
        a.setAnrufbeantworter(art == TelefonAnrufArt.ANRUFBEANTWORTER ? 0 : null);
        a.setNummerRoh("0931 1234567");
        a.setNummerNormalisiert("+499311234567");
        a.setEigeneNummer("2323");
        a.setDauerMinuten(3);
        a.setKunde(kunde());
        a.setZuordnung(TelefonZuordnung.AUTOMATISCH);
        return a;
    }

    private static Sprachnachricht nachricht(long id) {
        Sprachnachricht s = new Sprachnachricht();
        s.setId(id);
        s.setAnrufbeantworter(1);
        s.setZeitpunkt(LocalDateTime.of(2026, 9, 29, 8, 14));
        s.setNummerRoh("0931 1234567");
        s.setDauerSekunden(42);
        s.setKunde(kunde());
        s.setZuordnung(TelefonZuordnung.AUTOMATISCH);
        return s;
    }

    @Test
    @DisplayName("Anruf: dieselben Felder wie in der Liste, inklusive Kontakt und Sprachnachricht")
    void anrufWieInDerListe() {
        TelefonAnruf a = anruf(11L, TelefonAnrufArt.ANRUFBEANTWORTER);
        when(anrufRepository.findById(11L)).thenReturn(Optional.of(a));
        when(nachrichtRepository.findByAnrufId(11L)).thenReturn(List.of(nachricht(31L)));
        when(zuordnung.verzeichnis()).thenReturn(new RufnummernZuordnungService.Verzeichnis());

        TelefonAnrufDto dto = service().anrufEinzeln(11L);

        assertThat(dto.id()).isEqualTo(11L);
        assertThat(dto.art()).isEqualTo("ANRUFBEANTWORTER");
        assertThat(dto.nummer()).isEqualTo("0931 1234567");
        assertThat(dto.dauerMinuten()).isEqualTo(3);
        assertThat(dto.zuordnung()).isEqualTo("AUTOMATISCH");
        assertThat(dto.kontakt().name()).isEqualTo("Max Mustermann");
        assertThat(dto.kontakt().id()).isEqualTo(5L);
        assertThat(dto.sprachnachrichtId()).isEqualTo(31L);
    }

    @Test
    @DisplayName("Anruf ohne Nachricht auf dem AB erscheint wie in der Liste als verpasst")
    void anrufOhneNachrichtVerpasst() {
        when(anrufRepository.findById(12L)).thenReturn(Optional.of(anruf(12L, TelefonAnrufArt.ANRUFBEANTWORTER)));
        when(nachrichtRepository.findByAnrufId(12L)).thenReturn(List.of());
        when(zuordnung.verzeichnis()).thenReturn(new RufnummernZuordnungService.Verzeichnis());

        TelefonAnrufDto dto = service().anrufEinzeln(12L);

        assertThat(dto.art()).isEqualTo("VERPASST");
        assertThat(dto.dauerMinuten()).isZero();
        assertThat(dto.sprachnachrichtId()).isNull();
    }

    @Test
    @DisplayName("Sprachnachricht: dieselben Felder wie in der Liste, inklusive Kontakt")
    void nachrichtWieInDerListe() {
        when(nachrichtRepository.findById(31L)).thenReturn(Optional.of(nachricht(31L)));
        when(zuordnung.verzeichnis()).thenReturn(new RufnummernZuordnungService.Verzeichnis());

        SprachnachrichtDto dto = service().sprachnachrichtEinzeln(31L);

        assertThat(dto.id()).isEqualTo(31L);
        assertThat(dto.anrufbeantworter()).isEqualTo(1);
        assertThat(dto.dauerSekunden()).isEqualTo(42);
        assertThat(dto.neu()).isTrue();
        assertThat(dto.kontakt().name()).isEqualTo("Max Mustermann");
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, -1L, Long.MAX_VALUE, 999L})
    @DisplayName("Unbekannte oder ungültige Anruf-ID: 404 mit Meldung, kein Verzeichnis geladen")
    void unbekannterAnruf(long id) {
        when(anrufRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().anrufEinzeln(id))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(e.getReason()).isEqualTo("Der Anruf wurde nicht gefunden.");
                });
        verifyNoInteractions(zuordnung);
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, -1L, Long.MAX_VALUE, 999L})
    @DisplayName("Unbekannte oder ungültige Nachrichten-ID: 404 mit Meldung, kein Verzeichnis geladen")
    void unbekannteNachricht(long id) {
        when(nachrichtRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().sprachnachrichtEinzeln(id))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(e.getReason()).isEqualTo("Die Nachricht wurde nicht gefunden.");
                });
        verifyNoInteractions(zuordnung);
    }
}
