package org.example.kalkulationsprogramm.controller;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Locale;

import org.springframework.http.ContentDisposition;
import org.springframework.http.MediaType;

/**
 * Gemeinsame Kopfzeilen für Dateien, die die Lieferanten-Controller ausliefern
 * (Dokument-Download in {@link LieferantDokumentAbrufController}, Bilder in
 * {@link LieferantBildController}).
 */
final class LieferantDateiAntwort {

    private LieferantDateiAntwort() {
    }

    /**
     * Typ für die Anzeige im Browser, allein aus der Endung der gespeicherten Datei – nie aus
     * {@code Files.probeContentType} (hängt vom Betriebssystem ab und kennt {@code .html}/{@code .svg}).
     * Nur Fotos und PDFs; alles andere ({@code null}) geht als Download raus, damit eine
     * hochgeladene SVG- oder HTML-Datei kein Skript im Ursprung des ERP ausführt.
     */
    static String sichererInlineTyp(Path path) {
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        int punkt = name.lastIndexOf('.');
        String endung = punkt < 0 ? "" : name.substring(punkt + 1);
        return switch (endung) {
            case "jpg", "jpeg" -> MediaType.IMAGE_JPEG_VALUE;
            case "png" -> MediaType.IMAGE_PNG_VALUE;
            case "gif" -> MediaType.IMAGE_GIF_VALUE;
            case "webp" -> "image/webp";
            case "heic" -> "image/heic";
            case "heif" -> "image/heif";
            case "pdf" -> MediaType.APPLICATION_PDF_VALUE;
            default -> null;
        };
    }

    /** Content-Type zum Inline-Typ; ohne sicheren Typ neutral als Download. */
    static String inhaltsTyp(String inlineTyp) {
        return inlineTyp != null ? inlineTyp : MediaType.APPLICATION_OCTET_STREAM_VALUE;
    }

    /** Inline nur für sichere Typen, sonst Download. */
    static String disposition(String inlineTyp, String dateiname) {
        return inlineTyp != null ? inlineDisposition(dateiname)
                : ContentDisposition.attachment()
                        .filename(dateiname, StandardCharsets.UTF_8)
                        .build()
                        .toString();
    }

    /**
     * Baut den {@code Content-Disposition}-Header für die Anzeige im Browser.
     *
     * <p>Ein Anführungszeichen im Dateinamen würde den Header sonst zerreißen, deshalb
     * die Kodierung über {@link ContentDisposition} – die kümmert sich zugleich um Umlaute,
     * die in Handy-Dateinamen regelmäßig vorkommen.</p>
     */
    static String inlineDisposition(String dateiname) {
        return ContentDisposition.inline()
                .filename(dateiname, StandardCharsets.UTF_8)
                .build()
                .toString();
    }
}
