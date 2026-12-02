package org.example.kalkulationsprogramm.service.zeitbericht;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.example.kalkulationsprogramm.domain.KorrekturTyp;
import org.example.kalkulationsprogramm.service.Urlaubskonto;
import org.example.kalkulationsprogramm.service.pdf.PdfDesign;
import org.example.kalkulationsprogramm.service.pdf.PdfFirmenDesign;
import org.example.kalkulationsprogramm.service.zeitbericht.MitarbeiterBerichtDaten.Abwesend;
import org.example.kalkulationsprogramm.service.zeitbericht.MitarbeiterBerichtDaten.Korrektur;
import org.example.kalkulationsprogramm.service.zeitbericht.MitarbeiterBerichtDaten.Tag;
import org.example.kalkulationsprogramm.service.zeitbericht.MitarbeiterBerichtDaten.UrlaubVorher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MitarbeiterBerichtPdfServiceTest {

    private static final String MINUS = "-";
    private static final LocalDate MO = LocalDate.of(2026, 10, 5);

    private final PdfFirmenDesign firmenDesign = mock(PdfFirmenDesign.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-05T10:00:00Z"), ZoneId.of("Europe/Berlin"));
    private final MitarbeiterBerichtPdfService service = new MitarbeiterBerichtPdfService(firmenDesign, clock);

    @BeforeEach
    void setUp() {
        when(firmenDesign.laden()).thenReturn(PdfDesign.aus("#500010", null, "Musterbetrieb GmbH"));
    }

    @Test
    void jederMitarbeiterAufEigenerSeiteMitTageslisteUndUnterschrift() throws Exception {
        String text = text(List.of(bericht("Max Mustermann"), bericht("Erika Musterfrau")), true, true, 2);

        assertThat(text).contains("Zeitbericht Max Mustermann", "Zeitbericht Erika Musterfrau", "Gesamtübersicht",
                "05.10.2026 bis 09.10.2026", "Tag für Tag", "Mo 05.10.2026", "Abwesenheit", "Plus/Minus", "Hinweis",
                "Stundenkonto", "Urlaub 2026 (Tage)", "Übertrag Vorjahr", "Korrektur", "So wird gerechnet",
                "Unterschrift Mitarbeiter", "Unterschrift Betrieb", "Musterbetrieb GmbH", "Seite 2");
    }

    @Test
    void ohneTageslisteUndUnterschrift() throws Exception {
        String text = text(List.of(bericht("Max Mustermann")), false, false, 1);

        assertThat(text).contains("Zeitbericht Max Mustermann", "Plus/Minus", "So wird gerechnet")
                .doesNotContain("Tag für Tag", "Unterschrift", "Woche");
    }

    @Test
    void kachelnStundenMitStdAbwesenheitenInTagenUndErklaerzeile() throws Exception {
        String text = text(List.of(bericht("Max Mustermann")), false, false, 1);

        assertThat(text).containsSubsequence("Soll (Std.)", "Arbeit (Std.)", "Ist (Std.)",
                "Plus/Minus im Zeitraum (Std.)", "Urlaub (Tage)", "Krank (Tage)", "Fortbildung (Tage)",
                "Feiertage (Tage)");
        // Soll 40,00 | Arbeit 13,75 | Ist 33,75 | −6,25 | Urlaub 1,5 | Krank 1 | Fortbildung 0 | Feiertage 0
        assertThat(text).contains("40,00 13,75 33,75 " + MINUS + "6,25 1,5 1 0 0");
        assertThat(text).contains("Im Zeitraum 6,25 Std. unter dem Soll. Mit dem Stand vom 04.10.2026 "
                + "(+66,25) und Korrekturen (+1,50) ergibt das ein Stundenkonto von +61,50 Std.");
    }

    @Test
    void stundenkontoRechnungGehtSichtbarAuf() throws Exception {
        String text = text(List.of(bericht("Max Mustermann")), false, false, 1);

        // 66,25 − 6,25 + 1,50 = 61,50
        assertThat(text).contains("Stand am 04.10.2026", "+ Plus/Minus im Zeitraum", "+ Korrekturen",
                "= Stand am 09.10.2026");
        assertThat(text).containsPattern("\\+66,25\\s+" + MINUS + "6,25\\s+\\+1,50\\s+\\+61,50");
    }

    @Test
    void tageslisteMitAbwesenheitHinweisUndWochenzeile() throws Exception {
        String text = text(List.of(bericht("Max Mustermann")), true, false, 1);

        assertThat(text).contains("Urlaub 8,00", "Urlaub 1 Tag", "Urlaub 4,00", "Urlaub ½ Tag", "Krank 8,00",
                "Kein Eintrag an einem Arbeitstag", "Korrektur +1,50 (siehe Übersicht)", "+1,75", MINUS + "8,00",
                "Woche 40,00 13,75 20,00 " + MINUS + "6,25 05.10.2026–09.10.2026");
        assertThat(text).doesNotContain("Urlaub 8,0 ");
    }

    @Test
    void korrekturenImZeitraumAlsEigenerAbschnitt() throws Exception {
        String text = text(List.of(bericht("Max Mustermann")), false, false, 1);

        assertThat(text).contains("Korrekturen im Zeitraum", "07.10.2026", "Stunden", "Musterfahrt", "+1,50 Std.");
        var ohne = mit(bericht("Max Mustermann"), List.of());
        assertThat(text(List.of(ohne), false, false, 1)).doesNotContain("Korrekturen im Zeitraum");
    }

    @Test
    void urlaubstabelleGehtMitKorrekturAuf() throws Exception {
        // Anspruch 30 + Übertrag 0 + Korrektur 17 − Verfallen 0 − Genommen 30 − Geplant 0 = Rest 17
        var konto = new Urlaubskonto(2026, d("30"), d("0"), false, null, d("0"), d("0"), d("30"), d("0"), d("17"),
                d("17"));
        var b = bericht("Max Mustermann");
        var mitKonto = new MitarbeiterBerichtDaten(b.name(), b.von(), b.bis(), b.tage(), b.korrekturen(),
                b.stundenkontoVorher(), konto, b.urlaubVorher());

        String text = text(List.of(mitKonto), false, false, 1);

        assertThat(text).containsSubsequence("Anspruch", "Übertrag Vorjahr", "Korrektur", "Verfallen", "Genommen",
                "Geplant", "Rest");
        assertThat(text).containsPattern("30\\s+0\\s+\\+17\\s+0\\s+30\\s+0\\s+17");
    }

    @Test
    void monatFuerMonatNurBeiMehrAlsEinemMonat() throws Exception {
        assertThat(text(List.of(bericht("Max Mustermann")), false, false, 1)).doesNotContain("Monat für Monat");

        List<Tag> tage = new ArrayList<>();
        for (LocalDate d = LocalDate.of(2026, 10, 30); !d.isAfter(LocalDate.of(2026, 11, 2)); d = d.plusDays(1)) {
            tage.add(new Tag(d, d("7"), d("7"), List.of(), null, d("0")));
        }
        var zweiMonate = new MitarbeiterBerichtDaten("Max Mustermann", LocalDate.of(2026, 10, 30),
                LocalDate.of(2026, 11, 2), tage, List.of(), d("1"), konto(), UrlaubVorher.KEINER);

        assertThat(text(List.of(zweiMonate), false, false, 1)).contains("Monat für Monat", "Oktober 2026",
                "November 2026", "Soll (Std.)", "Stundenkonto (Std.)", "Resturlaub (Tage)", "Summe");
    }

    @Test
    void geschaeftsfuehrerOhneStundenkonto() throws Exception {
        var b = bericht("Max Mustermann");
        var chef = new MitarbeiterBerichtDaten(b.name(), b.von(), b.bis(), b.tage(), b.korrekturen(),
                b.stundenkontoVorher(), b.urlaub(), b.urlaubVorher(), true);

        String text = text(List.of(chef), true, false, 1);

        assertThat(text).contains("Geschäftsführer führen kein Stundenkonto.", "Plus/Minus", "Urlaub 2026 (Tage)",
                "05.10.2026–09.10.2026", "So wird gerechnet")
                .doesNotContain("Stand am", "Stundenkonto =", "+ Korrekturen");
        // normaler Mitarbeiter weiterhin mit Stundenkonto
        assertThat(text(List.of(b), false, false, 1)).contains("Stand am 04.10.2026", "Stundenkonto =")
                .doesNotContain("Geschäftsführer führen kein Stundenkonto.");
    }

    @Test
    void geschaeftsfuehrerMonatFuerMonatOhneStundenkontoSpalte() throws Exception {
        List<Tag> tage = new ArrayList<>();
        for (LocalDate d = LocalDate.of(2026, 10, 30); !d.isAfter(LocalDate.of(2026, 11, 2)); d = d.plusDays(1)) {
            tage.add(new Tag(d, d("7"), d("7"), List.of(), null, d("0")));
        }
        var chef = new MitarbeiterBerichtDaten("Max Mustermann", LocalDate.of(2026, 10, 30),
                LocalDate.of(2026, 11, 2), tage, List.of(), d("0"), konto(), UrlaubVorher.KEINER, true);

        assertThat(text(List.of(chef), false, false, 1)).contains("Monat für Monat", "Resturlaub (Tage)")
                .doesNotContain("Stundenkonto (Std.)", "Stand am")
                .contains("Plus/Minus (Std.) Korrekturen (Std.) Urlaub (Tage)");
    }

    /**
     * Probe für den Seitenaufbau: ganzes Jahr 2026 mit Unterschrift, sechs Korrekturen und langen Hinweisen.
     * März 2026 ist der schwerste Monat (31 Tage, sechs Wochenzeilen) – auch er muss auf eine Seite passen.
     */
    @Test
    void jahresberichtGesamtuebersichtAufSeiteEinsUndJederMonatAufGenauEinerSeite() throws Exception {
        List<Tag> tage = new ArrayList<>();
        List<Korrektur> korrekturen = new ArrayList<>();
        for (LocalDate d = LocalDate.of(2026, 1, 1); !d.isAfter(LocalDate.of(2026, 12, 31)); d = d.plusDays(1)) {
            boolean werktag = d.getDayOfWeek().getValue() <= 5;
            if (werktag && d.getDayOfMonth() % 7 == 3) {
                tage.add(new Tag(d, d("7.80"), d("0"), List.of(new Abwesend(Abwesenheitsart.URLAUB, d("3.90"),
                        d("0.5")), new Abwesend(Abwesenheitsart.KRANK, d("3.90"), d("0.5"))),
                        "Musterfeiertag mit sehr langem Namen", d("3.90")));
            } else {
                tage.add(new Tag(d, werktag ? d("7.80") : d("0"), werktag ? d("8.17") : d("0"), List.of(), null,
                        d("0")));
            }
        }
        for (int m = 1; m <= 6; m++) {
            korrekturen.add(new Korrektur(LocalDate.of(2026, m, 3), KorrekturTyp.STUNDEN, d("1.50"),
                    "Musterfahrt zur Baustelle mit einem langen Grund " + "x".repeat(150)));
        }
        var jahr = new MitarbeiterBerichtDaten("Max Mustermann", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31),
                tage, korrekturen, d("72.07"), konto(), UrlaubVorher.KEINER);

        try (PDDocument doc = Loader.loadPDF(service.erzeuge(List.of(jahr), true, true))) {
            assertThat(doc.getNumberOfPages()).isEqualTo(13);
            String seite1 = seite(doc, 1);
            assertThat(seite1).contains("Gesamtübersicht", "Monat für Monat", "Dezember 2026", "Korrekturen im Zeitraum",
                    "So wird gerechnet", "Unterschrift Betrieb");
            String[] namen = {"Januar", "Februar", "März", "April", "Mai", "Juni", "Juli", "August", "September",
                "Oktober", "November", "Dezember"};
            for (int m = 1; m <= 12; m++) {
                String seite = seite(doc, m + 1);
                LocalDate erster = LocalDate.of(2026, m, 1);
                LocalDate letzter = erster.withDayOfMonth(erster.lengthOfMonth());
                assertThat(seite).contains(namen[m - 1] + " 2026", "Stundenkonto am Monatsende (Std.)",
                        erster.format(MitarbeiterBerichtTageslistePdf.DATUM),
                        letzter.format(MitarbeiterBerichtTageslistePdf.DATUM), "Woche");
            }
        }
    }

    private static String seite(PDDocument doc, int nummer) throws java.io.IOException {
        PDFTextStripper stripper = new PDFTextStripper();
        stripper.setStartPage(nummer);
        stripper.setEndPage(nummer);
        return stripper.getText(doc).replaceAll("\\s++", " ");
    }

    private String text(List<MitarbeiterBerichtDaten> berichte, boolean tagesliste, boolean unterschrift, int seiten)
            throws Exception {
        try (PDDocument doc = Loader.loadPDF(service.erzeuge(berichte, tagesliste, unterschrift))) {
            assertThat(doc.getNumberOfPages()).isGreaterThanOrEqualTo(seiten);
            // Zeilenumbrüche in schmalen Kopfzellen („Übertrag / Vorjahr“) zählen wie Leerzeichen.
            return new PDFTextStripper().getText(doc).replaceAll("\\s++", " ");
        }
    }

    private static MitarbeiterBerichtDaten mit(MitarbeiterBerichtDaten b, List<Korrektur> korrekturen) {
        return new MitarbeiterBerichtDaten(b.name(), b.von(), b.bis(), b.tage(), korrekturen, b.stundenkontoVorher(),
                b.urlaub(), b.urlaubVorher());
    }

    /** Mo +1,75 | Di Urlaub 1 Tag | Mi halber Urlaubstag | Do krank | Fr ohne Eintrag (−8,00). */
    private static MitarbeiterBerichtDaten bericht(String name) {
        var montag = new Tag(MO, d("8"), d("9.75"), List.of(), null, d("0"));
        var dienstag = new Tag(MO.plusDays(1), d("8"), d("0"),
                List.of(new Abwesend(Abwesenheitsart.URLAUB, d("8"), d("1"))), null, d("0"));
        var mittwoch = new Tag(MO.plusDays(2), d("8"), d("4"),
                List.of(new Abwesend(Abwesenheitsart.URLAUB, d("4"), d("0.5"))), null, d("0"));
        var donnerstag = new Tag(MO.plusDays(3), d("8"), d("0"),
                List.of(new Abwesend(Abwesenheitsart.KRANK, d("8"), d("1"))), null, d("0"));
        var freitag = new Tag(MO.plusDays(4), d("8"), d("0"), List.of(), null, d("0"));
        var korrektur = new Korrektur(MO.plusDays(2), KorrekturTyp.STUNDEN, d("1.50"), "Musterfahrt");
        return new MitarbeiterBerichtDaten(name, MO, MO.plusDays(4),
                List.of(montag, dienstag, mittwoch, donnerstag, freitag), List.of(korrektur), d("66.25"), konto(),
                UrlaubVorher.KEINER);
    }

    private static Urlaubskonto konto() {
        return new Urlaubskonto(2026, d("30"), d("2"), false, null, d("0"), d("0"), d("10"), d("3"), d("0"), d("19"));
    }

    private static BigDecimal d(String wert) {
        return new BigDecimal(wert);
    }
}
