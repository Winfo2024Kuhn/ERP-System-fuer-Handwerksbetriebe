package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.EmailZuordnungTyp;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.repository.AnfrageDokumentRepository;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.repository.KundeRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.example.kalkulationsprogramm.service.AnfrageLoeschService.LoeschGrund;
import org.example.kalkulationsprogramm.service.AnfrageLoeschService.LoeschResult;
import org.example.kalkulationsprogramm.service.terminkalender.AnfrageKalenderBereinigung;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

class AnfrageLoeschServiceTest {

    private final AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
    private final KundeRepository kundeRepository = mock(KundeRepository.class);
    private final EmailRepository emailRepository = mock(EmailRepository.class);
    private final AnfrageKalenderBereinigung kalenderBereinigung = mock(AnfrageKalenderBereinigung.class);
    private final PlatformTransactionManager transaktionen = mock(PlatformTransactionManager.class);

    private final AnfrageLoeschService service = new AnfrageLoeschService(anfrageRepository,
            mock(DateiSpeicherService.class), mock(AnfrageDokumentRepository.class), kundeRepository,
            emailRepository, mock(ProjektRepository.class), mock(AusgangsGeschaeftsDokumentRepository.class),
            null, new TransactionTemplate(transaktionen), kalenderBereinigung);

    private Anfrage anfrageMitKunde() {
        Kunde kunde = new Kunde();
        kunde.setId(7L);
        kunde.setName("Max Mustermann");
        Anfrage anfrage = new Anfrage();
        anfrage.setId(42L);
        anfrage.setKunde(kunde);
        when(anfrageRepository.findById(42L)).thenReturn(Optional.of(anfrage));
        when(kundeRepository.findById(7L)).thenReturn(Optional.of(kunde));
        return anfrage;
    }

    /**
     * Ein Kunde, der noch an anderen Daten haengt (Lieferantenrechnung, Kalender
     * ...), darf das Loeschen der Anfrage nicht mitreissen: Anfrage in einer
     * Transaktion (committet), Kunde in einer zweiten (zurueckgerollt).
     */
    @Test
    void loeschenMitKunde_kundeNochVerwendet_anfrageTrotzdemGeloescht() {
        Anfrage anfrage = anfrageMitKunde();
        doThrow(new DataIntegrityViolationException("fk_kunde")).when(kundeRepository).flush();

        LoeschResult ergebnis = service.loescheMitPruefung(42L, true);

        assertThat(ergebnis.ok()).isTrue();
        assertThat(ergebnis.kundeMitgeloescht()).isFalse();
        verify(anfrageRepository).delete(anfrage);
        verify(transaktionen, times(2)).getTransaction(any());
        verify(transaktionen, times(1)).commit(any());
        verify(transaktionen, times(1)).rollback(any());
    }

    @Test
    void loeschenMitKunde_kundeVerwaist_wirdMitgeloescht() {
        Anfrage anfrage = anfrageMitKunde();

        LoeschResult ergebnis = service.loescheMitPruefung(42L, true);

        assertThat(ergebnis.ok()).isTrue();
        assertThat(ergebnis.kundeMitgeloescht()).isTrue();
        assertThat(ergebnis.hinweis()).isEqualTo("Anfrage und verwaister Kunde gelöscht.");
        verify(kalenderBereinigung).vorDemLoeschen(42L);
        verify(kundeRepository).delete(anfrage.getKunde());
    }

    @Test
    void loeschenOhneKundenWunsch_kundeBleibt() {
        anfrageMitKunde();

        LoeschResult ergebnis = service.loescheMitPruefung(42L, false);

        assertThat(ergebnis.ok()).isTrue();
        assertThat(ergebnis.kundeMitgeloescht()).isFalse();
        verify(kundeRepository, never()).delete(any(Kunde.class));
    }

