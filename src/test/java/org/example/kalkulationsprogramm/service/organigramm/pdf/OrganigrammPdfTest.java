package org.example.kalkulationsprogramm.service.organigramm.pdf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.example.kalkulationsprogramm.service.organigramm.OrganigrammTestdaten.*;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.contentstream.operator.color.SetNonStrokingDeviceRGBColor;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.example.kalkulationsprogramm.domain.OrganigrammAusrichtung;
import org.example.kalkulationsprogramm.domain.OrganigrammFormat;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammAnzeige;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammInhalt;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammKarte;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammKarte.Art;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammKarte.Stil;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammKarteAnzeige;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammVerbindung;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammVerbindung.Linie;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammVerbindung.Punkt;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammVerbindung.Seite;
import org.example.kalkulationsprogramm.service.organigramm.OrganigrammPruefung;
import org.example.kalkulationsprogramm.service.pdf.PdfDesign;
import org.example.kalkulationsprogramm.service.pdf.PdfDesignPruefung;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;

class OrganigrammPdfTest {

    private static final LocalDate TAG = LocalDate.of(2026, 12, 30);
    private static final int PIXEL_JE_MM = 10;
    private static final PdfDesign DESIGN = PdfDesign.aus("#1d4ed8", PdfDesignPruefung.testLogo(), "Muster Metallbau GmbH");

    private static OrganigrammAnzeige anzeige(OrganigrammFormat format, OrganigrammAusrichtung lage, double pt,
            List<OrganigrammKarteAnzeige> karten, List<OrganigrammVerbindung> linien) {
        return new OrganigrammAnzeige(format, lage, "Organigramm", pt, karten, linien);
    }

    private static OrganigrammKarteAnzeige person(OrganigrammKarte k, String name, String rolle) {
        return OrganigrammKarteAnzeige.aus(k, name, rolle, null, false, false);
    }

    private static String text(byte[] pdf) throws IOException {
        try (PDDocument dokument = Loader.loadPDF(pdf)) {
            assertThat(dokument.getNumberOfPages()).isEqualTo(1);
            return new PDFTextStripper().getText(dokument);
        }
    }

    @ParameterizedTest
    @EnumSource(OrganigrammFormat.class)
    @DisplayName("Genau eine Seite in echter Blattgröße, quer und hoch")
    void blattgroesse(OrganigrammFormat format) throws IOException {
        for (OrganigrammAusrichtung lage : OrganigrammAusrichtung.values()) {
            byte[] pdf = OrganigrammPdf.erzeuge(anzeige(format, lage, 10, List.of(), List.of()), DESIGN, TAG);
            try (PDDocument dokument = Loader.loadPDF(pdf)) {
                assertThat(dokument.getNumberOfPages()).isEqualTo(1);
                PDRectangle seite = dokument.getPage(0).getMediaBox();
                assertThat(seite.getWidth() * 25.4 / 72).isEqualTo(format.breite(lage), within(0.1));
                assertThat(seite.getHeight() * 25.4 / 72).isEqualTo(format.hoehe(lage), within(0.1));
            }
        }
    }

    @Test
    @DisplayName("Name, Rolle, Titel, Firma und Datum als Text, Firmenfarbe und Logo im PDF")
    void inhalt() throws IOException {
        byte[] pdf = OrganigrammPdf.erzeuge(anzeige(OrganigrammFormat.A3, OrganigrammAusrichtung.QUER, 10,
                List.of(person(mitStil(mitarbeiter("k-1", MAX), Stil.KRAEFTIG), "Max Mustermann", "Werkstattleiter"),
                        OrganigrammKarteAnzeige.aus(bei(mitarbeiter("k-2", ERIKA), 200, 60, 52, 20), null, "Bauleiter", null,
                                true, false)),
                List.of()), DESIGN, TAG);
        assertThat(text(pdf)).contains("Max Mustermann", "Werkstattleiter", "Position offen", "Bauleiter", "Organigramm",
                "Muster Metallbau GmbH", "30.12.2026");
        assertThat(PdfDesignPruefung.enthaeltFarbe(pdf, new Color(0x1d4ed8))).isTrue();
        assertThat(PdfDesignPruefung.enthaeltFarbe(pdf, LinienZeichner.FARBE)).isFalse();
        assertThat(PdfDesignPruefung.anzahlBilder(pdf)).isEqualTo(1);
    }

