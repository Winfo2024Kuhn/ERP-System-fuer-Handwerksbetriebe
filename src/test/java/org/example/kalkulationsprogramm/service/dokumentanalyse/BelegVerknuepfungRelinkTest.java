package org.example.kalkulationsprogramm.service.dokumentanalyse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.junit.jupiter.api.Test;

/** Welche Belege die automatische Verknüpfung mit dem echten Dokumentenabgleich zusammenhängt. */
class BelegVerknuepfungRelinkTest extends AnalyseMockBasis {

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({
            "GUTSCHRIFT, RECHNUNG, -119.00, true",
            "GUTSCHRIFT, RECHNUNG, 119.00, true",
            "GUTSCHRIFT, RECHNUNG, -120.00, false",
            "RECHNUNG, AUFTRAGSBESTAETIGUNG, -119.00, false"
    })
    void verknuepftGutschriftMitPositiverRechnungNachBetrag(
            LieferantDokumentTyp typ, LieferantDokumentTyp vorgaengerTyp,
            BigDecimal brutto, boolean erwartetVerknuepft) {
        Lieferanten lieferant = new Lieferanten();
        lieferant.setId(1L);
        LieferantDokument dokument = new LieferantDokument();
        dokument.setId(2L);
        dokument.setLieferant(lieferant);
        dokument.setTyp(typ);
        LieferantGeschaeftsdokument daten = new LieferantGeschaeftsdokument();
        daten.setBetragBrutto(brutto);
        daten.setDokumentDatum(LocalDate.of(2026, 9, 14));
        dokument.setGeschaeftsdaten(daten);
        LieferantDokument rechnung = new LieferantDokument();
        rechnung.setId(3L);
        rechnung.setLieferant(lieferant);
        rechnung.setTyp(vorgaengerTyp);
        LieferantGeschaeftsdokument rechnungsdaten = new LieferantGeschaeftsdokument();
        rechnungsdaten.setBetragBrutto(new BigDecimal("119.00"));
        rechnungsdaten.setDokumentDatum(LocalDate.of(2026, 9, 10));
        rechnung.setGeschaeftsdaten(rechnungsdaten);

        kette.verknuepfung().performRelink(dokument, java.util.List.of(rechnung));

        if (erwartetVerknuepft) {
            assertThat(dokument.getVerknuepfteDokumente()).containsExactly(rechnung);
        } else {
            assertThat(dokument.getVerknuepfteDokumente()).isEmpty();
        }
    }

    /** AB 1184 kommt geändert noch einmal: neue hängt an alter, ohne Angebot, egal welche zuerst eingeordnet wird. */
    @Test
    void geaenderteAbMitGleicherNummerHaengtAnDerAlten() {
        LieferantDokument alt = auftragsbestaetigung(20L, "AB 1184", LocalDate.of(2026, 10, 1));
        LieferantDokument neu = auftragsbestaetigung(21L, "AB 1184", LocalDate.of(2026, 10, 5));

        kette.verknuepfung().performRelink(neu, java.util.List.of(alt, neu));
        assertThat(neu.getVerknuepfteDokumente()).containsExactly(alt);

        neu.getVerknuepfteDokumente().clear();
        kette.verknuepfung().performRelink(alt, java.util.List.of(alt, neu));
        assertThat(neu.getVerknuepfteDokumente()).containsExactly(alt);
        assertThat(alt.getVerknuepfteDokumente()).isEmpty();
        verify(dokumentRepository).save(neu);
    }

    private static LieferantDokument auftragsbestaetigung(long id, String nummer, LocalDate datum) {
        Lieferanten lieferant = new Lieferanten();
        lieferant.setId(1L);
        LieferantDokument ab = new LieferantDokument();
        ab.setId(id);
        ab.setLieferant(lieferant);
        ab.setTyp(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG);
        LieferantGeschaeftsdokument daten = new LieferantGeschaeftsdokument();
        daten.setDokumentNummer(nummer);
        daten.setDokumentDatum(datum);
        ab.setGeschaeftsdaten(daten);
        return ab;
    }

