package org.example.kalkulationsprogramm.service.einordnung;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.stream.Stream;

import org.example.kalkulationsprogramm.service.SpamFilterService.Bewertung;
import org.example.kalkulationsprogramm.service.SpamFilterService.Ergebnis;
import org.example.kalkulationsprogramm.service.SpamFilterService.Grund;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Die Entscheidungsregel (Issue #387): geschützt → Anbieter sagt Spam → Regeln eindeutig Spam →
 * gefälschter Absendername → Regeln unauffällig → sonst unklar (KI-Prüfung bzw. „Vielleicht Spam“).
 */
class SpamEntscheidungTest {

    private static SpamEntscheidung.Ergebnis entscheide(Bewertung b, boolean anbieter, boolean name) {
        return SpamEntscheidung.entscheide(b, anbieter, name, false);
    }

    private static SpamEntscheidung.Ergebnis altbestand(Bewertung b, boolean anbieter, boolean name) {
        return SpamEntscheidung.entscheide(b, anbieter, name, true);
    }

    static Stream<Arguments> geschuetzt() {
        return Stream.of(Grund.AUSGEHEND, Grund.ZUGEORDNET, Grund.LIEFERANT, Grund.KUNDE)
                .map(grund -> Arguments.of(new Bewertung(Ergebnis.KEIN_SPAM, grund, null)));
    }

    @ParameterizedTest
    @MethodSource("geschuetzt")
    void geschuetzteMailsBleibenOhneVerdachtImPosteingang(Bewertung bewertung) {
        SpamEntscheidung.Ergebnis e = entscheide(bewertung, true, true);

        assertThat(e.kategorie()).isEqualTo(EinordnungKategorie.POSTEINGANG);
        assertThat(e.verdacht()).isFalse();
        assertThat(e.kiPruefen()).isFalse();
        assertThat(e.belege()).isEqualTo(bewertung.grund().name());
    }

    @Test
    void anbieterSagtSpamIstSpam() {
        SpamEntscheidung.Ergebnis e = entscheide(new Bewertung(Ergebnis.KEIN_SPAM, Grund.PUNKTE, 5), true, false);

        assertThat(e.kategorie()).isEqualTo(EinordnungKategorie.SPAM);
        assertThat(e.verdacht()).isFalse();
        assertThat(e.belege()).isEqualTo("ANBIETER_SPAM,PUNKTE_5");
    }

    @Test
    void hohePunktzahlIstSpamAuchMitFalschemNamen() {
        SpamEntscheidung.Ergebnis e = entscheide(new Bewertung(Ergebnis.SPAM, Grund.PUNKTE, 92), false, true);

        assertThat(e.kategorie()).isEqualTo(EinordnungKategorie.SPAM);
        assertThat(e.verdacht()).isFalse();
        assertThat(e.belege()).isEqualTo("PUNKTE_92");
    }

    @Test
    void falscherNameIstVielleichtSpamOhneKi() {
        SpamEntscheidung.Ergebnis e = entscheide(new Bewertung(Ergebnis.KEIN_SPAM, Grund.PUNKTE, 10), false, true);

        assertThat(e.kategorie()).isEqualTo(EinordnungKategorie.POSTEINGANG);
        assertThat(e.verdacht()).isTrue();
        assertThat(e.kiPruefen()).isFalse();
        assertThat(e.belege()).isEqualTo("VERDACHT_ABSENDERNAME,PUNKTE_10");
    }

    @Test
    void unauffaelligBleibtWieBewertet() {
        assertThat(entscheide(new Bewertung(Ergebnis.KEIN_SPAM, Grund.PUNKTE, 39), false, false))
                .isEqualTo(new SpamEntscheidung.Ergebnis(EinordnungKategorie.POSTEINGANG, false, "PUNKTE_39", false));
        assertThat(entscheide(new Bewertung(Ergebnis.NEWSLETTER, Grund.ABMELDE_KOPF, 12), false, false))
                .isEqualTo(new SpamEntscheidung.Ergebnis(EinordnungKategorie.NEWSLETTER, false,
                        "ABMELDE_KOPF,PUNKTE_12", false));
        assertThat(entscheide(new Bewertung(Ergebnis.NEWSLETTER, Grund.NEWSLETTER_MERKMAL, 0), false, false))
                .isEqualTo(new SpamEntscheidung.Ergebnis(EinordnungKategorie.NEWSLETTER, false,
                        "NEWSLETTER_MERKMAL,PUNKTE_0", false));
    }

    @Test
    void dazwischenIstUnklarMitVerdachtUndKiPruefung() {
        for (int punkte : new int[] { 40, 60, 84 }) {
            SpamEntscheidung.Ergebnis e = entscheide(new Bewertung(Ergebnis.KEIN_SPAM, Grund.PUNKTE, punkte), false,
                    false);
            assertThat(e.kategorie()).as("Punkte %s", punkte).isEqualTo(EinordnungKategorie.POSTEINGANG);
            assertThat(e.verdacht()).isTrue();
            assertThat(e.kiPruefen()).isTrue();
            assertThat(e.belege()).isEqualTo("VERDACHT_UNKLAR,PUNKTE_" + punkte);
        }
    }

    @Test
    void unklarerNewsletterBleibtImNewsletterOrdner() {
        SpamEntscheidung.Ergebnis e = entscheide(new Bewertung(Ergebnis.NEWSLETTER, Grund.ABMELDE_KOPF, 55), false,
                false);

        assertThat(e).isEqualTo(new SpamEntscheidung.Ergebnis(EinordnungKategorie.NEWSLETTER, false,
                "ABMELDE_KOPF,PUNKTE_55", false));
        assertThat(entscheide(new Bewertung(Ergebnis.NEWSLETTER, Grund.NEWSLETTER_MERKMAL, 84), false, false)
                .kategorie()).isEqualTo(EinordnungKategorie.NEWSLETTER);
    }

    @Test
    void newsletterMitFalschemNamenBekommtTrotzdemDenVerdacht() {
        SpamEntscheidung.Ergebnis e = entscheide(new Bewertung(Ergebnis.NEWSLETTER, Grund.ABMELDE_KOPF, 55), false,
                true);

        assertThat(e.kategorie()).isEqualTo(EinordnungKategorie.POSTEINGANG);
        assertThat(e.verdacht()).isTrue();
        assertThat(e.belege()).isEqualTo("VERDACHT_ABSENDERNAME,PUNKTE_55");
    }

    @Test
    void altbestandMitUnklarenPunktenKommtOhneVerdachtUndOhneKiInDenPosteingang() {
        SpamEntscheidung.Ergebnis e = altbestand(new Bewertung(Ergebnis.KEIN_SPAM, Grund.PUNKTE, 60), false, false);

        assertThat(e).isEqualTo(new SpamEntscheidung.Ergebnis(EinordnungKategorie.POSTEINGANG, false,
                "ALTBESTAND,PUNKTE_60", false));
    }

    @Test
    void altbestandMitFalschemNamenBekommtKeinenVerdacht() {
        SpamEntscheidung.Ergebnis e = altbestand(new Bewertung(Ergebnis.KEIN_SPAM, Grund.PUNKTE, 10), false, true);

        assertThat(e).isEqualTo(new SpamEntscheidung.Ergebnis(EinordnungKategorie.POSTEINGANG, false,
                "ALTBESTAND,PUNKTE_10", false));
    }

    @Test
    void altbestandBleibtBeiKlarenFaellenSpamOderWieBewertet() {
        assertThat(altbestand(new Bewertung(Ergebnis.SPAM, Grund.PUNKTE, 100), false, true).kategorie())
                .isEqualTo(EinordnungKategorie.SPAM);
        assertThat(altbestand(new Bewertung(Ergebnis.KEIN_SPAM, Grund.PUNKTE, 5), true, false).kategorie())
                .isEqualTo(EinordnungKategorie.SPAM);
        assertThat(altbestand(new Bewertung(Ergebnis.KEIN_SPAM, Grund.PUNKTE, 12), false, false))
                .isEqualTo(new SpamEntscheidung.Ergebnis(EinordnungKategorie.POSTEINGANG, false, "PUNKTE_12", false));
        assertThat(altbestand(new Bewertung(Ergebnis.NEWSLETTER, Grund.ABMELDE_KOPF, 55), false, false).kategorie())
                .isEqualTo(EinordnungKategorie.NEWSLETTER);
    }

    @Test
    void kiDarfNurUnterSechzigPunktenEntwarnen() {
        assertThat(SpamEntscheidung.KI_ENTWARNUNG_UNTER).isEqualTo(60);
        assertThat(SpamEntscheidung.kiDarfEntwarnen(59)).isTrue();
        assertThat(SpamEntscheidung.kiDarfEntwarnen(60)).isFalse();
        assertThat(SpamEntscheidung.kiDarfEntwarnen(84)).isFalse();
        assertThat(SpamEntscheidung.kiDarfEntwarnen(null)).isFalse();
    }
}
