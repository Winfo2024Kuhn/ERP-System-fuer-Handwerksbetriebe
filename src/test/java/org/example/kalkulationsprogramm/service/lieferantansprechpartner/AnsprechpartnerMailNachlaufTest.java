package org.example.kalkulationsprogramm.service.lieferantansprechpartner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.repository.KiTagesverbrauchRepository;
import org.example.kalkulationsprogramm.repository.LieferantAnsprechpartnerAdresse;
import org.example.kalkulationsprogramm.repository.LieferantAnsprechpartnerRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.service.LieferantEmailResolver;
import org.example.kalkulationsprogramm.service.LieferantMailRueckwirkung;
import org.example.kalkulationsprogramm.service.LieferantMailRueckwirkung.Budget;
import org.example.kalkulationsprogramm.service.LieferantMailRueckwirkung.Lauf;
import org.example.kalkulationsprogramm.service.SystemSettingsService;
import org.example.kalkulationsprogramm.service.lieferantansprechpartner.AnsprechpartnerMailNachlauf.Ergebnis;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Einmaliger Nachlauf für bestehende Ansprechpartner. Alle Daten sind Dummy-Daten. */
@ExtendWith(MockitoExtension.class)
class AnsprechpartnerMailNachlaufTest {

    @Mock LieferantEmailResolver resolver;
    @Mock LieferantAnsprechpartnerRepository ansprechpartner;
    @Mock LieferantenRepository lieferanten;
    @Mock LieferantMailRueckwirkung rueckwirkung;
    @Mock SystemSettingsService einstellungen;
    @Mock KiTagesverbrauchRepository verbrauch;
    AnsprechpartnerMailNachlauf nachlauf;
    final Map<String, String> gespeichert = new HashMap<>();

    private final LocalDate heute = LocalDate.of(2026, 12, 14);

    @BeforeEach
    void setUp() {
        Clock uhr = Clock.fixed(Instant.parse("2026-12-14T10:00:00Z"), ZoneId.of("Europe/Berlin"));
        nachlauf = new AnsprechpartnerMailNachlauf(resolver, ansprechpartner, lieferanten, rueckwirkung,
                einstellungen, verbrauch, uhr);
        lenient().when(einstellungen.get(anyString(), any()))
                .thenAnswer(a -> gespeichert.getOrDefault(a.getArgument(0), a.getArgument(1)));
        lenient().doAnswer(a -> gespeichert.put(a.getArgument(0), a.getArgument(1)))
                .when(einstellungen).save(anyString(), anyString(), anyString());
    }

    private Lieferanten lieferant(long id) {
        Lieferanten l = new Lieferanten();
        l.setId(id);
        lenient().when(lieferanten.findById(id)).thenReturn(Optional.of(l));
        return l;
    }

    private void mitAnsprechpartnern(LieferantAnsprechpartnerAdresse... personen) {
        when(ansprechpartner.findeAlleAdressen()).thenReturn(List.of(personen));
    }

    private static LieferantAnsprechpartnerAdresse person(long lieferantId, String adresse) {
        return new LieferantAnsprechpartnerAdresse(lieferantId, adresse, "Innendienst");
    }

    private void offeneAnhaengeOhneGrenze() {
        lenient().when(rueckwirkung.liesOffeneAnhaengeEin(anyLong(), any(), anyLong(), any())).thenReturn(Lauf.LEER);
    }

    @Test
    @DisplayName("Läuft einmal: neu laden, zuordnen (ohne Einlesen), offene Anhänge einlesen, Fortschritt und Merker setzen")
    void laeuftEinmalUndSetztMerker() {
        Lieferanten musterstahl = lieferant(7L);
        mitAnsprechpartnern(person(7L, "max@musterstahl-handel.example"));
        when(rueckwirkung.ordneAdresseZu(musterstahl, "max@musterstahl-handel.example", false))
                .thenReturn(new Lauf(2, 0, 0, false));
        offeneAnhaengeOhneGrenze();

        assertThat(nachlauf.nachholenFallsNoetig()).isEqualTo(Ergebnis.ERLEDIGT);

        InOrder reihenfolge = inOrder(resolver, rueckwirkung, einstellungen);
        reihenfolge.verify(resolver).refresh();
        reihenfolge.verify(rueckwirkung).ordneAdresseZu(musterstahl, "max@musterstahl-handel.example", false);
        reihenfolge.verify(rueckwirkung).liesOffeneAnhaengeEin(eq(7L), any(), eq(0L), any());
        reihenfolge.verify(einstellungen).save(eq(AnsprechpartnerMailNachlauf.FORTSCHRITT), eq("7"), anyString());
        reihenfolge.verify(einstellungen).save(eq(AnsprechpartnerMailNachlauf.EINSTELLUNG),
                eq(String.valueOf(AnsprechpartnerMailNachlauf.VERSION)), anyString());
    }

    @Test
    @DisplayName("Schon erledigt: nichts wird geladen oder zugeordnet")
    void schonErledigt() {
        gespeichert.put(AnsprechpartnerMailNachlauf.EINSTELLUNG, String.valueOf(AnsprechpartnerMailNachlauf.VERSION));

        assertThat(nachlauf.nachholenFallsNoetig()).isEqualTo(Ergebnis.SCHON_ERLEDIGT);

        verifyNoInteractions(resolver, ansprechpartner, rueckwirkung, verbrauch);
    }