    @Test
    void spaeterEintreffendesAngebotWirdAnVorhandeneAbGehaengt() {
        Lieferanten lieferant = new Lieferanten();
        lieferant.setId(1L);

        LieferantDokument ab = new LieferantDokument();
        ab.setId(10L);
        ab.setLieferant(lieferant);
        ab.setTyp(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG);
        LieferantGeschaeftsdokument abDaten = new LieferantGeschaeftsdokument();
        abDaten.setDokumentNummer("AB-77001");
        abDaten.setReferenzNummer("AN-2026-0815");
        abDaten.setDokumentDatum(LocalDate.of(2026, 4, 1));
        ab.setGeschaeftsdaten(abDaten);

        LieferantDokument angebot = new LieferantDokument();
        angebot.setId(11L);
        angebot.setLieferant(lieferant);
        angebot.setTyp(LieferantDokumentTyp.ANGEBOT);
        LieferantGeschaeftsdokument angebotDaten = new LieferantGeschaeftsdokument();
        angebotDaten.setDokumentNummer("AN 2026/0815");
        angebotDaten.setDokumentDatum(LocalDate.of(2026, 3, 1));
        angebot.setGeschaeftsdaten(angebotDaten);

        kette.verknuepfung().performRelink(angebot, java.util.List.of(ab, angebot));

        assertThat(ab.getVerknuepfteDokumente()).containsExactly(angebot);
        verify(dokumentRepository).save(ab);
    }

    private LieferantDokument relinkDokument(long id, Lieferanten lieferant, LieferantDokumentTyp typ,
            String nummer, LocalDate datum) {
        LieferantDokument dok = new LieferantDokument();
        dok.setId(id);
        dok.setLieferant(lieferant);
        dok.setTyp(typ);
        LieferantGeschaeftsdokument daten = new LieferantGeschaeftsdokument();
        daten.setDokumentNummer(nummer);
        daten.setDokumentDatum(datum);
        dok.setGeschaeftsdaten(daten);
        return dok;
    }

    @Test
    void sammelrechnungBekommtSpaeterenLieferscheinTrotzVorhandenerVerknuepfung() {
        Lieferanten lieferant = new Lieferanten();
        lieferant.setId(1L);
        LieferantDokument ls1 = relinkDokument(9L, lieferant, LieferantDokumentTyp.LIEFERSCHEIN, "LS-1001", LocalDate.of(2026, 5, 2));
        LieferantDokument rechnung = relinkDokument(10L, lieferant, LieferantDokumentTyp.RECHNUNG, "RE-2001", LocalDate.of(2026, 5, 31));
        rechnung.getGeschaeftsdaten().setAiRawJson("{\"weitereReferenzen\":[\"LS-1001\",\"LS-1002\"]}");
        rechnung.getVerknuepfteDokumente().add(ls1);
        LieferantDokument ls2 = relinkDokument(11L, lieferant, LieferantDokumentTyp.LIEFERSCHEIN, "LS-1002", LocalDate.of(2026, 5, 9));

        kette.verknuepfung().performRelink(ls2, java.util.List.of(ls1, rechnung, ls2));

        assertThat(rechnung.getVerknuepfteDokumente()).containsExactlyInAnyOrder(ls1, ls2);
        verify(dokumentRepository).save(rechnung);
    }

    @Test
    void hinweisTrefferVerfaelschtVorhandeneZuordnungNicht() {
        Lieferanten lieferant = new Lieferanten();
        lieferant.setId(1L);
        LieferantDokument vonHand = relinkDokument(9L, lieferant, LieferantDokumentTyp.ANGEBOT, "AN-1", LocalDate.of(2026, 2, 1));
        LieferantDokument ab = relinkDokument(10L, lieferant, LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, "AB-1", LocalDate.of(2026, 3, 1));
        ab.getGeschaeftsdaten().setBetragBrutto(new BigDecimal("595.00"));
        ab.getVerknuepfteDokumente().add(vonHand);
        LieferantDokument angebot = relinkDokument(11L, lieferant, LieferantDokumentTyp.ANGEBOT, "AN-2", LocalDate.of(2026, 2, 15));
        angebot.getGeschaeftsdaten().setBetragBrutto(new BigDecimal("595.00"));

        // Vorwärts (AB sucht Vorgänger) und rückwärts (neues Angebot sucht Nachfolger)
        kette.verknuepfung().performRelink(ab, java.util.List.of(vonHand, ab, angebot));
        kette.verknuepfung().performRelink(angebot, java.util.List.of(vonHand, ab, angebot));

        assertThat(ab.getVerknuepfteDokumente()).containsExactly(vonHand);
        verify(dokumentRepository, never()).save(ab);
    }

