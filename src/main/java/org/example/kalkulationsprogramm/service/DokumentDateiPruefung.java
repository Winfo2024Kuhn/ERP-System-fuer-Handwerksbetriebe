package org.example.kalkulationsprogramm.service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.springframework.web.multipart.MultipartFile;

/**
 * Prüft Dateien, die das Büro als Lieferanten-Dokument hochlädt: PDF, XML, JPG oder PNG. Es zählen Endung und
 * Dateianfang; der vom Browser gemeldete Typ ist je nach Gerät leer oder falsch und entscheidet nichts.
 */
public final class DokumentDateiPruefung {

    /** Obergrenze für „Rechnung hochladen“ in der Bestellübersicht, wie beim Belegscanner. */
    public static final long HOECHSTENS_25_MB = 25L * 1024 * 1024;

    private static final Set<String> ENDUNGEN = Set.of(".pdf", ".xml", ".jpg", ".jpeg", ".png");
    private static final String FALSCHE_DATEI = "Diese Datei passt nicht. Bitte nimm ein PDF, ein Foto (JPG oder PNG) "
            + "oder eine E-Rechnung (XML).";
    /** Länger als jeder Name, den ein Betriebssystem zulässt: kein normaler Upload. */
    private static final int MAX_NAME = 255;
    /** So weit darf die PDF-Kennung laut PDF-Standard hinter dem Dateianfang stehen. */
    private static final int ANFANG_BYTES = 1024;

    private DokumentDateiPruefung() {
    }

    /**
     * @return der bereinigte Dateiname mit erlaubter Endung, ohne Pfadanteile
     * @throws UngueltigeEingabeException bei fehlender, leerer oder nicht erlaubter Datei
     */
    public static String pruefe(MultipartFile datei) {
        if (datei == null || datei.isEmpty()) {
            throw new UngueltigeEingabeException("Die Datei fehlt oder ist leer. Bitte wähle sie noch einmal aus.");
        }
        String roh = datei.getOriginalFilename();
        String name = roh == null || roh.length() > MAX_NAME ? null : LieferantDateiablage.bereinigterDateiname(roh, null);
        if (name == null) {
            throw new UngueltigeEingabeException("Der Dateiname ist ungültig. Bitte benenne die Datei um.");
        }
        String endung = endung(name);
        if (name.startsWith(".") || endung.isEmpty() || !inhaltPasst(datei, endung)) {
            throw new UngueltigeEingabeException(FALSCHE_DATEI);
        }
        return name;
    }

    /** Wie {@link #pruefe(MultipartFile)}, zusätzlich mit Obergrenze. */
    public static void pruefeBis25Mb(MultipartFile datei) {
        if (datei != null && datei.getSize() > HOECHSTENS_25_MB) {
            throw new UngueltigeEingabeException("Die Datei ist zu groß (höchstens 25 MB).");
        }
        pruefe(datei);
    }

    /**
     * Erlaubte Endung des Namens mit Punkt in Kleinbuchstaben, sonst leer. Der Wert kommt aus der festen Liste und
     * nie aus dem Namen selbst, darf also in einen Pfad.
     */
    static String endung(String name) {
        String klein = name.toLowerCase(Locale.ROOT);
        for (String erlaubt : ENDUNGEN) {
            if (klein.endsWith(erlaubt)) {
                return erlaubt;
            }
        }
        return "";
    }

    private static boolean inhaltPasst(MultipartFile datei, String endung) {
        // ISO-8859-1: jedes Byte wird genau ein Zeichen
        String anfang;
        try (InputStream eingabe = datei.getInputStream()) {
            anfang = new String(eingabe.readNBytes(ANFANG_BYTES), StandardCharsets.ISO_8859_1);
        } catch (IOException e) {
            return false;
        }
        return switch (endung) {
            case ".pdf" -> anfang.contains("%PDF-");
            case ".png" -> anfang.startsWith("\u0089PNG");
            case ".xml" -> beginntMitTag(anfang);
            default -> anfang.startsWith("\u00FF\u00D8\u00FF");
        };
    }

    /** Vor dem ersten „<“ dürfen nur Leerraum und die Kennung für UTF-8 oder UTF-16 stehen. */
    private static boolean beginntMitTag(String anfang) {
        for (int i = 0; i < anfang.length(); i++) {
            char zeichen = anfang.charAt(i);
            if (zeichen == '<') {
                return true;
            }
            if ("\u00EF\u00BB\u00BF\u00FF\u00FE\u0000 \t\r\n".indexOf(zeichen) < 0) {
                return false;
            }
        }
        return false;
    }
}
