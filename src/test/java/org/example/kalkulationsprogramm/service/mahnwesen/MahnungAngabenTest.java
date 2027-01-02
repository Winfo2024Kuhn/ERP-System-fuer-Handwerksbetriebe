package org.example.kalkulationsprogramm.service.mahnwesen;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.domain.Mahnstufe;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

/** Jedes Schreiben trägt die Frist seiner Stufe. */
class MahnungAngabenTest
{
    private static final LocalDate HEUTE = LocalDate.of(2027, 1, 2);

    private static LocalDate frist(Mahnstufe stufe, int erinnerung, int ersteMahnung, int zweiteMahnung)
    {
        ProjektGeschaeftsdokument rechnung = new ProjektGeschaeftsdokument();
        rechnung.setDokumentid("RE-2026/12/0001");
        rechnung.setFaelligkeitsdatum(HEUTE.minusDays(10));
        Firmeninformation firma = new Firmeninformation();
        firma.setTageBisErsteMahnung(erinnerung);
        firma.setTageBisZweiteMahnung(ersteMahnung);
        firma.setMahnverfahrenNeuesZahlungszielTage(zweiteMahnung);
        return MahnungAngaben.fuer(rechnung, stufe, firma, HEUTE).faelligAm();
    }

    @ParameterizedTest
    @CsvSource({ "ZAHLUNGSERINNERUNG,10", "ERSTE_MAHNUNG,20", "ZWEITE_MAHNUNG,30" })
    void fristKommtAusDerPassendenEinstellung(Mahnstufe stufe, int tage)
    {
        assertThat(frist(stufe, 10, 20, 30)).isEqualTo(HEUTE.plusDays(tage));
    }

    @ParameterizedTest
    @EnumSource(Mahnstufe.class)
    void mindestensEinTag(Mahnstufe stufe)
    {
        assertThat(frist(stufe, 0, 0, 0)).isEqualTo(HEUTE.plusDays(1));
    }
}
