package org.example.kalkulationsprogramm.service.pdf;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdfwriter.compress.CompressParameters;
import org.apache.pdfbox.pdmodel.common.PDMetadata;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;

/**
 * Echte kleine PDFs für Tests. Seite {@code i} (1-basiert) ist {@code 100 + i} Punkte breit – so
 * lässt sich an einer zugeschnittenen PDF ablesen, welche Seiten darin stehen.
 */
public final class TestPdfs {

    private TestPdfs() {
    }

    /** PDF mit {@code seiten} leeren Seiten. */
    public static byte[] mitSeiten(int seiten) {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (int i = 1; i <= seiten; i++) {
                doc.addPage(new PDPage(new PDRectangle(100 + i, 200)));
            }
            doc.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Zweiseitige PDF, deren Seitenbaum keine Seiten mehr nennt ({@code /Kids} umbenannt): PDFBox öffnet
     * sie und zählt zwei Seiten, wirft beim Zugriff auf eine Seite aber eine {@link IllegalStateException}.
     */
    public static byte[] mitKaputtemSeitenbaum() {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            doc.addPage(new PDPage(new PDRectangle(101, 200)));
            doc.addPage(new PDPage(new PDRectangle(102, 200)));
            doc.save(out, CompressParameters.NO_COMPRESSION);
            String text = out.toString(StandardCharsets.ISO_8859_1);
            // Gleich lang ersetzen, damit die Byte-Positionen der xref-Tabelle stimmen.
            String kaputt = text.replace("/Kids [3 0 R 4 0 R]", "/Kidz [3 0 R 4 0 R]");
            if (kaputt.equals(text)) {
                throw new IllegalStateException("Seitenbaum nicht gefunden – PDFBox schreibt anders als erwartet");
            }
            return kaputt.getBytes(StandardCharsets.ISO_8859_1);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Gültige einseitige PDF von mindestens {@code bytes} Größe (unkomprimierter Füll-Stream), für
     * Größengrenzen.
     */
    public static byte[] mitMindestgroesse(int bytes) {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage seite = new PDPage(new PDRectangle(101, 200));
            seite.setMetadata(new PDMetadata(doc, new ByteArrayInputStream(new byte[bytes])));
            doc.addPage(seite);
            doc.save(out, CompressParameters.NO_COMPRESSION);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** PDF, die sich nur mit Passwort öffnen lässt. */
    public static byte[] mitPasswort() {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            doc.addPage(new PDPage());
            StandardProtectionPolicy schutz = new StandardProtectionPolicy("geheim-besitzer", "geheim",
                    new AccessPermission());
            schutz.setEncryptionKeyLength(128);
            doc.protect(schutz);
            doc.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Die Seiten einer PDF als 1-basierte Nummern der Ursprungs-PDF (aus der Seitenbreite). */
    public static List<Integer> seitenNummern(byte[] pdf) {
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            List<Integer> nummern = new ArrayList<>();
            for (PDPage seite : doc.getPages()) {
                nummern.add(Math.round(seite.getMediaBox().getWidth()) - 100);
            }
            return nummern;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
