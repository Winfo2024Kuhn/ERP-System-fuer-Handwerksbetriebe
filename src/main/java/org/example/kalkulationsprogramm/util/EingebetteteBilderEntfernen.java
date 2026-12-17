package org.example.kalkulationsprogramm.util;

import java.util.Locale;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.parser.Parser;

/**
 * Entfernt eingebettete Bilder ({@code <img src="cid:…">}) aus dem HTML einer E-Mail für die
 * Anzeige im E-Mail-Center.
 *
 * <p>Inline-Anhänge werden nicht im Mailtext gezeigt, sondern wie jeder andere Anhang in der
 * Anhangsliste (die Anhänge selbst bleiben unverändert im DTO, samt {@code inline} und
 * {@code contentId}). Anlass: Handy-Mails schicken Fotos oft als {@code inline}, ohne sie im
 * HTML zu verwenden – die Ansicht zeigte dann nichts, die Liste aber „5 Anhänge“. Externe und
 * {@code data:}-Bilder sowie das übrige HTML bleiben unverändert.
 *
 * <p>Nur für die Anzeige empfangener und gesendeter Mails. Der Versand eigener Mails mit
 * Firmenlogo ({@code org.example.email.EingebetteteBilder}) und die Signatur-Vorschau
 * ({@link InlineAttachmentUtil}) sind davon nicht betroffen.
 */
public final class EingebetteteBilderEntfernen {

    private static final String CID_PRAEFIX = "cid:";

    private EingebetteteBilderEntfernen() {
    }

    /**
     * Liefert das HTML ohne {@code <img>}-Elemente, deren {@code src} (nach Leerraum, Groß-/
     * Kleinschreibung egal) mit {@code cid:} beginnt. Ohne solche Bilder kommt dieselbe
     * Zeichenkette unverändert zurück; {@code null} und leerer Text ebenso.
     */
    public static String entferne(String html) {
        if (html == null || html.isBlank()) {
            return html;
        }
        Document doc = Jsoup.parse(html, "", Parser.htmlParser());
        doc.outputSettings().prettyPrint(false);
        boolean entfernt = false;
        for (Element img : doc.select("img[src]")) {
            if (istEingebettet(img.attr("src"))) {
                img.remove();
                entfernt = true;
            }
        }
        if (!entfernt) {
            return html;
        }
        // Styles im Kopf (typisch bei Newslettern) nicht verlieren.
        return doc.head().childrenSize() > 0 ? doc.outerHtml() : doc.body().html();
    }

    private static boolean istEingebettet(String src) {
        return src.strip().toLowerCase(Locale.ROOT).startsWith(CID_PRAEFIX);
    }
}
