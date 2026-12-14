package org.example.kalkulationsprogramm.service.mail;

import java.io.IOException;

import org.example.email.EmailService;
import org.springframework.web.multipart.MultipartFile;

/**
 * Baut einen Anhang für eine ausgehende Mail: Dateiname ohne Pfad und verbotene Zeichen, Dateityp nur
 * über {@link AnhangDateityp}.
 *
 * <p>Der Typ, den der Browser, ein hochgeladenes Projekt-Dokument oder eine Eingangsmail mitbringt,
 * geht nie ungefiltert an den Empfänger – sonst kommt dort {@code application/x-pdf; name=…},
 * {@code binary/octet-stream} oder {@code text/html} an. Alle Versandwege (E-Mail-Center: Senden,
 * Antworten, Weiterleiten; Lieferanten-Mail) und das Speichern gesendeter Anhänge nutzen diese Klasse.
 * Das Paket {@code org.example.email} kennt sie bewusst nicht; bereinigt wird beim Aufrufer.</p>
 */
public final class VersandAnhang {

    /** Name, wenn der Client keinen oder nur einen Pfad ohne Dateinamen schickt. */
    public static final String RUECKFALL_NAME = "attachment";

    private VersandAnhang() {
    }

    /** Hochgeladene Datei als Anhang mit bereinigtem Namen und Typ. */
    public static EmailService.Attachment aus(MultipartFile datei) throws IOException {
        return aus(datei.getBytes(), datei.getOriginalFilename(), datei.getContentType());
    }

    /**
     * @param rohName   ungeprüfter Dateiname, darf Pfadanteile enthalten oder {@code null} sein
     * @param clientTyp gemeldeter oder gespeicherter Typ, darf {@code null} oder Unsinn sein
     */
    public static EmailService.Attachment aus(byte[] daten, String rohName, String clientTyp) {
        String name = sichererName(rohName, RUECKFALL_NAME);
        return new EmailService.Attachment(daten, name, AnhangDateityp.fuer(name, clientTyp));
    }

    /**
     * Dateiname ohne Pfadanteile ({@code /} und {@code \}) und ohne Zeichen, die in Dateinamen verboten
     * sind (auch das Null-Zeichen); leer oder {@code null} ergibt {@code rueckfall}.
     */
    public static String sichererName(String rohName, String rueckfall) {
        if (rohName == null || rohName.isBlank()) {
            return rueckfall;
        }
        String name = rohName.substring(Math.max(rohName.lastIndexOf('/'), rohName.lastIndexOf('\\')) + 1);
        return name.isBlank() ? rueckfall : name.replaceAll("[\\\\/:*?\"<>|\\x00]", "_");
    }
}
