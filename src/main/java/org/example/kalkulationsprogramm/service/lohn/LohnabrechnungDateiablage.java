package org.example.kalkulationsprogramm.service.lohn;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

/**
 * Ablage der Lohnabrechnungs-PDFs im Lohnabrechnungs-Ordner ({@code file.lohnabrechnung-dir}):
 * immer unter einem neuen UUID-Namen, nie unter dem Namen, den Browser oder E-Mail mitbringen.
 * Gemeinsam genutzt vom Import aus Steuerberater-Mails und vom Nachtragen von Hand.
 */
@Slf4j
@Component
public class LohnabrechnungDateiablage {

    private static final byte[] PDF_ANFANG = "%PDF-".getBytes(StandardCharsets.US_ASCII);

    private final Path basis;

    public LohnabrechnungDateiablage(@Value("${file.lohnabrechnung-dir:uploads/lohnabrechnungen}") String ordner) {
        this.basis = Path.of(ordner).toAbsolutePath().normalize();
    }

    /** Speichert die PDF und liefert den gespeicherten Dateinamen ({@code <uuid>.pdf}). */
    public String speichere(byte[] pdf) throws IOException {
        Files.createDirectories(basis);
        String name = UUID.randomUUID() + ".pdf";
        Path ziel = basis.resolve(name).normalize();
        if (!ziel.startsWith(basis)) {
            throw new IOException("Ungültiger Ablagepfad");
        }
        Files.write(ziel, pdf);
        return name;
    }

    /** Wie {@link #speichere}, wirft aber ungeprüft – für Aufrufer ohne IOException in der Signatur. */
    public String speichereOderWirf(byte[] pdf) {
        try {
            return speichere(pdf);
        } catch (IOException e) {
            throw new UncheckedIOException("Lohnabrechnungs-PDF konnte nicht gespeichert werden", e);
        }
    }

    /** Löscht eine abgelegte PDF; Namen, die aus dem Ordner herausführen, werden ignoriert. */
    public void loesche(String gespeicherterName) {
        if (gespeicherterName == null || gespeicherterName.isBlank()) {
            return;
        }
        try {
            Path datei = basis.resolve(gespeicherterName).normalize();
            if (datei.startsWith(basis) && !datei.equals(basis)) {
                Files.deleteIfExists(datei);
            }
        } catch (IOException | RuntimeException e) {
            log.warn("[Lohnabrechnung] Alte PDF konnte nicht gelöscht werden: {}", e.getMessage());
        }
    }

    /** Beginnt der Inhalt wie eine PDF ({@code %PDF-})? Prüft den Inhalt, nicht Endung oder Content-Type. */
    public static boolean istPdf(byte[] inhalt) {
        return inhalt != null && inhalt.length >= PDF_ANFANG.length
                && Arrays.equals(inhalt, 0, PDF_ANFANG.length, PDF_ANFANG, 0, PDF_ANFANG.length);
    }

    /**
     * Anzeigename aus dem Dateinamen des Browsers: ohne Pfad, ohne Steuerzeichen und ohne
     * Zeichen, die in Dateinamen verboten sind. Nur als Anzeige gespeichert, nie als Pfad benutzt.
     *
     * @return {@code null} bei leerem Namen
     */
    public static String bereinigterName(String original) {
        if (original == null || original.isBlank()) {
            return null;
        }
        String ohneSteuerzeichen = original.replaceAll("\\p{Cntrl}", "_").replace('\\', '/');
        Path dateiname = Path.of(ohneSteuerzeichen).getFileName();
        if (dateiname == null) {
            return null;
        }
        String name = dateiname.toString().replaceAll("[\\\\/:*?\"<>|]", "_").trim();
        return name.isEmpty() ? null : name;
    }
}
