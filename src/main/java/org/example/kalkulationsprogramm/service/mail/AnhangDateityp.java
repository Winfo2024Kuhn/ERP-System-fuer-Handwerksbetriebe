package org.example.kalkulationsprogramm.service.mail;

import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;

/**
 * Welcher Dateityp (MIME-Typ) für einen Mail-Anhang gespeichert und verschickt wird – die eine Quelle
 * für Entwürfe und alle Versandwege.
 *
 * <p>Der Typ, den der Browser mitschickt, ist eine reine Client-Angabe: Projekt-Dateien tragen den beim
 * Hochladen geratenen Typ ({@code application/x-pdf}, {@code binary/octet-stream},
 * {@code application/pdf; name=…}), Anhänge von Eingangsmails den rohen Typ ihres Mail-Teils. Er bringt
 * keine Sicherheit und lehnt deshalb keine Datei ab. Das Sicherheits-Tor beim Entwurf sind
 * Endungs-Positivliste, Sperrliste und die Erkennung ausführbarer Inhalte ({@code EmailDraftService}).</p>
 *
 * <p>Aufrufer: {@code EmailDraftService} (Entwurfs-Anhänge), {@link VersandAnhang} (Senden, Antworten,
 * Weiterleiten im E-Mail-Center und Lieferanten-Mail) und {@code AusgangsmailService} (gespeicherte
 * Anhänge gesendeter Mails, die später weitergeleitet werden können).</p>
 *
 * <p>Gespeichert wird nur ein Typ aus {@link #ERLAUBTE_TYPEN} oder {@code application/octet-stream}:
 * Die Endung gewinnt (Spring {@link MediaTypeFactory} plus {@link #ERGAENZUNGEN} für Endungen, die Spring
 * nicht oder mit einem nicht erlaubten Typ kennt). Nur wenn die Endung keinen erlaubten Typ hergibt
 * (z. B. {@code .dwt}), wird der bereinigte Client-Typ übernommen, sofern er erlaubt ist. So passt der
 * gespeicherte Typ immer zur Datei – das Frontend baut die Datei beim Wiederöffnen mit diesem Typ neu,
 * ein {@code .pdf} mit Client-Typ {@code image/png} ginge sonst als Bild hinaus. Aktive Inhalte wie
 * {@code text/html} oder {@code image/svg+xml} werden nie gespeichert.</p>
 */
public final class AnhangDateityp {

    static final String NEUTRAL = MediaType.APPLICATION_OCTET_STREAM_VALUE;

    /** Typen, die ein Mail-Anhang tragen darf (ohne Parameter, klein). */
    static final Set<String> ERLAUBTE_TYPEN = Set.of(
            "application/pdf", "text/plain", "text/csv", "text/xml", "application/xml", "application/json",
            "application/rtf", "text/rtf", "message/rfc822", "application/vnd.ms-outlook", "text/calendar", "text/vcard",
            "image/jpeg", "image/png", "image/gif", "image/webp", "image/bmp", "image/tiff", "image/heic", "image/heif",
            "application/msword", "application/vnd.ms-excel", "application/vnd.ms-powerpoint",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "application/vnd.oasis.opendocument.text", "application/vnd.oasis.opendocument.spreadsheet", "application/vnd.oasis.opendocument.presentation",
            "application/zip", "application/x-zip-compressed", "application/x-7z-compressed", "application/vnd.rar", "application/x-rar-compressed", "application/gzip", "application/x-gzip", "application/x-tar",
            "application/acad", "application/x-acad", "application/x-autocad", "application/dwg", "application/x-dwg", "image/vnd.dwg", "image/x-dwg", "image/vnd.dxf", "image/x-dxf", "application/dxf", "application/x-dxf",
            "application/step", "model/step", "model/iges", "model/stl", "model/obj", "application/x-step", "application/x-iges");

    /** Endungen, die Spring nicht oder nur mit einem nicht erlaubten Typ kennt. */
    private static final Map<String, String> ERGAENZUNGEN = Map.of(
            "msg", "application/vnd.ms-outlook",
            "heic", "image/heic",
            "heif", "image/heif",
            "vcf", "text/vcard",
            "gz", "application/gzip",
            "stp", "application/step",
            "step", "application/step",
            "stl", "model/stl",
            "obj", "model/obj");

    private AnhangDateityp() {
    }

    /**
     * @param dateiname bereinigter Dateiname (beim Entwurf mit bereits geprüfter Endung)
     * @param clientTyp vom Client gemeldeter Typ, darf {@code null}, leer oder Unsinn sein
     * @return ein Typ aus {@link #ERLAUBTE_TYPEN} oder {@code application/octet-stream}
     */
    public static String fuer(String dateiname, String clientTyp) {
        String ausEndung = ausEndung(dateiname);
        if (!NEUTRAL.equals(ausEndung)) {
            return ausEndung;
        }
        String bereinigt = bereinige(clientTyp);
        return ERLAUBTE_TYPEN.contains(bereinigt) ? bereinigt : NEUTRAL;
    }

    private static String bereinige(String typ) {
        if (typ == null) {
            return "";
        }
        int semikolon = typ.indexOf(';');
        return (semikolon < 0 ? typ : typ.substring(0, semikolon)).strip().toLowerCase(Locale.ROOT);
    }

    private static String ausEndung(String dateiname) {
        int punkt = dateiname == null ? -1 : dateiname.lastIndexOf('.');
        if (punkt < 0 || punkt == dateiname.length() - 1) {
            return NEUTRAL;
        }
        String endung = dateiname.substring(punkt + 1).toLowerCase(Locale.ROOT);
        String ergaenzt = ERGAENZUNGEN.get(endung);
        if (ergaenzt != null) {
            return ergaenzt;
        }
        return MediaTypeFactory.getMediaType("x." + endung)
                .map(typ -> (typ.getType() + "/" + typ.getSubtype()).toLowerCase(Locale.ROOT))
                .filter(ERLAUBTE_TYPEN::contains)
                .orElse(NEUTRAL);
    }
}
