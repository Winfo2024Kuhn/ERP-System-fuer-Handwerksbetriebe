package org.example.kalkulationsprogramm.service.signatur;

import org.example.kalkulationsprogramm.dto.signatur.SignaturDaten;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.util.SignaturHtmlPruefung;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;

/**
 * Die eine Stelle, an der Signatur-HTML entsteht – für die Vorschau genauso wie für die echte Mail. Ohne Spring und
 * ohne Datenbank: Angaben rein, HTML raus. Alles läuft am Ende durch {@link SignaturHtmlPruefung}.
 */
public final class SignaturHtmlErzeuger {

    private SignaturHtmlErzeuger() {
    }

    /**
     * Fertige Signatur; leer, wenn die Angaben nichts ergeben.
     *
     * @throws UngueltigeEingabeException wenn das Ergebnis zu groß ist oder ein Bild nicht erlaubt ist
     */
    public static String fertig(SignaturDaten daten) {
        String html = SignaturAufbau.ausId(daten.vorlage()) == SignaturAufbau.EIGENES_HTML ? ausEigenemHtml(daten) : roh(daten);
        if (html.isBlank()) {
            return "";
        }
        try {
            return SignaturHtmlPruefung.bereinige(html);
        } catch (IllegalArgumentException e) {
            throw new UngueltigeEingabeException(e.getMessage());
        }
    }

    private static String ausEigenemHtml(SignaturDaten daten) {
        return daten.eigenesHtml().isBlank() ? "" : EigenesHtmlEinsetzer.setzeEin(
                EigenesHtmlPruefung.pruefe(daten.eigenesHtml()).html(), SignaturWerte.aus(daten));
    }

    /** Der gewählte fertige Aufbau als HTML mit Platzhaltern – Ausgangspunkt für eigenes HTML und für die KI. */
    public static String alsVorlage(SignaturDaten daten) {
        return EigenesHtmlPruefung.pruefe(aufbau(SignaturAufbau.ausId(daten.vorlage()), SignaturWerte.alsPlatzhalter(daten))).html();
    }

    /** HTML eines fertigen Aufbaus vor der Bereinigung. */
    static String roh(SignaturDaten daten) {
        return aufbau(SignaturAufbau.ausId(daten.vorlage()), SignaturWerte.aus(daten));
    }

    private static String aufbau(SignaturAufbau aufbau, SignaturWerte w) {
        return switch (aufbau) {
            case KLASSISCH_FOTO, EIGENES_HTML -> AufbauKlassischFoto.html(w);
            case MODERN_BALKEN -> AufbauModernBalken.html(w);
            case KOMPAKT -> AufbauKompakt.html(w);
            case BANNER -> AufbauBanner.html(w);
            case SCHLICHT -> AufbauSchlicht.html(w);
        };
    }

    /** Sieht der Empfänger etwas – Text oder ein Bild? */
    public static boolean hatInhalt(String html) {
        Element body = Jsoup.parseBodyFragment(html == null ? "" : html).body();
        return !body.text().replace('\u00a0', ' ').isBlank() || body.selectFirst("img[src]") != null;
    }
}
