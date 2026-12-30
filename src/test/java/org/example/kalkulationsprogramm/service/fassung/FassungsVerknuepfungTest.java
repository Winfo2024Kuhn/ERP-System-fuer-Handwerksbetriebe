package org.example.kalkulationsprogramm.service.fassung;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.function.BiPredicate;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.junit.jupiter.api.Test;

class FassungsVerknuepfungTest {

    private static final LocalDate TAG = LocalDate.of(2026, 10, 1);
    private static final BiPredicate<Long, Long> OFFEN = (a, b) -> false;

    private static LieferantDokument beleg(long id, LieferantDokumentTyp typ, String nummer, LocalDate datum) {
        LieferantDokument d = new LieferantDokument();
        d.setId(id);
        d.setTyp(typ);
        LieferantGeschaeftsdokument gd = new LieferantGeschaeftsdokument();
        gd.setDokumentNummer(nummer);
        gd.setDokumentDatum(datum);
        d.setGeschaeftsdaten(gd);
        return d;
    }

    private static LieferantDokument ab(long id, LocalDate datum) {
        return beleg(id, LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, "AB 1184", datum);
    }

    private static FassungsVerknuepfung.Nachbarn suche(LieferantDokument d, List<LieferantDokument> alle,
            BiPredicate<Long, Long> gesperrt) {
        return FassungsVerknuepfung.suche(d, d.getGeschaeftsdaten(), alle, gesperrt);
    }

    @Test
    void mittlereFassungFindetBeideNachbarn() {
        var erste = ab(1, TAG);
        var mitte = ab(3, TAG.plusDays(2));
        var letzte = ab(2, TAG.plusDays(5));

        var nachbarn = suche(mitte, List.of(letzte, erste, mitte), OFFEN);

        assertThat(nachbarn.aeltere()).contains(erste);
        assertThat(nachbarn.neuere()).contains(letzte);
    }

    @Test
    void vonHandGeloestesPaarBleibtGetrennt() {
        var erste = ab(1, TAG);
        var zweite = ab(2, TAG.plusDays(2));

        assertThat(suche(zweite, List.of(erste, zweite), (a, b) -> true).aeltere()).isEmpty();
    }

    @Test
    void andereArtNummerOderWeitEntferntesDatumIstKeineFassung() {
        var ab = ab(5, TAG);
        var andere = List.of(beleg(1, LieferantDokumentTyp.ANGEBOT, "AB 1184", TAG),
                beleg(2, LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, "AB 1185", TAG), ab(3, TAG.minusYears(1)));

        assertThat(suche(ab, andere, OFFEN).aeltere()).isEmpty();
        var rechnung = beleg(6, LieferantDokumentTyp.RECHNUNG, "1", TAG);
        assertThat(suche(rechnung, List.of(beleg(1, LieferantDokumentTyp.RECHNUNG, "1", TAG)), OFFEN).aeltere()).isEmpty();
    }
}