    @ParameterizedTest
    @CsvSource({ "#1d4ed8, #1d4ed8", "#500010, #500010", "#767676, #767676", "#777777, #1e293b", "#facc15, #1e293b",
            "#ffffff, #1e293b" })
    @DisplayName("Der Titel steht in der Firmenfarbe, bei zu heller Firmenfarbe dunkel")
    void titelFarbe(String firmenfarbe, String erwartet) throws IOException {
        byte[] pdf = OrganigrammPdf.erzeuge(anzeige(OrganigrammFormat.A3, OrganigrammAusrichtung.QUER, 10, List.of(), List.of()),
                PdfDesign.aus(firmenfarbe, null, "Muster Metallbau GmbH"), TAG);
        assertThat(farbeVon(pdf, "Organigramm")).isEqualTo(Color.decode(erwartet));
        assertThat(farbeVon(pdf, "Muster Metallbau GmbH")).isEqualTo(PdfDesign.TEXT_GEDAEMPFT);
    }

    /** Karte von 100/100 bis 200/140 mm auf A3, ohne {@code stil} wie aus einem unvollständigen Browser-Aufruf. */
    private static byte[] eineKarte(Stil stil, List<OrganigrammVerbindung> linien) {
        OrganigrammInhalt blatt = OrganigrammPruefung.pruefe(blatt(List.of(mitStil(bei(mitarbeiter("k-1", MAX), 100, 100, 100, 40), stil),
                bei(mitarbeiter("k-2", ERIKA), 100, 200, 100, 40)), linien));
        return OrganigrammPdf.erzeuge(anzeige(blatt.format(), blatt.ausrichtung(), 10,
                List.of(person(blatt.karten().getFirst(), "Max Mustermann", null)), blatt.verbindungen()), DESIGN, TAG);
    }

    private static BufferedImage bild(byte[] pdf) throws IOException {
        try (PDDocument dokument = Loader.loadPDF(pdf)) {
            return new PDFRenderer(dokument).renderImageWithDPI(0, (float) (PIXEL_JE_MM * 25.4));
        }
    }

    private static Color pixel(BufferedImage bild, double x, double y) {
        return new Color(bild.getRGB((int) (x * PIXEL_JE_MM), (int) (y * PIXEL_JE_MM)));
    }

    @ParameterizedTest
    @NullSource
    @EnumSource(Stil.class)
    @DisplayName("Dieselbe Karte sieht mit und ohne Verbindung gleich aus, egal ob oben oder unten in der Kette")
    void verbindungAendertKarteNicht(Stil stil) throws IOException {
        List<Punkt> punkte = List.of(p(150, 141), p(150, 199));
        BufferedImage ohne = bild(eineKarte(stil, List.of()));
        for (OrganigrammVerbindung v : List.of(linie("v-1", "k-1", "k-2", punkte), linie("v-1", "k-2", "k-1", punkte))) {
            BufferedImage mit = bild(eineKarte(stil, List.of(v)));
            assertThat(pixel(mit, 150, 170)).as("die Linie ist da").isNotEqualTo(pixel(ohne, 150, 170));
            int x = 99 * PIXEL_JE_MM;
            int y = 99 * PIXEL_JE_MM;
            int breite = 102 * PIXEL_JE_MM;
            // Ohne den unteren Rand, dort setzt die Linie an
            int hoehe = 40 * PIXEL_JE_MM;
            assertThat(mit.getRGB(x, y, breite, hoehe, null, 0, breite))
                    .isEqualTo(ohne.getRGB(x, y, breite, hoehe, null, 0, breite));
        }
    }

    @Test
    @DisplayName("Schlicht: weiß, rundum derselbe graue Rand, kein farbiger Streifen, Text genau in der Mitte")
    void schlicht() throws IOException {
        byte[] pdf = eineKarte(Stil.SCHLICHT, List.of());
        BufferedImage bild = bild(pdf);
        Color grau = new Color(0x94a3b8);
        assertThat(List.of(pixel(bild, 100, 125), pixel(bild, 200, 125), pixel(bild, 125, 100), pixel(bild, 125, 140)))
                .containsOnly(grau);
        assertThat(List.of(pixel(bild, 100.8, 125), pixel(bild, 199.2, 125))).containsOnly(Color.WHITE);
        int[] zeile = bild.getRGB(100 * PIXEL_JE_MM, 119 * PIXEL_JE_MM, 100 * PIXEL_JE_MM, 2 * PIXEL_JE_MM, null, 0,
                100 * PIXEL_JE_MM);
        int[] textSpalten = IntStream.range(0, zeile.length).filter(i -> new Color(zeile[i]).getRed() < 100)
                .map(i -> i % (100 * PIXEL_JE_MM)).toArray();
        double mitte = (IntStream.of(textSpalten).min().orElseThrow() + IntStream.of(textSpalten).max().orElseThrow()) / 2.0;
        assertThat(mitte / PIXEL_JE_MM).isEqualTo(50, within(0.3));
    }