    @Test
    @DisplayName("Fortschritt: Lieferanten nach ID; nach einem Abbruch geht es beim nächsten unfertigen weiter")
    void machtBeimNaechstenLieferantenWeiter() {
        Lieferanten erster = lieferant(3L);
        Lieferanten zweiter = lieferant(7L);
        mitAnsprechpartnern(person(7L, "max@musterstahl-handel.example"), person(3L, "erika@muster-handel.example"));
        when(rueckwirkung.ordneAdresseZu(erster, "erika@muster-handel.example", false)).thenReturn(Lauf.LEER);
        when(rueckwirkung.ordneAdresseZu(zweiter, "max@musterstahl-handel.example", false))
                .thenThrow(new IllegalStateException("DB weg"))
                .thenReturn(Lauf.LEER);
        offeneAnhaengeOhneGrenze();

        assertThat(nachlauf.nachholenFallsNoetig()).isEqualTo(Ergebnis.FEHLER);
        assertThat(gespeichert).containsEntry(AnsprechpartnerMailNachlauf.FORTSCHRITT, "3")
                .doesNotContainKey(AnsprechpartnerMailNachlauf.EINSTELLUNG);

        assertThat(nachlauf.nachholenFallsNoetig()).isEqualTo(Ergebnis.ERLEDIGT);
        verify(rueckwirkung).ordneAdresseZu(erster, "erika@muster-handel.example", false); // nur im ersten Lauf
        assertThat(gespeichert).containsEntry(AnsprechpartnerMailNachlauf.FORTSCHRITT, "7");
    }

    @Test
    @DisplayName("Tagesgrenze mitten im Lieferanten: kein Fortschritt für ihn, die versuchte Mail wird gemerkt, nächster Lauf macht dort weiter")
    void tagesgrenzeMittenImLieferanten() {
        Lieferanten musterstahl = lieferant(7L);
        mitAnsprechpartnern(person(7L, "max@musterstahl-handel.example"));
        when(rueckwirkung.ordneAdresseZu(musterstahl, "max@musterstahl-handel.example", false)).thenReturn(Lauf.LEER);
        when(rueckwirkung.liesOffeneAnhaengeEin(eq(7L), any(), eq(0L), any())).thenAnswer(a -> {
            a.<java.util.function.LongConsumer>getArgument(3).accept(41L);
            return new Lauf(0, 1, 0, true);
        });
        when(rueckwirkung.liesOffeneAnhaengeEin(eq(7L), any(), eq(41L), any())).thenReturn(Lauf.LEER);

        assertThat(nachlauf.nachholenFallsNoetig()).isEqualTo(Ergebnis.TAGESGRENZE);
        assertThat(gespeichert).doesNotContainKey(AnsprechpartnerMailNachlauf.FORTSCHRITT)
                .doesNotContainKey(AnsprechpartnerMailNachlauf.EINSTELLUNG)
                .containsEntry(AnsprechpartnerMailNachlauf.FORTSCHRITT_MAIL, "7:41");

        assertThat(nachlauf.nachholenFallsNoetig()).isEqualTo(Ergebnis.ERLEDIGT);
        verify(rueckwirkung).liesOffeneAnhaengeEin(eq(7L), any(), eq(41L), any());
    }

    @Test
    @DisplayName("Budget zählt im KI-Tageszähler des Nachlaufs, höchstens MAILS_JE_TAG am Tag")
    void budgetNutztTageszaehler() {
        Lieferanten musterstahl = lieferant(7L);
        mitAnsprechpartnern(person(7L, "max@musterstahl-handel.example"));
        when(rueckwirkung.ordneAdresseZu(musterstahl, "max@musterstahl-handel.example", false)).thenReturn(Lauf.LEER);
        ArgumentCaptor<Budget> budget = ArgumentCaptor.forClass(Budget.class);
        when(rueckwirkung.liesOffeneAnhaengeEin(eq(7L), budget.capture(), anyLong(), any())).thenReturn(Lauf.LEER);
        nachlauf.nachholenFallsNoetig();
        when(verbrauch.reserviere(AnsprechpartnerMailNachlauf.ZAEHLER, heute,
                AnsprechpartnerMailNachlauf.MAILS_JE_TAG)).thenReturn(true, false);

        assertThat(budget.getValue().nimm()).isTrue();
        assertThat(budget.getValue().nimm()).isFalse();
    }

    @Test
    @DisplayName("Ohne Ansprechpartner mit E-Mail: nichts zuordnen, Merker trotzdem setzen")
    void ohneAnsprechpartnerNichts() {
        when(ansprechpartner.findeAlleAdressen()).thenReturn(List.of());

        assertThat(nachlauf.nachholenFallsNoetig()).isEqualTo(Ergebnis.ERLEDIGT);

        verifyNoInteractions(rueckwirkung, lieferanten);
        assertThat(gespeichert).containsKey(AnsprechpartnerMailNachlauf.EINSTELLUNG);
    }

    @Test
    @DisplayName("Läuft schon: ein zweiter Aufruf währenddessen kehrt sofort zurück")
    void laeuftSchon() throws Exception {
        CountDownLatch drin = new CountDownLatch(1);
        CountDownLatch weiter = new CountDownLatch(1);
        doAnswer(a -> {
            drin.countDown();
            weiter.await(5, TimeUnit.SECONDS);
            return null;
        }).when(resolver).refresh();
        when(ansprechpartner.findeAlleAdressen()).thenReturn(List.of());

        Thread erster = new Thread(nachlauf::nachholenFallsNoetig);
        erster.start();
        assertThat(drin.await(5, TimeUnit.SECONDS)).isTrue();

        assertThat(nachlauf.nachholenFallsNoetig()).isEqualTo(Ergebnis.LAEUFT_SCHON);

        weiter.countDown();
        erster.join(5_000);
        verify(resolver).refresh();
        verify(einstellungen, never()).save(eq(AnsprechpartnerMailNachlauf.FORTSCHRITT), anyString(), anyString());
    }
}