    @Test
    void verknuepfeDokumenteNeuZaehltNeueVerknuepfungen() {
        Lieferanten lieferant = new Lieferanten();
        lieferant.setId(1L);
        LieferantDokument angebot = relinkDokument(1L, lieferant, LieferantDokumentTyp.ANGEBOT, "AN-4711", LocalDate.of(2026, 2, 1));
        LieferantDokument ab = relinkDokument(2L, lieferant, LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, "AB-1", LocalDate.of(2026, 3, 1));
        ab.getGeschaeftsdaten().setReferenzNummer("AN-4711");
        LieferantDokument rechnung = relinkDokument(3L, lieferant, LieferantDokumentTyp.RECHNUNG, "RE-1", LocalDate.of(2026, 3, 20));
        rechnung.getGeschaeftsdaten().setReferenzNummer("AB-1");
        LieferantDokument ohneDaten = new LieferantDokument();
        ohneDaten.setId(4L);
        ohneDaten.setLieferant(lieferant);
        ohneDaten.setTyp(LieferantDokumentTyp.RECHNUNG);

        int neu = kette.verknuepfung().verknuepfeDokumenteNeu(java.util.List.of(rechnung, ab, angebot, ohneDaten));

        assertThat(neu).isEqualTo(2);
        assertThat(ab.getVerknuepfteDokumente()).containsExactly(angebot);
        assertThat(rechnung.getVerknuepfteDokumente()).containsExactly(ab);
        assertThat(kette.verknuepfung().verknuepfeDokumenteNeu(java.util.List.of(rechnung, ab, angebot))).isZero();
    }

    @Test
    void backfillErgaenztNurUndBautAngebotsfassungenVorDerAbZusammen() {
        Lieferanten lieferant = new Lieferanten();
        lieferant.setId(1L);
        LieferantDokument fassung1 = relinkDokument(1L, lieferant, LieferantDokumentTyp.ANGEBOT, "AN-4711", LocalDate.of(2026, 2, 1));
        fassung1.getGeschaeftsdaten().setAiRawJson("{\"kommission\":\"BV Mustermann\"}");
        LieferantDokument fassung2 = relinkDokument(2L, lieferant, LieferantDokumentTyp.ANGEBOT, "AN-4711-2", LocalDate.of(2026, 2, 20));
        fassung2.getGeschaeftsdaten().setAiRawJson("{\"kommission\":\"BV Mustermann\"}");
        LieferantDokument ab = relinkDokument(3L, lieferant, LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, "AB-1", LocalDate.of(2026, 3, 1));
        ab.getGeschaeftsdaten().setAiRawJson("{\"kommission\":\"BV Mustermann\"}");
        // Von Hand gesetzte Verknüpfung, die der Abgleich selbst nie finden würde
        LieferantDokument lieferschein = relinkDokument(4L, lieferant, LieferantDokumentTyp.LIEFERSCHEIN, "LS-1", LocalDate.of(2026, 3, 10));
        LieferantDokument rechnung = relinkDokument(5L, lieferant, LieferantDokumentTyp.RECHNUNG, "RE-1", LocalDate.of(2026, 3, 31));
        rechnung.getVerknuepfteDokumente().add(lieferschein);

        // Absichtlich neueste zuerst, wie das Repository liefert
        when(dokumentRepository.findByLieferantIdOrderByUploadDatumDesc(1L))
                .thenReturn(java.util.List.of(rechnung, lieferschein, ab, fassung2, fassung1));

        int neu = kette.verknuepfung().relinkDokumenteByLieferant(1L);

        assertThat(neu).isEqualTo(2);
        assertThat(fassung2.getVerknuepfteDokumente()).containsExactly(fassung1);
        assertThat(ab.getVerknuepfteDokumente()).containsExactly(fassung2);
        assertThat(rechnung.getVerknuepfteDokumente()).containsExactly(lieferschein);
    }

