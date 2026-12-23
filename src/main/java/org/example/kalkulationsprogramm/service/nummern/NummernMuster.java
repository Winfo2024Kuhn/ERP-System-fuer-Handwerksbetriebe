package org.example.kalkulationsprogramm.service.nummern;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;

/**
 * Ein Nummernmuster wie {@code {JJJJ}-{KN}-{NR:3}}, zerlegt und geprüft (rein, ohne Spring).
 *
 * <p>Platzhalter: {JJJJ}, {JJ}, {MM}, {KN} (Kundennummer), {KJ} bzw. {KJ:1}…{KJ:9} (der wievielte Kunde
 * im Jahr), {NR} bzw. {NR:1}…{NR:9} (laufende Zahl, Pflicht). Die Ziffer hinter dem Doppelpunkt ist eine
 * Mindestlänge: Vorne kommen Nullen dazu, größere Zahlen werden länger und nie abgeschnitten.</p>
 *
 * <p>Feste Zeichen sind eine Positivliste (Buchstaben, Ziffern, {@code - / . _}). Gelesen wird Zeichen
 * für Zeichen ohne regulären Ausdruck, damit keine Eingabe den Server beschäftigen kann.</p>
 */
public final class NummernMuster {

    static final int MAX_LAENGE = 40;

    private enum Art { TEXT, JAHR, JAHR_KURZ, MONAT, KUNDENNUMMER, KUNDE_IM_JAHR, ZAHL }

    private record Teil(Art art, String text, int stellen) {
    }

    private final String quelle;
    private final List<Teil> teile;

    private NummernMuster(String quelle, List<Teil> teile) {
        this.quelle = quelle;
        this.teile = teile;
    }

    /** Zerlegt und prüft; wirft mit einem Satz für den Anwender, was nicht passt. */
    public static NummernMuster von(String muster) {
        if (muster == null || muster.isBlank()) {
            throw new UngueltigeEingabeException("Bitte lege fest, wie die Nummer aufgebaut ist.");
        }
        if (muster.length() > MAX_LAENGE) {
            throw new UngueltigeEingabeException("Das Muster darf höchstens " + MAX_LAENGE + " Zeichen haben.");
        }
        List<Teil> teile = new ArrayList<>();
        StringBuilder text = new StringBuilder();
        int i = 0;
        while (i < muster.length()) {
            char zeichen = muster.charAt(i);
            if (zeichen == '{') {
                int ende = muster.indexOf('}', i);
                if (ende < 0) {
                    throw new UngueltigeEingabeException("Im Muster fehlt eine schließende Klammer „}“.");
                }
                if (!text.isEmpty()) {
                    teile.add(new Teil(Art.TEXT, text.toString(), 0));
                    text.setLength(0);
                }
                teile.add(platzhalter(muster.substring(i + 1, ende)));
                i = ende + 1;
            } else {
                if (!NummernZeichen.erlaubt(zeichen)) {
                    throw new UngueltigeEingabeException("Im Muster sind nur " + NummernZeichen.ERLAUBT_TEXT
                            + " erlaubt, dazu die Bausteine.");
                }
                text.append(zeichen);
                i++;
            }
        }
        if (!text.isEmpty()) {
            teile.add(new Teil(Art.TEXT, text.toString(), 0));
        }
        NummernMuster ergebnis = new NummernMuster(muster, List.copyOf(teile));
        if (ergebnis.anzahl(Art.ZAHL) != 1) {
            throw new UngueltigeEingabeException("Die laufende Nummer muss genau einmal vorkommen.");
        }
        if (ergebnis.anzahl(Art.KUNDE_IM_JAHR) > 1) {
            throw new UngueltigeEingabeException("Der Baustein „Kunde im Jahr“ darf nur einmal vorkommen.");
        }
        return ergebnis;
    }

    private static Teil platzhalter(String name) {
        return switch (name) {
            case "JJJJ" -> new Teil(Art.JAHR, null, 0);
            case "JJ" -> new Teil(Art.JAHR_KURZ, null, 0);
            case "MM" -> new Teil(Art.MONAT, null, 0);
            case "KN" -> new Teil(Art.KUNDENNUMMER, null, 0);
            case "KJ" -> new Teil(Art.KUNDE_IM_JAHR, null, 1);
            case "NR" -> new Teil(Art.ZAHL, null, 1);
            default -> mitStellen(name);
        };
    }

    private static Teil mitStellen(String name) {
        if (name.length() == 4 && name.charAt(2) == ':' && name.charAt(3) >= '1' && name.charAt(3) <= '9') {
            int stellen = name.charAt(3) - '0';
            if (name.startsWith("NR")) {
                return new Teil(Art.ZAHL, null, stellen);
            }
            if (name.startsWith("KJ")) {
                return new Teil(Art.KUNDE_IM_JAHR, null, stellen);
            }
        }
        // Eingabe bewusst nicht wiederholen, sie kann beliebiger Text sein
        throw new UngueltigeEingabeException("Das Muster enthält einen Baustein, den es nicht gibt. Erlaubt sind "
                + "{JJJJ}, {JJ}, {MM}, {KN}, {KJ:3} und {NR:5} (1 bis 9 Stellen).");
    }

    /** Setzt die Werte ein; Präfix und Suffix kommen erst danach dazu. */
    public String fuelle(NummernWerte werte) {
        StringBuilder nummer = new StringBuilder();
        for (Teil teil : teile) {
            nummer.append(switch (teil.art()) {
                case TEXT -> teil.text();
                case JAHR -> zahl(werte.tag().getYear(), 4);
                case JAHR_KURZ -> zahl(werte.tag().getYear() % 100, 2);
                case MONAT -> zahl(werte.tag().getMonthValue(), 2);
                case KUNDENNUMMER -> werte.kundennummer();
                case KUNDE_IM_JAHR -> zahl(werte.kundenzahl(), teil.stellen());
                case ZAHL -> zahl(werte.zahl(), teil.stellen());
            });
        }
        return nummer.toString();
    }

    private static String zahl(long wert, int stellen) {
        return String.format(Locale.ROOT, "%0" + stellen + "d", wert);
    }

    public boolean hatJahr() {
        return anzahl(Art.JAHR) + anzahl(Art.JAHR_KURZ) > 0;
    }

    public boolean hatMonat() {
        return anzahl(Art.MONAT) > 0;
    }

    public boolean hatKundennummer() {
        return anzahl(Art.KUNDENNUMMER) > 0;
    }

    public boolean hatKundeImJahr() {
        return anzahl(Art.KUNDE_IM_JAHR) > 0;
    }

    /** Ohne Kunden lässt sich dieses Muster nicht ausfüllen. */
    public boolean brauchtKunde() {
        return hatKundennummer() || hatKundeImJahr();
    }

    /** Beginnt die Nummer ohne Präfix mit Buchstabe, Ziffer oder Baustein? */
    boolean beginntErlaubt() {
        Teil erster = teile.getFirst();
        return erster.art() != Art.TEXT || Character.isLetterOrDigit(erster.text().charAt(0));
    }

    private int anzahl(Art art) {
        return (int) teile.stream().filter(teil -> teil.art() == art).count();
    }

    @Override
    public String toString() {
        return quelle;
    }
}
