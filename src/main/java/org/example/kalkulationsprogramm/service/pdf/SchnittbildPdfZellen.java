package org.example.kalkulationsprogramm.service.pdf;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.repository.SchnittbilderRepository;
import org.example.kalkulationsprogramm.service.DateiSpeicherService;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.Image;
import org.openpdf.text.Paragraph;
import org.openpdf.text.pdf.PdfPCell;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tabellenzelle „Form“ mit dem Schnittbild-Symbol, gemeinsam für Bestell-PDF und Stückliste.
 *
 * <p>Die Symbole bleiben je Form im Speicher, bis das Programm neu startet – auch das Ergebnis
 * „kein Bild“. Ein nachträglich hinterlegtes oder geändertes Schnittbild erscheint also erst
 * nach einem Neustart. Der Cache wächst nur mit der Zahl der verschiedenen Formen. Er ist für
 * gleichzeitige Aufrufe sicher; zwei gleichzeitige erste Aufrufe laden dasselbe Bild
 * höchstens doppelt.</p>
 */
@Component
@RequiredArgsConstructor
public class SchnittbildPdfZellen {

    /** Merker im Cache für „kein Bild vorhanden“ ({@link ConcurrentHashMap} kennt kein {@code null}). */
    private static final byte[] NO_IMAGE = new byte[0];

    private final SchnittbilderRepository schnittbilderRepository;
    private final DateiSpeicherService dateiSpeicherService;

    private final Map<String, byte[]> schnittbildIconCache = new ConcurrentHashMap<>();

    /**
     * Symbol mit „Form X“ darunter. Ohne (lesbares) Bild steht nur „Form X“ in der Zelle, ohne
     * Form bleibt sie leer.
     */
    public PdfPCell zelle(String form, Font font, Color bg) {
        if (form == null || form.isBlank()) {
            return PdfBerichtBausteine.schlichteZelle("", font, bg);
        }
        byte[] bytes = loadSchnittbildIcon(form);
        if (bytes == null) {
            return PdfBerichtBausteine.schlichteZelle("Form " + form, font, bg);
        }
        try {
            Image icon = Image.getInstance(bytes);
            icon.scaleToFit(26f, 26f);
            icon.setAlignment(Element.ALIGN_CENTER);
            PdfPCell cell = new PdfPCell();
            cell.setBackgroundColor(bg);
            cell.setHorizontalAlignment(Element.ALIGN_CENTER);
            cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
            cell.setPadding(2f);
            cell.addElement(icon);
            Paragraph label = new Paragraph("Form " + form, PdfBerichtBausteine.schrift(6, Font.NORMAL, Color.BLACK));
            label.setAlignment(Element.ALIGN_CENTER);
            cell.addElement(label);
            return cell;
        } catch (Exception e) {
            return PdfBerichtBausteine.schlichteZelle("Form " + form, font, bg);
        }
    }

    private byte[] loadSchnittbildIcon(String form) {
        byte[] cached = schnittbildIconCache.get(form);
        if (cached != null) {
            return cached == NO_IMAGE ? null : cached;
        }
        byte[] loaded = fetchSchnittbildIcon(form);
        schnittbildIconCache.put(form, loaded != null ? loaded : NO_IMAGE);
        return loaded;
    }

    private byte[] fetchSchnittbildIcon(String form) {
        try {
            var entity = schnittbilderRepository.findByForm(form);
            if (entity == null) {
                return null;
            }
            String name = extractFilename(entity.getBildUrlSchnittbild());
            if (name == null) {
                return null;
            }
            var resource = dateiSpeicherService.ladeBildAlsResource(name);
            try (var in = resource.getInputStream()) {
                return in.readAllBytes();
            }
        } catch (Exception ignored) {
            return null;
        }
    }

    /** Dateiname aus der gespeicherten Bild-Adresse, ohne Ordner und ohne {@code ?…}-Anhang. */
    private static String extractFilename(String url) {
        if (url == null || url.isBlank()) {
            return null;
        }
        String cleaned = url;
        int queryIdx = cleaned.indexOf('?');
        if (queryIdx >= 0) {
            cleaned = cleaned.substring(0, queryIdx);
        }
        String name = cleaned.substring(cleaned.lastIndexOf('/') + 1);
        return name.isBlank() ? null : name;
    }
}
