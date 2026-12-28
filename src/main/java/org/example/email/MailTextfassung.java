package org.example.email;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.Set;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;
import org.jsoup.select.NodeFilter;

/**
 * Macht aus dem HTML einer Mail die Textfassung für den {@code text/plain}-Teil: derselbe Inhalt, lesbar ohne HTML.
 *
 * <ul>
 *   <li>Absätze, Listen und Tabellenzeilen stehen in eigenen Zeilen, Zellen trennt {@code " | "}.</li>
 *   <li>Links werden zu „Linktext: Ziel“ mit Webadresse, E-Mail-Adresse oder Telefonnummer. Nennt der Linktext das
 *       Ziel schon, steht es nur einmal da. Von allen anderen Links (Sprungmarken …) bleibt nur der Text.</li>
 *   <li>Kopf, Stile, Skripte, Kommentare und Verstecktes (z. B. Vorschauzeilen mit {@code display:none}) fehlen.
 *       Von Bildern bleibt die Bildbeschreibung ({@code alt}), nie die Quelle.</li>
 * </ul>
 *
 * <p>Läuft über den jsoup-Baum statt über Regex: Entitäten sind genau einmal aufgelöst, und kaputtes HTML kann keine
 * Tags hinterlassen. {@code EmailHtmlSanitizer.htmlToPlainText} (Anzeige, Suche) verliert Linkziele und behält Stile
 * und Verstecktes und passt deshalb hier nicht.</p>
 */
final class MailTextfassung {

    /** Steht statt einer leeren Textfassung, wenn die Mail nur aus Bildern ohne Beschreibung besteht. */
    static final String NUR_BILDER = "Diese E-Mail enthält nur Bilder. Sie sind in der HTML-Ansicht zu sehen.";

    private static final Set<String> UNSICHTBAR = Set.of("head", "title", "style", "script", "noscript", "template", "svg");
    /** Mit Leerzeile davor und danach. */
    private static final Set<String> ABSATZ = Set.of("p", "h1", "h2", "h3", "h4", "h5", "h6", "ul", "ol", "dl", "table",
            "blockquote", "pre", "figure", "hr");
    /** Beginnt und endet mit einer neuen Zeile. */
    private static final Set<String> ZEILE = Set.of("div", "tr", "li", "dt", "dd", "caption", "address", "article", "aside",
            "center", "fieldset", "figcaption", "footer", "form", "header", "main", "nav", "section");
    /** Unsichtbare Füllzeichen: bedingtes Trennzeichen, Grapheme Joiner, Zeichen ohne Breite, BOM. */
    private static final String FUELLZEICHEN = "\u00AD\u034F\u200B\u200C\u2060\uFEFF";

    /** Dürfen direkt hinter einem Linkziel stehen; vor allem anderen kommt ein Leerzeichen, sonst wird das Ziel falsch. */
    private static final String SATZZEICHEN = ".,);:!?";

    private MailTextfassung() {
    }

    /** @return die Textfassung; leer, wenn das HTML {@code null} ist oder nichts Sichtbares enthält */
    static String aus(String html) {
        if (html == null || html.isBlank()) {
            return "";
        }
        Leser leser = new Leser();
        Jsoup.parse(html).body().filter(leser);
        String text = leser.text.toString();
        return text.isEmpty() && leser.bildGesehen ? NUR_BILDER : text;
    }

    /** Sammelt den Text ein. Zeilenumbrüche und Trenner werden vorgemerkt und erst vor dem nächsten Zeichen geschrieben. */
    private static final class Leser implements NodeFilter {

        private final StringBuilder text = new StringBuilder();
        /** Je offener Liste die nächste Nummer; 0 bei Listen mit Strich. */
        private final Deque<int[]> listen = new ArrayDeque<>();
        private int umbrueche;
        private int leerzeichen;
        private boolean neueZelle;
        private String listenzeichen = "";
        private int vorformatiert;
        private boolean imLink;
        /** Beginn des Linktexts in {@link #text}; -1, solange der Link noch keinen Text hat. */
        private int linkBeginn = -1;
        /** Zuletzt wurde ein Linkziel geschrieben, höchstens noch gefolgt von Satzzeichen. */
        private boolean nachLinkziel;
        private boolean bildGesehen;

        @Override
        public FilterResult head(Node knoten, int tiefe) {
            if (knoten instanceof TextNode textKnoten) {
                schreibe(textKnoten.getWholeText());
            } else if (knoten instanceof Element element) {
                if (istVersteckt(element)) {
                    return FilterResult.SKIP_ENTIRELY;
                }
                beginne(element);
            }
            return FilterResult.CONTINUE;
        }

        @Override
        public FilterResult tail(Node knoten, int tiefe) {
            if (knoten instanceof Element element) {
                beende(element);
            }
            return FilterResult.CONTINUE;
        }

        private void beginne(Element element) {
            neueZeile(abstand(element));
            switch (element.normalName()) {
                case "br" -> neueZeile(Math.min(umbrueche + 1, 2));
                case "pre" -> vorformatiert++;
                case "ul" -> listen.push(new int[] { 0 });
                case "ol" -> listen.push(new int[] { ersteNummer(element.attr("start")) });
                case "li" -> listenzeichen = naechstesListenzeichen();
                case "td", "th" -> neueZelle = true;
                case "a" -> {
                    imLink = true;
                    linkBeginn = -1;
                }
                case "img" -> {
                    bildGesehen = true;
                    schreibe(element.attr("alt"));
                }
                default -> { }
            }
        }

