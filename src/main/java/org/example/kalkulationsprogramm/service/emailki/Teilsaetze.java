package org.example.kalkulationsprogramm.service.emailki;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Ordnet Teilsätze einer Mail den Punkten des Nutzers zu, damit eine Verneinung oder ein Termin nicht von einem anderen
 * Punkt „geliehen“ wird. Ein Teilsatz gehört dem Punkt, von dessen Wörtern er am meisten enthält (bei Gleichstand allen);
 * Teilsätze ohne Besitzer („Das geht leider nicht.“) zählen für ihre Nachbarn mit.
 */
final class Teilsaetze {

    /** Darüber wäre der Vergleich zu teuer; dann gilt nur die Prüfung über die ganze Mail. */
    private static final int MAX_VERGLEICHE = 40_000;
    private static final Pattern TRENNER = Pattern.compile("[,;:]\\s++|\\s++(?=(?:und|sowie|aber|sondern)\\s)");
    private static final Pattern SUBJEKT = Pattern.compile("(?<!\\p{L})(?:wir|ich|sie|er|es|man|du|ihr)(?!\\p{L})",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private final List<String> teile;
    private final List<HarteAngaben> angaben;
    private final List<List<String>> gesucht;
    /** Anteil je Teilsatz und Punkt. */
    private final double[][] anteile;
    /** Höchster Anteil je Teilsatz über alle Punkte; 0 = ohne Besitzer. */
    private final double[] bester;

    private Teilsaetze(List<String> teile, List<String> punkte) {
        boolean zuViel = (long) teile.size() * punkte.size() > MAX_VERGLEICHE;
        this.teile = zuViel ? List.of() : teile;
        this.angaben = this.teile.stream().map(HarteAngaben::aus).toList();
        this.gesucht = zuViel ? List.of() : punkte.stream().map(Teilsaetze::kennzeichnende).toList();
        this.anteile = new double[this.teile.size()][];
        this.bester = new double[this.teile.size()];
        for (int i = 0; i < anteile.length; i++) {
            Wortabgleich woerter = new Wortabgleich(this.teile.get(i));
            anteile[i] = gesucht.stream().mapToDouble(woerter::anteil).toArray();
            for (double anteil : anteile[i]) {
                bester[i] = Math.max(bester[i], anteil);
            }
        }
    }

    /** Geteilt an jedem Komma und „und“: für Termine und Zahlen. */
    static Teilsaetze fein(String text, List<String> punkte) {
        List<String> teile = new ArrayList<>();
        saetze(text).forEach(satz -> teile.addAll(stuecke(satz)));
        return new Teilsaetze(teile, punkte);
    }

    /**
     * Geteilt nur, wo beide Seiten eigene Sätze sind: für Verneinungen. In „kommen und streichen können wir nicht“ gilt
     * das „nicht“ für beides, in „kommen können wir nicht und den Zaun streichen wir“ nicht.
     */
    static Teilsaetze grob(String text, List<String> punkte) {
        List<String> teile = new ArrayList<>();
        for (String satz : saetze(text)) {
            List<String> aktuell = new ArrayList<>();
            boolean hatSubjekt = false;
            for (String stueck : stuecke(satz)) {
                boolean subjekt = SUBJEKT.matcher(stueck).find();
                if (hatSubjekt && subjekt) {
                    teile.add(String.join(" ", aktuell));
                    aktuell.clear();
                }
                hatSubjekt |= subjekt;
                aktuell.add(stueck);
            }
            teile.add(String.join(" ", aktuell));
        }
        return new Teilsaetze(teile, punkte);
    }

    /**
     * „Aufmaß Dienstag 8 Uhr, Montage Donnerstag 10 Uhr“ sind zwei Aussagen mit eigenem Termin. Stücke ohne eigene Wörter
     * („8 Uhr“) bleiben beim Stück davor, am Anfang bei dem danach. Trägt nur eine Aussage Angaben, bleibt der Punkt ganz.
     */
    static List<String> teilpunkte(String punkt) {
        List<List<String>> aussagen = new ArrayList<>();
        boolean offen = false;
        for (String stueck : saetze(punkt).stream().flatMap(satz -> stuecke(satz).stream()).toList()) {
            boolean eigeneWoerter = !kennzeichnende(stueck).isEmpty();
            if (aussagen.isEmpty() || eigeneWoerter && !offen) {
                aussagen.add(new ArrayList<>());
                offen = !eigeneWoerter;
            } else if (eigeneWoerter) {
                offen = false;
            }
            aussagen.getLast().add(stueck);
        }
        List<String> texte = aussagen.stream().map(teile -> String.join(" ", teile)).toList();
        return texte.stream().filter(text -> !HarteAngaben.aus(text).leer()).count() < 2 ? List.of(punkt) : texte;
    }

    /**
     * Was die Mail zu Punkt {@code nr} (ab 0) sagt; leer, wenn sich kein Teilsatz zuordnen lässt.
     *
     * @param zitat Fundstelle der KI, hilft bei ganz anders gesagten Punkten; darf leer sein
     */
    String zu(int nr, String punkt, String zitat) {
        boolean[] eigen = new boolean[teile.size()];
        boolean gefunden = false;
        for (int i = 0; i < eigen.length; i++) {
            eigen[i] = gehoert(i, nr);
            gefunden |= eigen[i];
        }
        for (int i = 0; i < eigen.length && !gefunden; i++) {
            eigen[i] = bester[i] == 0 && !zitat.isBlank() && (zitat.contains(teile.get(i)) || teile.get(i).contains(zitat.strip()));
        }
        if (!gefunden && !hatWahr(eigen)) {
            HarteAngaben gesagt = HarteAngaben.aus(punkt);
            for (int i = 0; i < eigen.length; i++) {
                eigen[i] = bester[i] == 0 && angaben.get(i).hatEineVon(gesagt);
            }
        }
        return mitNachbarn(eigen);
    }

    /**
     * {@code true}, wenn die Mail zu diesem Punkt einen anderen Termin oder eine andere Zahl nennt und die richtige nur in
     * Teilsätzen steht, die sicher anderen Punkten gehören. Im Zweifel {@code false}.
     */
    boolean vertauscht(int nr, String punkt, String zitat) {
        HarteAngaben gesagt = HarteAngaben.aus(punkt);
        if (gesagt.leer() || teile.isEmpty()) {
            return false;
        }
        return HarteAngaben.aus(zu(nr, punkt, zitat)).widersprochen(gesagt).stream().anyMatch(angabe -> nurBeiAnderen(nr, angabe));
    }

    private boolean nurBeiAnderen(int nr, HarteAngaben.Angabe angabe) {
        boolean woanders = false;
        for (int i = 0; i < angaben.size(); i++) {
            if (angaben.get(i).hat(angabe)) {
                if (bester[i] == 0 || gehoert(i, nr)) {
                    return false;
                }
                woanders = true;
            }
        }
        return woanders;
    }

    private boolean gehoert(int teil, int nr) {
        return bester[teil] > 0 && anteile[teil][nr] == bester[teil];
    }

    private String mitNachbarn(boolean[] eigen) {
        boolean[] dabei = eigen.clone();
        for (int i = 1; i < dabei.length; i++) {
            dabei[i] |= dabei[i - 1] && bester[i] == 0;
        }
        for (int i = dabei.length - 2; i >= 0; i--) {
            dabei[i] |= dabei[i + 1] && bester[i] == 0;
        }
        List<String> bereich = new ArrayList<>();
        for (int i = 0; i < dabei.length; i++) {
            if (dabei[i]) {
                bereich.add(teile.get(i));
            }
        }
        return String.join("\n", bereich);
    }

    private static boolean hatWahr(boolean[] werte) {
        for (boolean wert : werte) {
            if (wert) {
                return true;
            }
        }
        return false;
    }

    private static List<String> kennzeichnende(String text) {
        return Wortabgleich.kennzeichnende(HarteAngaben.ohneAngaben(text));
    }

    private static List<String> saetze(String text) {
        return text.lines().flatMap(zeile -> EmailPunkte.saetze(zeile).stream()).filter(satz -> !satz.isBlank()).toList();
    }

    private static List<String> stuecke(String satz) {
        return TRENNER.splitAsStream(satz).filter(stueck -> !stueck.isBlank()).toList();
    }
}