    @Test
    void unbekannteAnfrage_nichtGefunden() {
        when(anfrageRepository.findById(99L)).thenReturn(Optional.empty());

        LoeschResult ergebnis = service.loescheMitPruefung(99L, true);

        assertThat(ergebnis.grund()).isEqualTo(LoeschGrund.NICHT_GEFUNDEN);
        assertThat(ergebnis.ok()).isFalse();
        verify(anfrageRepository, never()).delete(any(Anfrage.class));
        verify(kalenderBereinigung, never()).vorDemLoeschen(any());
    }

    /**
     * Rückmelde-Termine verschwinden nur zusammen mit der Anfrage: Die Kalender-Bereinigung läuft in
     * derselben Transaktion wie das Löschen der Anfrage (erst Transaktion öffnen, dann Termine, dann Anfrage,
     * dann ein Commit) und tritt ihr bei, statt eine eigene zu öffnen.
     */
    @Test
    void kalenderBereinigungLaeuftInDerTransaktionDerAnfrage() throws NoSuchMethodException {
        Anfrage anfrage = anfrageMitKunde();

        service.loescheMitPruefung(42L, false);

        InOrder reihenfolge = inOrder(transaktionen, kalenderBereinigung, anfrageRepository);
        reihenfolge.verify(transaktionen).getTransaction(any());
        reihenfolge.verify(kalenderBereinigung).vorDemLoeschen(42L);
        reihenfolge.verify(anfrageRepository).delete(anfrage);
        reihenfolge.verify(transaktionen).commit(any());
        verify(transaktionen, times(1)).getTransaction(any());

        Transactional tx = AnfrageKalenderBereinigung.class.getMethod("vorDemLoeschen", Long.class)
                .getAnnotation(Transactional.class);
        assertThat(tx).isNotNull();
        assertThat(tx.propagation()).isEqualTo(Propagation.REQUIRED);
    }

    private static Email anfrageMail(Anfrage anfrage, boolean automatisch) {
        Email mail = new Email();
        mail.assignToAnfrage(anfrage);
        mail.setDirection(EmailDirection.OUT);
        mail.setAutomatischeBestaetigung(automatisch);
        return mail;
    }

    /** Webseiten-Anfrage mit nur der automatischen Eingangsbestätigung lässt sich löschen (Issue #272). */
    @Test
    void loeschen_nurAutomatischeBestaetigung_anfrageGeloeschtMailBleibtOhneZuordnung() {
        Anfrage anfrage = anfrageMitKunde();
        Email bestaetigung = anfrageMail(anfrage, true);
        when(emailRepository.findByAnfrageOrderBySentAtDesc(anfrage)).thenReturn(List.of(bestaetigung));

        LoeschResult ergebnis = service.loescheMitPruefung(42L, false);

        assertThat(ergebnis.ok()).isTrue();
        verify(anfrageRepository).delete(anfrage);
        verify(emailRepository).save(bestaetigung);
        assertThat(bestaetigung.getAnfrage()).isNull();
        assertThat(bestaetigung.getZuordnungTyp()).isEqualTo(EmailZuordnungTyp.KEINE);
    }

    /** Echte Korrespondenz sperrt das Löschen weiterhin – auch neben der Bestätigung. */
    @Test
    void loeschen_echteMailNebenBestaetigung_bleibtGesperrt() {
        Anfrage anfrage = anfrageMitKunde();
        Email bestaetigung = anfrageMail(anfrage, true);
        when(emailRepository.findByAnfrageOrderBySentAtDesc(anfrage))
                .thenReturn(List.of(anfrageMail(anfrage, false), bestaetigung));

        LoeschResult ergebnis = service.loescheMitPruefung(42L, false);

        assertThat(ergebnis.ok()).isFalse();
        assertThat(ergebnis.grund()).isEqualTo(LoeschGrund.EMAIL_VORHANDEN);
        verify(anfrageRepository, never()).delete(any(Anfrage.class));
        verify(kalenderBereinigung, never()).vorDemLoeschen(any());
        assertThat(bestaetigung.getAnfrage()).isSameAs(anfrage);
    }
}
