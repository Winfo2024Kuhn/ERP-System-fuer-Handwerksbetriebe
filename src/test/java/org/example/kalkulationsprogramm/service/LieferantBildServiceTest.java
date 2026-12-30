package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.config.MobilePrincipal;
import org.example.kalkulationsprogramm.domain.LieferantBild;
import org.example.kalkulationsprogramm.domain.LieferantReklamation;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.repository.LieferantBildRepository;
import org.example.kalkulationsprogramm.repository.WareneingangFotoRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class LieferantBildServiceTest {

    @Mock
    LieferantBildRepository repository;
    @Mock
    LieferantDateiablage dateiablage;
    @Mock
    WareneingangFotoRepository wareneingangFotos;
    @InjectMocks
    LieferantBildService service;

    @AfterEach
    void abmelden() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void listeKodiertDenDateinamenInDerUrl() {
        var bild = bild(5L, lieferant(7L), "abc_Foto #1?.jpg");
        bild.setHochgeladenVon(mitarbeiter());
        when(repository.findByLieferantIdOrderByErstelltAmDesc(7L)).thenReturn(List.of(bild));

        var dto = service.liste(7L).get(0);

        assertThat(dto.url).isEqualTo("/api/lieferanten/bilder/file/abc_Foto%20%231%3F.jpg");
        assertThat(dto.vorschauUrl).isEqualTo(dto.url + "/vorschau");
        assertThat(dto.mitarbeiterNachname).isEqualTo("Mustermann");
    }

    @Test
    void pcSiehtJedesBild() {
        var bild = bild(5L, lieferant(7L), "a.jpg");
        when(repository.findByGespeicherterDateiname("a.jpg")).thenReturn(Optional.of(bild));

        assertThat(service.sichtbaresBild("a.jpg")).contains(bild);
    }

    @Test
    void handySiehtNurReklamationsfotosDesselbenLieferanten() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(new MobilePrincipal(7L), null, List.of()));
        var lieferant = lieferant(7L);
        var ohneReklamation = bild(1L, lieferant, "intern.jpg");
        var fremdeReklamation = bild(2L, lieferant, "fremd.jpg");
        fremdeReklamation.setReklamation(reklamation(lieferant(8L)));
        var reklamationsfoto = bild(3L, lieferant, "reklamation.jpg");
        reklamationsfoto.setReklamation(reklamation(lieferant));
        when(repository.findByGespeicherterDateiname("intern.jpg")).thenReturn(Optional.of(ohneReklamation));
        when(repository.findByGespeicherterDateiname("fremd.jpg")).thenReturn(Optional.of(fremdeReklamation));
        when(repository.findByGespeicherterDateiname("reklamation.jpg")).thenReturn(Optional.of(reklamationsfoto));

        assertThat(service.sichtbaresBild("intern.jpg")).isEmpty();
        assertThat(service.sichtbaresBild("fremd.jpg")).isEmpty();
        assertThat(service.sichtbaresBild("reklamation.jpg")).contains(reklamationsfoto);
    }

    @Test
    void hochladenSpeichertBildMitMitarbeiter() throws Exception {
        var datei = new MockMultipartFile("datei", "Kratzer.jpg", "image/jpeg", new byte[] { 1 });
        when(dateiablage.speichereBild(7L, datei))
                .thenReturn(new LieferantDateiablage.GespeicherteDatei("Kratzer.jpg", "uuid_Kratzer.jpg", Path.of("x")));
        when(repository.save(any())).thenAnswer(a -> a.getArgument(0));

        var dto = service.hochladen(lieferant(7L), datei, "Delle", mitarbeiter());

        assertThat(dto.originalDateiname).isEqualTo("Kratzer.jpg");
        assertThat(dto.beschreibung).isEqualTo("Delle");
        assertThat(dto.mitarbeiterVorname).isEqualTo("Max");
        assertThat(dto.erstelltAm).isNotNull();
    }

    @Test
    void loeschtNurBildDesselbenLieferanten() {
        var bild = bild(5L, lieferant(7L), "a.jpg");
        when(repository.findById(5L)).thenReturn(Optional.of(bild));
        when(repository.findById(6L)).thenReturn(Optional.empty());

        assertThat(service.loesche(8L, 5L)).isFalse();
        assertThat(service.loesche(7L, 6L)).isFalse();
        verify(dateiablage, never()).loescheBild(any());

        assertThat(service.loesche(7L, 5L)).isTrue();
        verify(dateiablage).loescheBild(bild);
        verify(repository).delete(bild);
    }

    @Test
    void bildEinerWareneingangskontrolleBleibt() {
        when(repository.findById(5L)).thenReturn(Optional.of(bild(5L, lieferant(7L), "a.jpg")));
        when(wareneingangFotos.existsByBild_Id(5L)).thenReturn(true);

        assertThatThrownBy(() -> service.loesche(7L, 5L)).isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));

        verify(dateiablage, never()).loescheBild(any());
        verify(repository, never()).delete(any());
        assertThat(service.loesche(8L, 5L)).as("fremder Lieferant erfährt nichts").isFalse();
    }

    private static Lieferanten lieferant(Long id) {
        var l = new Lieferanten();
        l.setId(id);
        return l;
    }

    private static LieferantReklamation reklamation(Lieferanten lieferant) {
        var r = new LieferantReklamation();
        r.setLieferant(lieferant);
        return r;
    }

    private static Mitarbeiter mitarbeiter() {
        var m = new Mitarbeiter();
        m.setVorname("Max");
        m.setNachname("Mustermann");
        return m;
    }

    private static LieferantBild bild(Long id, Lieferanten lieferant, String name) {
        var b = new LieferantBild();
        b.setId(id);
        b.setLieferant(lieferant);
        b.setGespeicherterDateiname(name);
        b.setOriginalDateiname(name);
        return b;
    }
}
