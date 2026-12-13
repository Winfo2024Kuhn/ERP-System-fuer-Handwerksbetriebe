package org.example.kalkulationsprogramm.service.einordnung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.List;

import org.example.kalkulationsprogramm.event.EmailAddressChangedEvent;
import org.example.kalkulationsprogramm.event.EmailAddressChangedEvent.EntityType;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionOperations;

/** Neuer Kontakt holt automatischen Spam seiner Adressen zurück in den Posteingang. */
@ExtendWith(MockitoExtension.class)
class KontaktSchutzTest {

    private static final String MAX = "max@mustermann.example";

    @Mock private EinordnungService kern;
    @Mock private EmailRepository emails;

    private KontaktSchutz schutz() {
        return new KontaktSchutz(kern, emails, TransactionOperations.withoutTransaction());
    }

    private void kandidaten(String adresse, List<Long> ids) {
        given(emails.findIdsAutomatischerSpamVon(eq(adresse), eq(0L), any())).willReturn(ids);
        if (!ids.isEmpty()) {
            given(emails.findIdsAutomatischerSpamVon(eq(adresse), eq(ids.get(ids.size() - 1)), any()))
                    .willReturn(List.of());
        }
    }

    @ParameterizedTest
    @EnumSource(value = EntityType.class, names = { "KUNDE", "LIEFERANT", "STEUERBERATER", "ANSPRECHPARTNER" })
    void jedeNeueAdresseEinesKontaktsWirdGeschuetzt(EntityType typ) {
        kandidaten(MAX, List.of(3L));
        kandidaten("buero@mustermann.example", List.of(9L));

        schutz().kontaktAdressenGeaendert(EmailAddressChangedEvent.forAddressChange(typ, 7L,
                List.of(MAX, "Buero@Mustermann.example"), List.of(MAX, "buero@mustermann.example")));

        verify(kern).schuetzeAlsBekanntenKontakt(List.of(3L));
        verify(kern).schuetzeAlsBekanntenKontakt(List.of(9L));
    }

    @ParameterizedTest
    @EnumSource(value = EntityType.class, names = { "ANFRAGE", "PROJEKT", "ANGEBOT" })
    void anfragenProjekteUndAngeboteSindKeineKontakte(EntityType typ) {
        schutz().kontaktAdressenGeaendert(EmailAddressChangedEvent.forNewEntity(typ, 7L, List.of(MAX)));

        verifyNoInteractions(kern, emails);
    }

    @Test
    void ohneNeueAdressenNichts() {
        schutz().kontaktAdressenGeaendert(EmailAddressChangedEvent.forAddressChange(EntityType.KUNDE, 7L,
                List.of(), List.of(MAX)));
        schutz().kontaktAdressenGeaendert(EmailAddressChangedEvent.forAddressChange(EntityType.KUNDE, 7L,
                null, List.of(MAX)));

        verifyNoInteractions(kern, emails);
    }

    @Test
    void doppelteAdressenNurEinmal() {
        kandidaten(MAX, List.of(3L));

        schutz().kontaktAdressenGeaendert(EmailAddressChangedEvent.forNewEntity(EntityType.LIEFERANT, 7L,
                List.of(MAX, " MAX@mustermann.example")));

        verify(kern).schuetzeAlsBekanntenKontakt(List.of(3L));
    }

    @Test
    void arbeitetSeitenweiseNachId() {
        given(emails.findIdsAutomatischerSpamVon(eq(MAX), anyLong(), any()))
                .willReturn(List.of(40L, 41L), List.of(42L), List.of());

        assertThat(schutz().schuetzeAdresse(MAX)).isZero();

        verify(kern).schuetzeAlsBekanntenKontakt(List.of(40L, 41L));
        verify(kern).schuetzeAlsBekanntenKontakt(List.of(42L));
        verify(emails).findIdsAutomatischerSpamVon(MAX, 41L, PageRequest.of(0, KontaktSchutz.SEITE));
        verify(emails).findIdsAutomatischerSpamVon(MAX, 42L, PageRequest.of(0, KontaktSchutz.SEITE));
    }

    /** Hält jemand eine Mail länger gesperrt, wird nur diese übersprungen – der Rest wird geschützt. */
    @Test
    void gesperrteMailWirdUebersprungenDerRestBearbeitet() {
        kandidaten(MAX, List.of(3L, 4L, 5L));
        given(kern.schuetzeAlsBekanntenKontakt(List.of(3L, 4L, 5L)))
                .willThrow(new PessimisticLockingFailureException("Sperre"));
        given(kern.schuetzeAlsBekanntenKontakt(List.of(3L))).willReturn(1);
        given(kern.schuetzeAlsBekanntenKontakt(List.of(4L)))
                .willThrow(new PessimisticLockingFailureException("Sperre"));
        given(kern.schuetzeAlsBekanntenKontakt(List.of(5L))).willReturn(1);

        assertThat(schutz().schuetzeAdresse(MAX)).isEqualTo(2);
    }

    @Test
    void fehlerBeiEinerAdresseStopptDieAnderenNichtUndDringtNichtNachAussen() {
        given(emails.findIdsAutomatischerSpamVon(eq("kaputt@mustermann.example"), anyLong(), any()))
                .willThrow(new IllegalStateException("DB weg"));
        kandidaten(MAX, List.of(3L));

        schutz().kontaktAdressenGeaendert(EmailAddressChangedEvent.forNewEntity(EntityType.KUNDE, 7L,
                List.of("kaputt@mustermann.example", MAX)));

        verify(kern).schuetzeAlsBekanntenKontakt(List.of(3L));
    }

    /**
     * Nach dem Commit des Kontakts, auch ohne laufende Transaktion, und vor dem asynchronen
     * Backfill: Speichern des Kontakts scheitert nie am Schutz.
     */
    @Test
    void laeuftNachDemCommitAuchOhneTransaktion() throws NoSuchMethodException {
        var methode = KontaktSchutz.class.getMethod("kontaktAdressenGeaendert", EmailAddressChangedEvent.class);

        TransactionalEventListener listener = methode.getAnnotation(TransactionalEventListener.class);
        assertThat(listener.phase()).isEqualTo(TransactionPhase.AFTER_COMMIT);
        assertThat(listener.fallbackExecution()).isTrue();
        assertThat(methode.getAnnotation(Order.class).value()).isEqualTo(Ordered.HIGHEST_PRECEDENCE);
        verify(kern, never()).schuetzeAlsBekanntenKontakt(any());
    }
}
