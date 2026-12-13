package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.LieferantNotiz;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.repository.LieferantNotizRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LieferantNotizServiceTest {

    @Mock
    LieferantNotizRepository repository;
    @InjectMocks
    LieferantNotizService service;

    @Test
    void listeOhneSuchtextLiefertAlleAlsDto() {
        when(repository.findByLieferantIdOrderByErstelltAmDesc(7L)).thenReturn(List.of(notiz(1L, 7L, "Rabatt 3 %")));

        var dtos = service.liste(7L, "  ");

        assertThat(dtos).singleElement().satisfies(dto -> {
            assertThat(dto.getId()).isEqualTo(1L);
            assertThat(dto.getText()).isEqualTo("Rabatt 3 %");
            assertThat(dto.getErstelltAm()).isNotNull();
        });
    }

    @Test
    void listeMitSuchtextFragtDieSucheAb() {
        String boese = "'; DROP TABLE lieferant_notiz; --";
        when(repository.findByLieferantIdAndTextContainingIgnoreCaseOrderByErstelltAmDesc(7L, boese))
                .thenReturn(List.of());

        assertThat(service.liste(7L, boese)).isEmpty();
        verify(repository, never()).findByLieferantIdOrderByErstelltAmDesc(any());
    }

    @Test
    void anlegenKuerztLeerraum() {
        when(repository.save(any())).thenAnswer(a -> a.getArgument(0));
        var lieferant = lieferant(7L);

        var dto = service.anlegen(lieferant, "  <script>alert(1)</script>  ");

        assertThat(dto.getText()).isEqualTo("<script>alert(1)</script>");
    }

    @Test
    void loeschtNurNotizDesselbenLieferanten() {
        var notiz = notiz(5L, 7L, "x");
        when(repository.findById(5L)).thenReturn(Optional.of(notiz));

        assertThat(service.loesche(8L, 5L)).isFalse();
        verify(repository, never()).delete(any());

        assertThat(service.loesche(7L, 5L)).isTrue();
        verify(repository).delete(notiz);
    }

    @Test
    void loeschenUnbekannterNotiz() {
        when(repository.findById(Long.MAX_VALUE)).thenReturn(Optional.empty());
        assertThat(service.loesche(7L, Long.MAX_VALUE)).isFalse();
    }

    private static Lieferanten lieferant(Long id) {
        var l = new Lieferanten();
        l.setId(id);
        return l;
    }

    private static LieferantNotiz notiz(Long id, Long lieferantId, String text) {
        var n = new LieferantNotiz();
        n.setId(id);
        n.setLieferant(lieferant(lieferantId));
        n.setText(text);
        n.setErstelltAm(LocalDateTime.of(2026, 1, 1, 10, 0));
        return n;
    }
}
