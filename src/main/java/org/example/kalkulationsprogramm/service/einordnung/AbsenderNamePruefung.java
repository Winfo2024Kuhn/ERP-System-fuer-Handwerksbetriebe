package org.example.kalkulationsprogramm.service.einordnung;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Erkennt einen gefälschten Absendernamen (Issue #387), rein und ohne Spring. Verdacht besteht, wenn
 * <ul>
 *   <li>der Anzeigename eine E-Mail-Adresse enthält, deren Domain zu einer anderen Organisation gehört
 *       als die echte Absender-Adresse ({@code "info@sparkasse.de" <x@fremd.example>}), oder</li>
 *   <li>der Anzeigename eine Marke oder Behörde aus {@link #MARKEN} nennt und die Absender-Domain
 *       nicht zur Marke gehört ({@code Sparkasse <info@xyz-shop.example>}). Zur Marke gehört eine
 *       Domain nur, wenn ihr registrierbarer Name ({@link #namensteil}) genau ein Wortteil der Marke ist
 *       ({@code paypal.de}, {@code mail.dhl.de}, {@code amazon.co.uk}) oder sie eine bekannte
 *       Zweit-Domain der Marke ist. „Enthält das Wort“ reicht nicht: {@code paypal-login.example} und
 *       {@code sparkasse-sicherheit.example} passen nicht. Ausnahme für regionale Institute
 *       (Sparkassen, Volksbanken): {@code <wortteil>-<ort>.de} passt ({@code sparkasse-musterstadt.de},
 *       {@code ksk-musterstadt.de}). <b>Restrisiko:</b> eine selbst registrierte Domain wie
 *       {@code sparkasse-sicherheit.de} gilt dadurch als passend.</li>
 * </ul>
 * Das Ergebnis ist nur ein Verdacht („Vielleicht Spam“), nie ein Spam-Urteil. Gelesen werden
 * höchstens {@value #MAX_NAME} Zeichen, ohne reguläre Ausdrücke.
 */
public final class AbsenderNamePruefung {

    static final int MAX_NAME = 400;
    private static final int MAX_ADRESSEN_IM_NAMEN = 10;
    /** Ab dieser Länge zählt eine Marke auch am Wortende („Kreissparkasse“, „Stadtsparkasse“). */
    private static final int WORTENDE_AB = 6;

    /** Domains der Länderfinanzverwaltungen und des Bundes, von denen Finanzämter schreiben. */
    private static final List<String> BEHOERDEN_DOMAINS = List.of("bund.de", "bayern.de", "nrw.de",
            "niedersachsen.de", "hessen.de", "sachsen.de", "berlin.de", "hamburg.de", "bremen.de", "saarland.de",
            "rlp.de", "thueringen.de", "brandenburg.de", "sachsen-anhalt.de", "mv-regierung.de",
            "schleswig-holstein.de", "bwl.de", "fv-bwl.de", "landbw.de");

    /**
     * Gepflegte Liste der Marken und Behörden, die Betrüger gern im Absendernamen vorschieben – kurz
     * halten, nur Namen, die Handwerksbetriebe wirklich anschreiben. Je Marke: Wortteile, von denen einer
     * der registrierbare Name der Domain sein muss, bekannte Zweit-Domains (genau oder als Subdomain)
     * und ob es regionale Institute mit {@code <wortteil>-<ort>.de} gibt.
     *
     * <p>„ELSTER“ steht bewusst nicht in der Liste: Elster ist auch ein Nachname („Max Elster“), ein
     * Treffer wäre dort ein Fehlalarm. Mails des Finanzamts mit „ELSTER“ im Namen sind dafür nicht
     * mehr abgedeckt, „Finanzamt“ bleibt.
     */
    static final List<Marke> MARKEN = List.of(
            new Marke("sparkasse", List.of("sparkasse", "spk", "ksk"), List.of(), true),
            new Marke("volksbank", List.of("volksbank", "vrbank", "vr-bank", "raiffeisen"),
                    List.of("vr.de", "atruvia.de"), true),
            new Marke("postbank", List.of("postbank"), List.of(), false),
            new Marke("commerzbank", List.of("commerzbank"), List.of(), false),
            new Marke("paypal", List.of("paypal"), List.of(), false),
            new Marke("dhl", List.of("dhl"), List.of("deutschepost.de", "dpdhl.com"), false),
            new Marke("amazon", List.of("amazon"), List.of(), false),
            new Marke("ebay", List.of("ebay"), List.of(), false),
            new Marke("telekom", List.of("telekom"), List.of("t-online.de", "t-mobile.de"), false),
            new Marke("vodafone", List.of("vodafone"), List.of(), false),
            new Marke("microsoft", List.of("microsoft"),
                    List.of("outlook.com", "office.com", "office365.com", "live.com", "microsoftonline.com"), false),
            new Marke("apple", List.of("apple"), List.of("icloud.com", "me.com"), false),
            new Marke("finanzamt", List.of("finanzamt", "elster"), BEHOERDEN_DOMAINS, false));

    /** Zweite Ebene unter Länder-Endungen ({@code amazon.co.uk}, {@code example.com.au}). */
    private static final Set<String> ZWEITE_EBENE = Set.of("co", "com", "net", "org", "gov", "ac", "gv", "or");

    private AbsenderNamePruefung() {
    }

    /**
     * @param anzeigename Anzeigename aus dem From-Kopf (darf {@code null} sein)
     * @param adresse     echte Absender-Adresse
     * @return {@code true}, wenn der Name nicht zur Adresse passt
     */
    public static boolean passtNicht(String anzeigename, String adresse) {
        String domain = domainVon(adresse);
        if (anzeigename == null || anzeigename.isBlank() || domain == null) {
            return false;
        }
        String name = (anzeigename.length() > MAX_NAME ? anzeigename.substring(0, MAX_NAME) : anzeigename)
                .toLowerCase(Locale.ROOT);
        return enthaeltFremdeAdresse(name, domain) || nenntFremdeMarke(name, domain);
    }

    private static boolean enthaeltFremdeAdresse(String name, String domain) {
        String organisation = organisation(domain);
        int at = name.indexOf('@');
        for (int gefunden = 0; at >= 0 && gefunden < MAX_ADRESSEN_IM_NAMEN; gefunden++) {
            String fremd = domainRechtsVon(name, at);
            if (fremd != null && hatLokalenTeil(name, at) && !organisation(fremd).equals(organisation)) {
                return true;
            }
            at = name.indexOf('@', at + 1);
        }
        return false;
    }

    private static boolean nenntFremdeMarke(String name, String domain) {
        for (String wort : woerter(name)) {
            for (Marke marke : MARKEN) {
                if (marke.genanntIn(wort) && !marke.passtZu(domain)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static List<String> woerter(String name) {
        List<String> woerter = new ArrayList<>();
        StringBuilder wort = new StringBuilder();
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (Character.isLetterOrDigit(c)) {
                wort.append(c);
            } else if (!wort.isEmpty()) {
                woerter.add(wort.toString());
                wort.setLength(0);
            }
        }
        if (!wort.isEmpty()) {
            woerter.add(wort.toString());
        }
        return woerter;
    }

    private static boolean hatLokalenTeil(String text, int at) {
        return at > 0 && istAdressZeichen(text.charAt(at - 1), true);
    }

    /** Domain rechts vom {@code @} (Buchstaben, Ziffern, Punkt, Bindestrich), mit mindestens einem Punkt. */
    private static String domainRechtsVon(String text, int at) {
        int ende = at + 1;
        while (ende < text.length() && istAdressZeichen(text.charAt(ende), false)) {
            ende++;
        }
        String domain = text.substring(at + 1, ende);
        while (domain.endsWith(".")) {
            domain = domain.substring(0, domain.length() - 1);
        }
        return domain.indexOf('.') > 0 ? domain : null;
    }

    private static boolean istAdressZeichen(char c, boolean lokal) {
        if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '.' || c == '-') {
            return true;
        }
        return lokal && (c == '_' || c == '+' || c == '%');
    }

    private static String domainVon(String adresse) {
        if (adresse == null) {
            return null;
        }
        int at = adresse.lastIndexOf('@');
        if (at < 0 || at == adresse.length() - 1) {
            return null;
        }
        String domain = adresse.substring(at + 1).strip().toLowerCase(Locale.ROOT);
        return domain.isEmpty() ? null : domain;
    }

    /** Vereinfachte Organisation: die letzten zwei Teile der Domain ({@code mail.example.com} → {@code example.com}). */
    static String organisation(String domain) {
        int letzter = domain.lastIndexOf('.');
        if (letzter <= 0) {
            return domain;
        }
        int vorletzter = domain.lastIndexOf('.', letzter - 1);
        return vorletzter < 0 ? domain : domain.substring(vorletzter + 1);
    }

    /**
     * Registrierbarer Name der Domain: das Label vor der Endung ({@code mail.dhl.de} → {@code dhl}), bei
     * zweistufigen Länder-Endungen eins weiter links ({@code amazon.co.uk} → {@code amazon}).
     */
    static String namensteil(String domain) {
        String[] labels = domain.split("\\.", -1);
        if (labels.length < 2) {
            return domain;
        }
        int index = labels.length - 2;
        if (labels.length >= 3 && labels[labels.length - 1].length() == 2 && ZWEITE_EBENE.contains(labels[index])) {
            index--;
        }
        return labels[index];
    }

    /** Eine Marke aus der gepflegten Liste; {@code regional}: Institute mit {@code <wortteil>-<ort>.de}. */
    record Marke(String wort, List<String> domainTeile, List<String> domains, boolean regional) {

        boolean genanntIn(String namensWort) {
            return namensWort.equals(wort) || (wort.length() >= WORTENDE_AB && namensWort.endsWith(wort));
        }

        boolean passtZu(String domain) {
            String name = namensteil(domain);
            boolean deutsch = domain.endsWith(".de");
            for (String teil : domainTeile) {
                if (name.equals(teil) || (regional && deutsch && name.startsWith(teil + "-"))) {
                    return true;
                }
            }
            for (String bekannt : domains) {
                if (domain.equals(bekannt) || domain.endsWith("." + bekannt)) {
                    return true;
                }
            }
            return false;
        }
    }
}