    /** Füllfarbe, in der ein Text gedruckt ist. */
    private static Color farbeVon(byte[] pdf, String gesucht) throws IOException {
        List<Color> farben = new ArrayList<>();
        StringBuilder gelesen = new StringBuilder();
        try (PDDocument dokument = Loader.loadPDF(pdf)) {
            PDFTextStripper leser = new PDFTextStripper() {
                @Override
                protected void processTextPosition(TextPosition zeichen) {
                    try {
                        int rgb = getGraphicsState().getNonStrokingColor().toRGB();
                        zeichen.getUnicode().chars().forEach(c -> {
                            gelesen.append((char) c);
                            farben.add(new Color(rgb));
                        });
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                }
            };
            leser.addOperator(new SetNonStrokingDeviceRGBColor(leser));
            leser.getText(dokument);
        }
        int start = gelesen.indexOf(gesucht);
        assertThat(start).as(gelesen.toString()).isNotNegative();
        List<Color> benutzt = farben.subList(start, start + gesucht.length()).stream().distinct().toList();
        assertThat(benutzt).hasSize(1);
        return benutzt.getFirst();
    }

    @Test
    void ohneLogoUndOhneFarbe() throws IOException {
        byte[] pdf = OrganigrammPdf.erzeuge(anzeige(OrganigrammFormat.A4, OrganigrammAusrichtung.HOCH, 10, List.of(), List.of()),
                PdfDesign.aus(null, null, null), TAG);
        assertThat(PdfDesignPruefung.anzahlBilder(pdf)).isZero();
        assertThat(text(pdf)).contains("Organigramm");
    }

    @Test
    @DisplayName("Karten stehen an der Stelle aus dem Editor (Ursprung oben links)")
    void lage() throws IOException {
        byte[] pdf = OrganigrammPdf.erzeuge(anzeige(OrganigrammFormat.A3, OrganigrammAusrichtung.QUER, 10,
                List.of(person(bei(mitarbeiter("k-1", MAX), 300, 200, 60, 20), "Max", null)), List.of()), DESIGN, TAG);
        List<float[]> stellen = new ArrayList<>();
        try (PDDocument dokument = Loader.loadPDF(pdf)) {
            PDFTextStripper leser = new PDFTextStripper() {
                @Override
                protected void writeString(String text, List<org.apache.pdfbox.text.TextPosition> positionen) {
                    if (text.contains("Max")) {
                        stellen.add(new float[] { positionen.getFirst().getX(), positionen.getFirst().getY() });
                    }
                }
            };
            leser.getText(dokument);
        }
        assertThat(stellen).hasSize(1);
        assertThat(stellen.getFirst()[0] * 25.4 / 72).isBetween(300.0, 360.0);
        assertThat(stellen.getFirst()[1] * 25.4 / 72).isBetween(205.0, 215.0);
    }

    @Test
    @DisplayName("Lange, leere und fremdsprachige Namen, winzige Karten und Skript-Text lassen das PDF nie scheitern")
    void sonderfaelle() throws IOException {
        List<OrganigrammKarteAnzeige> karten = new ArrayList<>();
        String[] namen = { "Donaudampfschifffahrtsgesellschaftskapitän ".repeat(3).strip(), "Иван 😀", "Łukasz Şahin",
                "<script>alert(1)</script>", null, " " };
        for (int i = 0; i < namen.length; i++) {
            karten.add(person(bei(mitarbeiter("k-" + i, MAX), 20, 50 + 25 * i, 52, 20), namen[i], namen[i]));
            karten.add(person(bei(mitarbeiter("w-" + i, MAX), 200, 50 + 25 * i, 5, 3), namen[i], "Chef"));
        }
        byte[] pdf = OrganigrammPdf.erzeuge(anzeige(OrganigrammFormat.A3, OrganigrammAusrichtung.QUER, 60, karten, List.of()),
                DESIGN, TAG);
        assertThat(text(pdf)).contains("…");
        assertThat(text(OrganigrammPdf.erzeuge(anzeige(OrganigrammFormat.A3, OrganigrammAusrichtung.QUER, 6, karten,
                List.of()), DESIGN, TAG))).contains("Lukasz Sahin", "<script>");
    }

    @Test
    @DisplayName("500 Karten und 1000 Linien auf einem Blatt")
    void grosserBetrieb() throws IOException {
        List<OrganigrammKarteAnzeige> karten = new ArrayList<>();
        for (int i = 0; i < 500; i++) {
            karten.add(person(bei(mitarbeiter("k-" + i, MAX), 20 + (i % 25) * 32, 60 + (i / 25) * 25, 28, 12), "Max " + i, "Monteur"));
        }
        List<OrganigrammVerbindung> linien = new ArrayList<>();
        for (int i = 0; i < 1000; i++) {
            linien.add(linie("v-" + i, "k-" + i % 500, "k-" + (i + 1) % 500));
        }
        byte[] pdf = OrganigrammPdf.erzeuge(anzeige(OrganigrammFormat.A1, OrganigrammAusrichtung.QUER, 8, karten, linien), DESIGN, TAG);
        assertThat(text(pdf)).contains("Max 499");
        assertThat(pdf.length).isLessThan(2_000_000);
        assertThat(PdfDesignPruefung.enthaeltFarbe(pdf, LinienZeichner.FARBE)).isTrue();
    }

    @Test
    void linienMitDoppeltenUndGeradenPunkten() throws IOException {
        List<Punkt> punkte = List.of(new Punkt(50d, 50d), new Punkt(50d, 50d), new Punkt(50d, 60d), new Punkt(50d, 70d),
                new Punkt(50.1, 70d), new Punkt(90d, 70d), new Punkt(90d, 90d));
        assertThat(text(OrganigrammPdf.erzeuge(anzeige(OrganigrammFormat.A3, OrganigrammAusrichtung.QUER, 10, List.of(),
                List.of(new OrganigrammVerbindung("v-1", "a", "b", Seite.UNTEN, Seite.OBEN, Linie.GESTRICHELT, punkte))), DESIGN,
                TAG))).contains("Organigramm");
    }

    /** Muster zum Ansehen und Probedrucken, liegen danach in {@code target/organigramm-muster/}. */
    @Test
    @DisplayName("Beispiel-Organigramm mit 15 Dummy-Karten in A3 und A1")
    void muster() throws IOException {
        Path ordner = Files.createDirectories(Path.of("target", "organigramm-muster"));
        for (OrganigrammFormat format : List.of(OrganigrammFormat.A3, OrganigrammFormat.A1)) {
            OrganigrammAnzeige muster = muster(format);
            assertThat(OrganigrammPruefung.pruefe(muster.alsInhalt()).karten()).hasSize(15);
            byte[] pdf = OrganigrammPdf.erzeuge(muster, PdfDesign.aus("#500010", PdfDesignPruefung.testLogo(),
                    "Muster Metallbau GmbH"), TAG);
            Path datei = Files.write(ordner.resolve("organigramm-" + format + "-quer.pdf"), pdf);
            assertThat(datei).isNotEmptyFile();
        }
    }

    private static OrganigrammAnzeige muster(OrganigrammFormat format) {
        double z = format.faktor() / OrganigrammFormat.A3.faktor();
        List<OrganigrammKarteAnzeige> karten = new ArrayList<>();
        List<OrganigrammVerbindung> linien = new ArrayList<>();
        karten.add(person(mitStil(bei(mitarbeiter("chef", 1), 180 * z, 48 * z, 60 * z, 22 * z), Stil.KRAEFTIG), "Max Mustermann", "Geschäftsführer"));
        String[] abteilungen = { "Büro", "Werkstatt", "Montage", "Planung" };
        String[][] leute = { { "Erika Musterfrau", "Erik Beispiel" }, { "Moritz Muster", null, "Karl-Friedrich Mustermann-Beispielhausen" },
                { "Anna Beispiel", "Łukasz Muster", "Paul Muster" }, { "Mia Muster", "Tom Beispiel" } };
        String[] rollen = { "Buchhaltung", "Werkstattleiter", "Schweißer und stellvertretender Werkstattleiter" };
        for (int a = 0; a < abteilungen.length; a++) {
            double x = 20 + a * 98;
            OrganigrammKarte abteilung = mitStil(bei(abteilung("a-" + a, a + 1), x * z, 95 * z, 70 * z, 18 * z), Stil.HELL);
            karten.add(person(abteilung, abteilungen[a], null));
            linien.add(linie("va-" + a, "chef", "a-" + a, List.of(p(210 * z, 70 * z), p(210 * z, 82 * z),
                    p((x + 35) * z, 82 * z), p((x + 35) * z, 95 * z))));
            for (int i = 0; i < leute[a].length; i++) {
                double y = 125 + i * 30;
                OrganigrammKarte k = bei(mitarbeiter("m-" + a + "-" + i, 10L * a + i + 10), (x + 12) * z, y * z, 58 * z, 20 * z);
                boolean offen = leute[a][i] == null;
                karten.add(OrganigrammKarteAnzeige.aus(k, leute[a][i], rollen[i], null, offen, false));
                linien.add(new OrganigrammVerbindung("vm-" + a + "-" + i, "a-" + a, k.id(), Seite.LINKS, Seite.LINKS,
                        offen ? Linie.GESTRICHELT : Linie.DURCHGEZOGEN, List.of(p((x + 5) * z, 113 * z), p((x + 5) * z, (y + 10) * z),
                                p((x + 12) * z, (y + 10) * z))));
            }
        }
        return anzeige(format, OrganigrammAusrichtung.QUER, 10 * z, karten, linien);
    }

    private static Punkt p(double x, double y) {
        return new Punkt(x, y);
    }
}