        private void beende(Element element) {
            switch (element.normalName()) {
                case "pre" -> vorformatiert--;
                case "ul", "ol" -> listen.poll();
                case "li" -> listenzeichen = "";
                case "a" -> beendeLink(element.attr("href"));
                default -> { }
            }
            neueZeile(abstand(element));
        }

        /** Umbrüche vor und nach einem Element: 2 = Leerzeile, 1 = neue Zeile, 0 = im Fließtext. */
        private static int abstand(Element element) {
            boolean absatz = ABSATZ.contains(element.normalName());
            if (!absatz && !ZEILE.contains(element.normalName())) {
                return 0;
            }
            Element eltern = element.parent();
            String umgebung = eltern == null ? "" : eltern.normalName();
            // Der Mail-Editor schreibt den Text von Zellen und Listenpunkten in einen eigenen Absatz.
            if ((umgebung.equals("td") || umgebung.equals("th")) && istEinzigerInhalt(element, eltern)) {
                return 0;
            }
            return absatz && !umgebung.equals("li") ? 2 : 1;
        }

        private static boolean istEinzigerInhalt(Element element, Element zelle) {
            return zelle.childrenSize() == 1 && zelle.childNodes().stream()
                    .noneMatch(knoten -> knoten instanceof TextNode text && text.getWholeText().chars()
                            .anyMatch(zeichen -> !istLeerraum((char) zeichen) && !istFuellzeichen((char) zeichen)));
        }

        private static boolean istVersteckt(Element element) {
            if (UNSICHTBAR.contains(element.normalName()) || element.hasAttr("hidden")) {
                return true;
            }
            String stil = element.attr("style").toLowerCase(Locale.ROOT).replaceAll("\\s", "");
            return stil.contains("display:none") || stil.contains("visibility:hidden");
        }

        private static int ersteNummer(String start) {
            try {
                return Math.max(Integer.parseInt(start.strip()), 1);
            } catch (NumberFormatException e) {
                return 1;
            }
        }

        private String naechstesListenzeichen() {
            int[] nummer = listen.peek();
            return nummer == null || nummer[0] == 0 ? "- " : nummer[0]++ + ". ";
        }

        private void neueZeile(int anzahl) {
            if (anzahl > 0) {
                umbrueche = Math.max(umbrueche, anzahl);
                leerzeichen = 0;
                neueZelle = false;
            }
        }

        private void schreibe(String inhalt) {
            for (int i = 0; i < inhalt.length(); i++) {
                char zeichen = inhalt.charAt(i);
                if (istFuellzeichen(zeichen)) {
                    continue;
                }
                if (vorformatiert > 0 && zeichen == '\n') {
                    neueZeile(Math.min(umbrueche + 1, 2));
                } else if (istLeerraum(zeichen)) {
                    leerzeichen = vorformatiert > 0 && zeichen != '\r' ? leerzeichen + 1 : Math.max(leerzeichen, 1);
                } else {
                    boolean satzzeichen = SATZZEICHEN.indexOf(zeichen) >= 0;
                    if (nachLinkziel && !satzzeichen && umbrueche == 0) {
                        leerzeichen = Math.max(leerzeichen, 1);
                    }
                    schreibeVorgemerktes();
                    text.append(zeichen);
                    nachLinkziel &= satzzeichen;
                }
            }
        }

        private static boolean istLeerraum(char zeichen) {
            return Character.isWhitespace(zeichen) || Character.isSpaceChar(zeichen);
        }

        private static boolean istFuellzeichen(char zeichen) {
            return FUELLZEICHEN.indexOf(zeichen) >= 0;
        }

        private void schreibeVorgemerktes() {
            boolean zeilenanfang = text.isEmpty() || umbrueche > 0;
            if (!text.isEmpty()) {
                text.repeat('\n', umbrueche);
            }
            if (!zeilenanfang && neueZelle) {
                text.append(text.charAt(text.length() - 1) == ':' ? " " : " | ");
            } else if (!zeilenanfang || vorformatiert > 0) {
                text.repeat(' ', leerzeichen);
            }
            text.append(listenzeichen);
            umbrueche = 0;
            leerzeichen = 0;
            neueZelle = false;
            listenzeichen = "";
            if (imLink && linkBeginn < 0) {
                linkBeginn = text.length();
            }
        }

        private void beendeLink(String href) {
            imLink = false;
            MailLinkziel ziel = MailLinkziel.aus(href);
            if (ziel == null) {
                return;
            }
            if (linkBeginn < 0) {
                schreibe(ziel.adresse());
            } else {
                String linktext = text.substring(linkBeginn);
                if (!ziel.stehtIn(linktext)) {
                    text.append(linktext.endsWith(":") ? " " : ": ").append(ziel.adresse());
                } else if (ziel.art() == MailLinkziel.Art.WEB) {
                    text.setLength(linkBeginn);
                    text.append(ziel.adresse());
                }
            }
            nachLinkziel = true;
        }
    }
}