    @Test
    void backfillAllerLieferantenGruppiertJeLieferant() {
        Lieferanten a = new Lieferanten();
        a.setId(1L);
        Lieferanten b = new Lieferanten();
        b.setId(2L);
        LieferantDokument angebotA = relinkDokument(1L, a, LieferantDokumentTyp.ANGEBOT, "AN-4711", LocalDate.of(2026, 2, 1));
        LieferantDokument abB = relinkDokument(2L, b, LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, "AB-1", LocalDate.of(2026, 3, 1));
        abB.getGeschaeftsdaten().setReferenzNummer("AN-4711");
        LieferantDokument angebotB = relinkDokument(3L, b, LieferantDokumentTyp.ANGEBOT, "AN-4711", LocalDate.of(2026, 2, 1));
        when(dokumentRepository.findAll()).thenReturn(java.util.List.of(angebotA, abB, angebotB));

        assertThat(kette.verknuepfung().relinkAlleDokumente()).isEqualTo(1);
        // Nur das Angebot desselben Lieferanten, nie über Lieferanten hinweg
        assertThat(abB.getVerknuepfteDokumente()).containsExactly(angebotB);
    }

    @Test
    void vonHandGeloestesPaarWirdNichtWiederVerknuepft() {
        Lieferanten lieferant = new Lieferanten();
        lieferant.setId(1L);
        LieferantDokument ls = relinkDokument(9L, lieferant, LieferantDokumentTyp.LIEFERSCHEIN, "LS-4711", LocalDate.of(2026, 5, 2));
        LieferantDokument rechnung = relinkDokument(10L, lieferant, LieferantDokumentTyp.RECHNUNG, "RE-1", LocalDate.of(2026, 5, 20));
        rechnung.getGeschaeftsdaten().setReferenzNummer("LS-4711");
        when(sperreRepository.findByLieferantId(1L)).thenReturn(java.util.List.of(
                new org.example.kalkulationsprogramm.domain.LieferantDokumentVerknuepfungSperre(10L, 9L,
                        java.time.LocalDateTime.of(2026, 6, 1, 8, 0))));

        // Beide Richtungen: neue Rechnung sucht Lieferschein, neuer Lieferschein sucht Rechnung
        kette.verknuepfung().performRelink(rechnung, java.util.List.of(ls, rechnung));
        kette.verknuepfung().performRelink(ls, java.util.List.of(ls, rechnung));
        assertThat(rechnung.getVerknuepfteDokumente()).isEmpty();

        // Backfill aller Lieferanten beachtet die Sperre ebenso
        when(dokumentRepository.findAll()).thenReturn(java.util.List.of(ls, rechnung));
        when(sperreRepository.findAll()).thenReturn(java.util.List.of(
                new org.example.kalkulationsprogramm.domain.LieferantDokumentVerknuepfungSperre(9L, 10L,
                        java.time.LocalDateTime.of(2026, 6, 1, 8, 0))));
        assertThat(kette.verknuepfung().relinkAlleDokumente()).isZero();
        assertThat(rechnung.getVerknuepfteDokumente()).isEmpty();
    }

    @Test
    void rechnungHaengtNichtMehrAnReinenHinweisen() {
        Lieferanten lieferant = new Lieferanten();
        lieferant.setId(1L);
        LieferantDokument ab = relinkDokument(9L, lieferant, LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, "AB-1", LocalDate.of(2026, 5, 2));
        ab.getGeschaeftsdaten().setBetragBrutto(new BigDecimal("595.00"));
        LieferantDokument rechnung = relinkDokument(10L, lieferant, LieferantDokumentTyp.RECHNUNG, "RE-1", LocalDate.of(2026, 5, 20));
        rechnung.getGeschaeftsdaten().setBetragBrutto(new BigDecimal("595.00"));

        kette.verknuepfung().performRelink(rechnung, java.util.List.of(ab, rechnung));
        kette.verknuepfung().performRelink(ab, java.util.List.of(ab, rechnung));

        assertThat(rechnung.getVerknuepfteDokumente()).isEmpty();
    }
}
