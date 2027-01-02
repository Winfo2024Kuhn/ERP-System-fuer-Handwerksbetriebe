package org.example.kalkulationsprogramm.service.dokumentanalyse;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.service.LieferantDokumentDateiService;
import org.example.kalkulationsprogramm.service.ZugferdExtractorService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** Welche Datei das Auslesen öffnet und ob es sie öffnen darf: Ablage immer, Temp-Ordner nur auf Wunsch. */
@Slf4j
@Component
@RequiredArgsConstructor
public class AnalyseDateiZugriff {

    private final LieferantDokumentDateiService dokumentDateiService;

    /** Datei, die ausgelesen wird, samt dem Namen, nach dem sich der Leseweg richtet. */
    public record Quelle(Path pfad, String dateiname) {
    }

    /**
     * Die Datei eines gespeicherten Belegs.
     *
     * @param explicitPath ausdrücklich übergebene Datei statt der abgelegten, sonst {@code null}
     * @return {@code null}, wenn es nichts Auslesbares gibt
     */
    public Quelle findeQuelle(LieferantDokument dokument, Path explicitPath) {
        // E-Rechnung: Ausgelesen wird immer die Original-XML. Die daraus erzeugte Lesefassung
        // ist nur die Anzeige und geht nie in die Analyse (kein ZUGFeRD-Versuch, keine KI).
        Path originalXml = explicitPath != null ? null
                : dokumentDateiService.findeOriginalXml(dokument).orElse(null);
        if (explicitPath == null && originalXml == null && dokument.isLesefassung()) {
            log.warn("Original-XML fehlt für Dokument {} – die Lesefassung wird nicht ausgelesen",
                    dokument.getId());
            return null;
        }
        Path dateiPfad = explicitPath != null ? explicitPath
                : originalXml != null ? originalXml
                : dokumentDateiService.findeDatei(dokument).orElse(null);
        if (dateiPfad == null) {
            log.warn("Konnte Datei nicht finden für Dokument {}", dokument.getId());
            return null;
        }
        dateiPfad = validiereAnalyseDateiPfad(dateiPfad, explicitPath != null);

        String dateiname = originalXml != null ? "e-rechnung.xml" : dokument.getEffektiverDateiname();
        return new Quelle(dateiPfad, dateiname);
    }

    public String leseXmlDateiSicher(Path dateiPfad, boolean tempDateienErlaubt) throws IOException {
        Path sichererPfad = validiereAnalyseDateiPfad(dateiPfad, tempDateienErlaubt);
        // Zeichensatz aus BOM bzw. XML-Deklaration – XRechnungen kommen auch als ISO-8859-1.
        return ZugferdExtractorService.dekodiereXml(Files.readAllBytes(sichererPfad));
    }

    public Path validiereAnalyseDateiPfad(Path dateiPfad, boolean tempDateienErlaubt) {
        Path normalizedPath = dateiPfad.toAbsolutePath().normalize();

        boolean erlaubterPfad = dokumentDateiService.liegtInAblage(normalizedPath);
        if (!erlaubterPfad && tempDateienErlaubt) {
            Path tempRoot = Path.of(System.getProperty("java.io.tmpdir")).toAbsolutePath().normalize();
            erlaubterPfad = normalizedPath.startsWith(tempRoot);
        }

        // Kein Pfad in den Meldungen: gespeicherte Dateinamen tragen Namen aus den Rechnungen (DSGVO).
        if (!erlaubterPfad) {
            throw new SecurityException("Dateizugriff außerhalb der erlaubten Verzeichnisse");
        }

        if (!Files.isRegularFile(normalizedPath) || !Files.isReadable(normalizedPath)) {
            throw new IllegalArgumentException("Datei ist nicht lesbar oder existiert nicht");
        }

        return normalizedPath;
    }

    /** Dateityp für die KI aus der Endung; Unbekanntes gilt als PDF. */
    public static String mimeTyp(String filename) {
        if (filename == null)
            return "application/pdf";
        String lower = filename.toLowerCase();
        if (lower.endsWith(".pdf"))
            return "application/pdf";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg"))
            return "image/jpeg";
        if (lower.endsWith(".png"))
            return "image/png";
        return "application/pdf";
    }
}
