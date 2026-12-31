package org.example.kalkulationsprogramm.service.beleg;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;

import jakarta.persistence.EntityManager;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Speichert gerade jemand anderes die vorhandene Rechnung, kommt eine verständliche Meldung statt eines Fehlers. */
class DoppelZahlungSperreTest {

    private final LieferantGeschaeftsdokumentRepository geschaeftsdaten = mock(LieferantGeschaeftsdokumentRepository.class);
    private final DoppelZahlung zahlung = new DoppelZahlung(geschaeftsdaten, mock(EntityManager.class));

    @Test
    void wirdGeradeGespeichert_409() {
        when(geschaeftsdaten.sperreZumBereinigen(any())).thenThrow(new PessimisticLockingFailureException("belegt"));

        assertKonflikt();
    }

    @Test
    void inzwischenGeloescht_409() {
        when(geschaeftsdaten.sperreZumBereinigen(any())).thenReturn(List.of());

        assertKonflikt();
    }

    /** Lieferscheine sperrt der Wareneingang selbst, siehe {@code WareneingangSchutz}. */
    @Test
    void lieferschein_ohneSperre() {
        zahlung.sperre(dokument(LieferantDokumentTyp.LIEFERSCHEIN));

        verifyNoInteractions(geschaeftsdaten);
    }

    private void assertKonflikt() {
        assertThatThrownBy(() -> zahlung.sperre(dokument(LieferantDokumentTyp.RECHNUNG)))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(e.getReason()).startsWith("Die Rechnung wird gerade gespeichert.");
                });
    }

    private static LieferantDokument dokument(LieferantDokumentTyp typ) {
        LieferantDokument dokument = new LieferantDokument();
        dokument.setId(5L);
        dokument.setTyp(typ);
        dokument.setGeschaeftsdaten(new LieferantGeschaeftsdokument());
        return dokument;
    }
}
