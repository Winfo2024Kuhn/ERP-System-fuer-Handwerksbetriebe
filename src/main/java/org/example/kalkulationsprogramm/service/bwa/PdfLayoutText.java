package org.example.kalkulationsprogramm.service.bwa;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.io.IOUtils;
import org.apache.pdfbox.io.RandomAccessReadBuffer;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Holt den Text einer PDF mit PDFBox so heraus, dass Spalten erhalten bleiben: Jedes Zeichen
 * steht an der Textspalte, die seiner Lage auf der Seite entspricht (wie {@code pdftotext -layout}).
 * Nur so lässt sich in einer Summen- und Saldenliste ein Betrag der Spalte „Monat“ oder
 * „kumuliert“ zuordnen ({@link SummenSaldenTextLeser}). Läuft nur auf dem eigenen Server.
 *
 * <p>Kaputte, verschlüsselte oder zu große PDFs ergeben leeren Text, nie eine Ausnahme.</p>
 */
public final class PdfLayoutText {

    /** Größer nimmt der Upload nicht an; Mail-Anhänge darüber werden nicht gelesen. */
    public static final long MAX_BYTES = 20L * 1024 * 1024;
    static final int MAX_SEITEN = 300;

    private PdfLayoutText() {
    }

    public static String lies(byte[] pdf) {
        if (pdf == null || pdf.length == 0 || pdf.length > MAX_BYTES) {
            return "";
        }
        try (PDDocument dokument = Loader.loadPDF(new RandomAccessReadBuffer(pdf), "", null, null,
                IOUtils.createTempFileOnlyStreamCache())) {
            if (dokument.isEncrypted() && !dokument.getCurrentAccessPermission().canExtractContent()) {
                return "";
            }
            Spaltentext stripper = new Spaltentext();
            stripper.setSortByPosition(true);
            stripper.setStartPage(1);
            stripper.setEndPage(Math.min(dokument.getNumberOfPages(), MAX_SEITEN));
            stripper.getText(dokument);
            return stripper.ergebnis.toString();
        } catch (IOException | RuntimeException e) {
            return "";
        }
    }

    /**
     * Sammelt die Wörter jeder Seite (die Worttrennung übernimmt PDFBox anhand der Schrift) und setzt
     * sie am Seitenende als Spaltentext zusammen: Jedes Wort endet an der Textspalte, die seinem
     * rechten Rand auf der Seite entspricht (rutscht nur nach rechts, wenn links kein Platz ist);
     * Wörter bleiben ganz.
     */
    private static final class Spaltentext extends PDFTextStripper {

        private record Wort(float x, float ende, float y, String text) {
        }

        private final StringBuilder ergebnis = new StringBuilder();
        private final List<Wort> woerter = new ArrayList<>();
        private final List<Float> zeichenbreiten = new ArrayList<>();
        private final List<Float> zeichenhoehen = new ArrayList<>();

        @Override
        protected void startPage(PDPage page) throws IOException {
            woerter.clear();
            zeichenbreiten.clear();
            zeichenhoehen.clear();
            super.startPage(page);
        }

        @Override
        protected void writeString(String text, List<TextPosition> textPositions) {
            if (text == null || text.isBlank() || textPositions.isEmpty()) {
                return;
            }
            TextPosition erstes = textPositions.getFirst();
            TextPosition letztes = textPositions.getLast();
            for (TextPosition t : textPositions) {
                zeichenbreiten.add(t.getWidthDirAdj());
                zeichenhoehen.add(t.getHeightDir());
            }
            woerter.add(new Wort(erstes.getXDirAdj(), letztes.getXDirAdj() + letztes.getWidthDirAdj(),
                    erstes.getYDirAdj(), text.strip()));
        }

        @Override
        protected void endPage(PDPage page) throws IOException {
            schreibeSeite();
            super.endPage(page);
        }

        private void schreibeSeite() {
            if (woerter.isEmpty()) {
                return;
            }
            float einheit = Math.max(1f, median(zeichenbreiten, 5f));
            float hoehe = Math.max(1f, median(zeichenhoehen, 8f));
            List<Wort> sortiert = new ArrayList<>(woerter);
            sortiert.sort(Comparator.comparing(Wort::y).thenComparing(Wort::x));
            List<Wort> zeile = new ArrayList<>();
            float zeilenY = sortiert.getFirst().y();
            for (Wort w : sortiert) {
                if (Math.abs(w.y() - zeilenY) > hoehe / 2) {
                    schreibeZeile(zeile, einheit);
                    zeile.clear();
                    zeilenY = w.y();
                }
                zeile.add(w);
            }
            schreibeZeile(zeile, einheit);
            ergebnis.append('\n');
        }

        private void schreibeZeile(List<Wort> zeile, float einheit) {
            zeile.sort(Comparator.comparing(Wort::x));
            StringBuilder text = new StringBuilder();
            for (Wort w : zeile) {
                // Am rechten Rand ausrichten: Beträge und Spaltenköpfe stehen in DATEV-Listen rechtsbündig,
                // so liegen ihre Enden im Text auf derselben Spalte – egal wie lang die Zahl ist.
                int spalte = Math.max(0, Math.round(w.ende() / einheit) - w.text().length());
                while (text.length() < spalte) {
                    text.append(' ');
                }
                if (!text.isEmpty() && text.charAt(text.length() - 1) != ' ') {
                    text.append(' ');
                }
                text.append(w.text());
            }
            ergebnis.append(text).append('\n');
        }

        private static float median(List<Float> werte, float ersatz) {
            List<Float> positiv = werte.stream().filter(w -> w > 0).sorted().toList();
            return positiv.isEmpty() ? ersatz : positiv.get(positiv.size() / 2);
        }
    }
}
