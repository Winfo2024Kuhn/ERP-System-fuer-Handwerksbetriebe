package org.example.kalkulationsprogramm.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

/** Anfrage wird Projekt: Termine wandern mit, der Rückmelde-Termin gilt als erledigt. */
class KalenderEintragProjektTest {

    private static final LocalDateTime JETZT = LocalDateTime.of(2026, 12, 16, 10, 0);

    @Test
    void offenerRueckmeldeTermin_wirdErledigtUndHaengtAmProjekt() {
        KalenderEintrag frist = eintrag(KalenderEintragArt.ANFRAGE_FRIST);
        Projekt projekt = new Projekt();

        frist.haengeAnProjekt(projekt, JETZT);

        assertThat(frist.getAnfrage()).isNull();
        assertThat(frist.getProjekt()).isSameAs(projekt);
        assertThat(frist.getErledigtAm()).isEqualTo(JETZT);
    }

    @Test
    void schonErledigt_behaeltDenZeitpunkt_normalerTerminBleibtOffen() {
        KalenderEintrag frist = eintrag(KalenderEintragArt.ANFRAGE_FRIST);
        frist.setErledigtAm(JETZT.minusDays(1));
        KalenderEintrag termin = eintrag(KalenderEintragArt.TERMIN);

        frist.haengeAnProjekt(new Projekt(), JETZT);
        termin.haengeAnProjekt(new Projekt(), JETZT);

        assertThat(frist.getErledigtAm()).isEqualTo(JETZT.minusDays(1));
        assertThat(termin.getErledigtAm()).isNull();
        assertThat(termin.getAnfrage()).isNull();
    }

    private static KalenderEintrag eintrag(KalenderEintragArt art) {
        KalenderEintrag e = new KalenderEintrag();
        e.setArt(art);
        e.setAnfrage(new Anfrage());
        return e;
    }
}
