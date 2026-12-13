package org.example.kalkulationsprogramm.service.einordnung;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.concurrent.Executor;

import org.example.kalkulationsprogramm.service.einordnung.SpamKiUrteil.KiKategorie;
import org.example.kalkulationsprogramm.service.ki.KiDienst;
import org.example.kalkulationsprogramm.service.ki.KiFunktion;
import org.example.kalkulationsprogramm.service.ki.KiTagesgrenze;
import org.junit.jupiter.api.Test;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.dao.PessimisticLockingFailureException;

/** Ablauf der KI-Nachprüfung: nur wenn eingeschaltet, nur unter der Tagesgrenze, Fehler bleiben Verdacht. */
class SpamKiNachpruefungTest {

    private static final Long ID = 42L;
    private static final SpamKiPruefung.Daten DATEN =
            new SpamKiPruefung.Daten("Max Mustermann", "max@example.com", "Betreff", "Text");
    private static final SpamKiUrteil SPAM = new SpamKiUrteil(KiKategorie.SPAM, true);

    private final KiDienst kiDienst = mock(KiDienst.class);
    private final KiTagesgrenze tagesgrenze = mock(KiTagesgrenze.class);
    private final SpamKiPruefung pruefung = mock(SpamKiPruefung.class);
    private final EinordnungService einordnung = mock(EinordnungService.class);
    private final Executor sofort = Runnable::run;

    private SpamKiNachpruefung nachpruefung(Executor executor) {
        return new SpamKiNachpruefung(kiDienst, tagesgrenze, pruefung, einordnung, executor);
    }

    private void bereit() {
        when(kiDienst.verfuegbar(KiFunktion.SPAM_PRUEFUNG)).thenReturn(true);
        when(einordnung.datenFuerKiPruefung(ID)).thenReturn(Optional.of(DATEN));
        when(tagesgrenze.reserviere(KiFunktion.SPAM_PRUEFUNG)).thenReturn(true);
    }

    @Test
    void sicheresUrteilWirdUebernommen() {
        bereit();
        when(pruefung.pruefe(DATEN)).thenReturn(Optional.of(SPAM));

        nachpruefung(sofort).beiAnfrage(new SpamKiPruefungAngefragt(ID));

        verify(einordnung).uebernimmKiUrteil(ID, SPAM);
    }

    @Test
    void ausgeschalteteKiFragtNichtsUndZaehltNicht() {
        when(kiDienst.verfuegbar(KiFunktion.SPAM_PRUEFUNG)).thenReturn(false);

        nachpruefung(sofort).beiAnfrage(new SpamKiPruefungAngefragt(ID));

        verifyNoInteractions(tagesgrenze, pruefung);
        verify(einordnung, never()).uebernimmKiUrteil(anyLong(), any());
    }

    @Test
    void mailWartetNichtMehrKeinAufruf() {
        when(kiDienst.verfuegbar(KiFunktion.SPAM_PRUEFUNG)).thenReturn(true);
        when(einordnung.datenFuerKiPruefung(ID)).thenReturn(Optional.empty());

        nachpruefung(sofort).beiAnfrage(new SpamKiPruefungAngefragt(ID));

        verifyNoInteractions(tagesgrenze, pruefung);
    }

    @Test
    void tagesgrenzeErreichtBleibtVerdacht() {
        bereit();
        when(tagesgrenze.reserviere(KiFunktion.SPAM_PRUEFUNG)).thenReturn(false);

        nachpruefung(sofort).beiAnfrage(new SpamKiPruefungAngefragt(ID));

        verifyNoInteractions(pruefung);
        verify(einordnung, never()).uebernimmKiUrteil(anyLong(), any());
    }

    @Test
    void ohneUrteilBleibtVerdacht() {
        bereit();
        when(pruefung.pruefe(DATEN)).thenReturn(Optional.empty());

        nachpruefung(sofort).beiAnfrage(new SpamKiPruefungAngefragt(ID));

        verify(einordnung, never()).uebernimmKiUrteil(anyLong(), any());
    }

    @Test
    void gesperrteMailWirftNichts() {
        bereit();
        when(pruefung.pruefe(DATEN)).thenReturn(Optional.of(SPAM));
        doThrow(new PessimisticLockingFailureException("gesperrt")).when(einordnung).uebernimmKiUrteil(ID, SPAM);

        assertThatCode(() -> nachpruefung(sofort).beiAnfrage(new SpamKiPruefungAngefragt(ID)))
                .doesNotThrowAnyException();
    }

    @Test
    void volleWarteschlangeBremstDenImportNicht() {
        Executor voll = aufgabe -> {
            throw new TaskRejectedException("voll");
        };

        assertThatCode(() -> nachpruefung(voll).beiAnfrage(new SpamKiPruefungAngefragt(ID)))
                .doesNotThrowAnyException();
        verifyNoInteractions(kiDienst, pruefung);
    }

    @Test
    void ohneIdNichts() {
        nachpruefung(sofort).beiAnfrage(new SpamKiPruefungAngefragt(null));
        verifyNoInteractions(kiDienst, einordnung);
    }
}
