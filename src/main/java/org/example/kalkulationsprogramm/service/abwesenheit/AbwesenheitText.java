package org.example.kalkulationsprogramm.service.abwesenheit;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.example.kalkulationsprogramm.domain.OutOfOfficeSchedule;
import org.example.kalkulationsprogramm.dto.abwesenheit.AbwesenheitTextDto;
import org.example.kalkulationsprogramm.util.EmailHtmlSanitizer;
import org.example.kalkulationsprogramm.util.HtmlKlartext;
import org.springframework.util.StringUtils;
import org.springframework.web.util.HtmlUtils;

/**
 * Betreff und Text einer Abwesenheit: Vorschläge, Bereinigen beim Speichern und Einsetzen der Platzhalter beim Senden.
 *
 * <p>Der interne Titel kann den Grund verraten („Knie-OP“). Er geht deshalb nie nach außen: {@code {{title}}} wird beim
 * Speichern entfernt; in alten Notizen, die seitdem niemand gespeichert hat, wird daraus immer „Abwesenheit“.</p>
 */
public final class AbwesenheitText {

    static final String STANDARD_BETREFF = "Automatische Antwort: {{subject}}";
    private static final String TITEL_NACH_AUSSEN = "Abwesenheit";
    private static final String OHNE_BETREFF = "Automatische Antwort";
    private static final String STANDARD_NACHRICHT = "Ich bin vom {{start}} bis {{ende}} nicht erreichbar.";

    /** Die erzeugten Signaturen beginnen mit dem Namen, ohne Grußformel. */
    private static final String GRUSS = "<p>Mit freundlichen Grüßen</p>";

    static final AbwesenheitTextDto VORSCHLAG_PERSOENLICH = new AbwesenheitTextDto(STANDARD_BETREFF,
            "<p>Guten Tag,</p><p>vielen Dank für Ihre Nachricht. Ich bin vom {{start}} bis {{ende}} nicht erreichbar. "
                    + "Danach melde ich mich so schnell wie möglich bei Ihnen.</p>" + GRUSS);
    static final AbwesenheitTextDto VORSCHLAG_BETRIEB = new AbwesenheitTextDto(STANDARD_BETREFF,
            "<p>Guten Tag,</p><p>vielen Dank für Ihre Nachricht. Unser Betrieb ist vom {{start}} bis {{ende}} geschlossen. "
                    + "Danach melden wir uns so schnell wie möglich bei Ihnen.</p>" + GRUSS);

    private static final DateTimeFormatter TAG = DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale.GERMAN);
    private static final Pattern PLATZHALTER = Pattern.compile("(?i)\\{\\{(start|ende|title|subject)}}");
    private static final Pattern TITEL = Pattern.compile("(?i)\\{\\{title}}");
    private static final Pattern BETREFF = Pattern.compile("(?i)\\{\\{subject}}");
    private static final Pattern STEUERZEICHEN = Pattern.compile("\\p{Cntrl}");
    /** Linear: {@code [^<>]} stoppt am nächsten {@code <}, die Quantoren sind possessiv. */
    private static final Pattern HTML_TAG = Pattern.compile("<\\s*+[a-zA-Z][^<>]*+>");

    private AbwesenheitText() {
    }

    static boolean istHtml(String text) {
        return text != null && HTML_TAG.matcher(text).find();
    }

    /** Steht nichts Lesbares darin? */
    static boolean istLeer(String nachricht) {
        return nachricht == null || HtmlKlartext.zuText(TITEL.matcher(nachricht).replaceAll(""))
                .replace('\u00a0', ' ').isBlank();
    }

    /** Skripte und Event-Handler raus; alter reiner Text bleibt, wie er ist. */
    static String bereinigt(String nachricht) {
        return istHtml(nachricht) ? EmailHtmlSanitizer.sanitizeDetailHtml(nachricht) : nachricht;
    }

    static String nachrichtZumSpeichern(String nachricht) {
        return bereinigt(TITEL.matcher(nachricht).replaceAll(""));
    }

    /** Leer = Standard. An die Stelle des Titels tritt der Betreff des Absenders, falls er nicht schon vorkommt. */
    static String betreffZumSpeichern(String betreff) {
        if (betreff == null) {
            return STANDARD_BETREFF;
        }
        String ersatz = BETREFF.matcher(betreff).find() ? "" : "{{subject}}";
        String ergebnis = einzeilig(TITEL.matcher(betreff).replaceAll(ersatz));
        // Durch den Platzhalter kann der Text länger werden als die Spalte.
        return ergebnis.isEmpty() || ergebnis.length() > AbwesenheitPruefung.MAX_BETREFF ? STANDARD_BETREFF : ergebnis;
    }

    /** Fertiger Betreff der Antwort; nie mit Zeilenumbruch. */
    public static String betreff(OutOfOfficeSchedule notiz, String fremderBetreff) {
        String vorlage = StringUtils.hasText(notiz.getSubjectTemplate()) ? notiz.getSubjectTemplate() : STANDARD_BETREFF;
        String ergebnis = einzeilig(einsetzen(vorlage, notiz, fremderBetreff, UnaryOperator.identity()));
        return ergebnis.isEmpty() ? OHNE_BETREFF : ergebnis;
    }

    /**
     * Fertige Nachricht als HTML. Ob die Notiz HTML ist, entscheidet ihr eigener Text. Der fremde Betreff ist immer
     * nur Text: Niemand kann über den Betreff seiner Mail HTML in unsere Antwort bringen.
     */
    public static String nachricht(OutOfOfficeSchedule notiz, String fremderBetreff) {
        String vorlage = StringUtils.hasText(notiz.getBodyTemplate()) ? notiz.getBodyTemplate() : STANDARD_NACHRICHT;
        if (istHtml(vorlage)) {
            return EmailHtmlSanitizer.sanitizeDetailHtml(einsetzen(vorlage, notiz, fremderBetreff,
                    wert -> HtmlUtils.htmlEscape(wert, "UTF-8")));
        }
        return EmailHtmlSanitizer.plainTextToHtml(einsetzen(vorlage, notiz, fremderBetreff, UnaryOperator.identity()));
    }

    /** Ein Durchlauf: Platzhalter, die erst im eingesetzten Text stehen, bleiben Text. */
    private static String einsetzen(String vorlage, OutOfOfficeSchedule notiz, String fremderBetreff,
            UnaryOperator<String> maskieren) {
        return PLATZHALTER.matcher(vorlage).replaceAll(treffer -> Matcher.quoteReplacement(
                switch (treffer.group(1).toLowerCase(Locale.ROOT)) {
                    case "start" -> datum(notiz.getStartAt());
                    case "ende" -> datum(notiz.getEndAt());
                    case "title" -> TITEL_NACH_AUSSEN;
                    default -> maskieren.apply(leerWennNull(fremderBetreff));
                }));
    }

    static String datum(LocalDate tag) {
        return tag == null ? "" : TAG.format(tag);
    }

    private static String einzeilig(String text) {
        return STEUERZEICHEN.matcher(text).replaceAll(" ").strip();
    }

    private static String leerWennNull(String text) {
        return text == null ? "" : text;
    }
}
