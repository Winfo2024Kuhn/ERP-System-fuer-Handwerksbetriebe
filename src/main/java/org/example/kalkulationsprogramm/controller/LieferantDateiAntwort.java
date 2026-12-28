package org.example.kalkulationsprogramm.controller;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Locale;

import org.example.kalkulationsprogramm.domain.EmailAttachment;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.springframework.http.ContentDisposition;
import org.springframework.http.MediaType;

/**
 * Gemeinsame Kopfzeilen für Dateien, die die Lieferanten-Controller ausliefern
 * (Dokument-Download in {@link LieferantDokumentAbrufController} und
 * {@link LieferantDokumentController}, Bilder in {@link LieferantBildController}).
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

    /**
     * Bestimmt den MIME-Typ eines Dokuments aus den eigenen Daten.
     *
     * <p>Bewusst <b>nicht</b> ueber {@code Files.probeContentType}: Das fragt unter
     * Windows die Registry und unter Linux {@code /etc/mime.types}. Fehlt dort der
     * Eintrag, kommt {@code null} zurueck - dann faellt jedes PDF und jedes Bild
     * aus der Inline-Whitelist und die Vorschau im ERP bricht weg, je nachdem, auf
     * welcher Maschine die Anwendung laeuft.
     *
     * <p>Erste Quelle ist der beim Empfang gespeicherte Typ des E-Mail-Anhangs.
     * Fehlt er - etwa bei manuell hochgeladenen Dateien -, entscheidet die
     * Dateiendung, wie in {@code ArtikelDokumentService.ermittleContentType}.
     *
     * <p>Der Wert stammt aus einer fremden E-Mail und ist damit nicht
     * vertrauenswuerdig. Gefaehrlich wird er dadurch nicht: Er muss die Whitelist
     * in {@link LieferantDokumentController#downloadDokument} passieren, und mit
     * {@code nosniff} zeigt der Browser die Datei genau als den angegebenen Typ an -
     * eine als PDF deklarierte SVG-Datei wird also nicht als Markup ausgefuehrt,
     * sondern gar nicht dargestellt.
     *
     * @return der MIME-Typ in Kleinschreibung, oder {@code null} wenn unbekannt
     */
    static String ermittleMimeTyp(LieferantDokument dokument, String dateiname) {
        EmailAttachment anhang = dokument.getAttachment();
        String gespeichert = anhang != null ? anhang.getMimeType() : null;
        if (gespeichert != null && !gespeichert.isBlank()) {
            // "application/pdf; charset=binary" - Parameter abschneiden, sonst
            // trifft kein Whitelist-Eintrag.
            int semikolon = gespeichert.indexOf(';');
            String typ = (semikolon < 0 ? gespeichert : gespeichert.substring(0, semikolon)).trim();
            if (!typ.isEmpty()) {
                return typ.toLowerCase(Locale.ROOT);
            }
        }
        return ausEndung(dateiname);
    }

    /** MIME-Typ aus der Dateiendung; {@code null}, wenn die Endung nichts hergibt. */
    private static String ausEndung(String dateiname) {
        if (dateiname == null) {
            return null;
        }
        int punkt = dateiname.lastIndexOf('.');
        if (punkt < 0 || punkt == dateiname.length() - 1) {
            return null;
        }
        return switch (dateiname.substring(punkt + 1).toLowerCase(Locale.ROOT)) {
            case "pdf" -> MediaType.APPLICATION_PDF_VALUE;
            case "png" -> MediaType.IMAGE_PNG_VALUE;
            case "jpg", "jpeg" -> MediaType.IMAGE_JPEG_VALUE;
            case "webp" -> "image/webp";
            case "heic" -> "image/heic";
            case "heif" -> "image/heif";
            // Alles andere - auch .svg und .html - faellt aus der Whitelist und
            // wird als Download ausgeliefert.
            default -> null;
        };
    }
}
