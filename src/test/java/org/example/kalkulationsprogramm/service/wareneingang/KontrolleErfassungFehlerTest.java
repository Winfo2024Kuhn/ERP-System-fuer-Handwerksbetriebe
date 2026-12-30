package org.example.kalkulationsprogramm.service.wareneingang;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.WareneingangDto.Eingabe;
import org.example.kalkulationsprogramm.repository.LieferungRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.repository.WareneingangKontrolleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Was die Datenbank ablehnt, heißt nur dann „schon kontrolliert“, wenn es wirklich eine Kontrolle gibt. */
class KontrolleErfassungFehlerTest {

    private static final DataIntegrityViolationException ABGELEHNT = new DataIntegrityViolationException("intern");

    private final WareneingangKontrolleRepository kontrollen = mock(WareneingangKontrolleRepository.class);
    private final LieferungRepository lieferungen = mock(LieferungRepository.class);
    private final MitarbeiterRepository mitarbeiter = mock(MitarbeiterRepository.class);
    private final LieferungsPositionen positionen = mock(LieferungsPositionen.class);
    private final MangelReklamation reklamation = mock(MangelReklamation.class);
    private final KontrolleErfassung erfassung = new KontrolleErfassung(mock(WareneingangZugriff.class), kontrollen,
            lieferungen, mitarbeiter, positionen, reklamation,
            new TransactionTemplate(mock(PlatformTransactionManager.class)));
    private final Eingabe eingabe = new Eingabe(UUID.randomUUID(), PositionenStand.von(List.of()), List.of());

    @BeforeEach
    void lieferung() {
        when(lieferungen.sperre(40L)).thenReturn(Optional.of(new LieferantDokument()));
        when(mitarbeiter.findById(7L)).thenReturn(Optional.of(new Mitarbeiter()));
        when(positionen.vergleiche(40L)).thenReturn(new LieferungsPositionen.Vergleich(null, List.of()));
        when(reklamation.legeAn(any())).thenReturn(Optional.empty());
        when(kontrollen.saveAndFlush(any())).thenThrow(ABGELEHNT);
    }

    @Test
    void ohneKontrolleBleibtDerFehlerSichtbar() {
        assertThatThrownBy(() -> erfassung.speichere(7L, 40L, eingabe)).isSameAs(ABGELEHNT);
    }

    @Test
    void mitKontrolleHeisstEsSchonKontrolliert() {
        doAnswer(a -> {
            when(kontrollen.existsByLieferscheinId(40L)).thenReturn(true);
            throw ABGELEHNT;
        }).when(kontrollen).saveAndFlush(any());
        assertThatThrownBy(() -> erfassung.speichere(7L, 40L, eingabe)).isInstanceOfSatisfying(WareneingangKonflikt.class,
                e -> org.assertj.core.api.Assertions.assertThat(e.code())
                        .isEqualTo(WareneingangKonflikt.Code.SCHON_KONTROLLIERT));
    }
}
