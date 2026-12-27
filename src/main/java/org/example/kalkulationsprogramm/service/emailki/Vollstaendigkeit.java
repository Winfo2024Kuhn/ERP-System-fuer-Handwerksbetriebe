package org.example.kalkulationsprogramm.service.emailki;

import org.example.kalkulationsprogramm.util.suche.EmailSuchNormalisierung;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Prüft, ob jeder Punkt des Nutzers noch in der Mail der KI steht. Ein Punkt ist da, wenn
 * <ul>
 *   <li>alle seine harten Angaben ({@link HarteAngaben}) wieder vorkommen und nicht mit einer anderen
 *       Aussage vertauscht sind ({@link Teilsaetze}),</li>
 *   <li>eine Verneinung in dem Satz steht, der von diesem Punkt handelt ({@link Verneinung}), und</li>
 *   <li>die KI ihn mit einer Stelle belegt, die wirklich im Ergebnis steht, oder seine wesentlichen Wörter dort
 *       weitgehend vorkommen ({@link Wortabgleich}; Rückfall gegen Fehlalarm bei falschem Zitat).</li>
 * </ul>
 * Dem Zitat allein wird nicht geglaubt: Es muss mit einem längeren Punkt wenigstens ein wesentliches Wort teilen.
 */
final class Vollstaendigkeit {

    private static final double GENUG_WOERTER = 0.6;
    private static final int WOERTER_FUER_ZITATPROBE = 3;
    private static final Pattern KEIN_TEXT = Pattern.compile("[^\\p{L}\\p{N}]++");

    private Vollstaendigkeit() {
    }

    /**
     * @param punkte   Punkte des Nutzers; Nummer = Position ab 1
     * @param zitate   Fundstellen der KI je Nummer
     * @param ergebnis Klartext der fertigen Mail
     * @return die fehlenden Punkte in Originalreihenfolge
     */
    static List<String> fehlende(List<String> punkte, Map<Integer, String> zitate, String ergebnis) {
        HarteAngaben angaben = HarteAngaben.aus(ergebnis);
        Wortabgleich woerter = new Wortabgleich(ergebnis);
        String vergleichbar = " " + vergleichbar(ergebnis) + " ";
        List<List<String>> teilpunkte = punkte.stream().map(Teilsaetze::teilpunkte).toList();
        Teilsaetze fuerAngaben = Teilsaetze.fein(ergebnis, teilpunkte.stream().flatMap(List::stream).toList());
        Teilsaetze fuerVerneinung = Teilsaetze.grob(ergebnis, punkte);
        List<String> fehlende = new ArrayList<>();
        int nr = 0;
        for (int i = 0; i < punkte.size(); i++) {
            String punkt = punkte.get(i);
            String zitat = zitate.getOrDefault(i + 1, "");
            boolean angabenDa = angaben.fehlendeVon(HarteAngaben.aus(punkt)).isEmpty();
            boolean vertauscht = false;
            for (String teil : teilpunkte.get(i)) {
                vertauscht |= fuerAngaben.vertauscht(nr++, teil, zitat);
            }
            if (!angabenDa || vertauscht || !verneinungDa(fuerVerneinung, i, punkt, zitat, ergebnis)
                    || !belegt(punkt, zitat, vergleichbar) && !woertlichDa(punkt, woerter)) {
                fehlende.add(punkt);
            }
        }
        return fehlende;
    }

    /** Lässt sich der Punkt keinem Satz zuordnen, reicht eine Verneinung irgendwo in der Mail. */
    private static boolean verneinungDa(Teilsaetze saetze, int nr, String punkt, String zitat, String ergebnis) {
        if (!Verneinung.verlangt(punkt)) {
            return true;
        }
        String bereich = saetze.zu(nr, punkt, zitat);
        return Verneinung.erhalten(punkt, bereich.isEmpty() ? ergebnis : bereich);
    }

    private static boolean belegt(String punkt, String zitat, String ergebnis) {
        String gesucht = vergleichbar(zitat);
        if (gesucht.isEmpty() || !ergebnis.contains(" " + gesucht + " ")) {
            return false;
        }
        return Wortabgleich.wesentliche(punkt).size() < WOERTER_FUER_ZITATPROBE || new Wortabgleich(zitat).anteil(punkt) > 0;
    }

    /**
     * Zahlen und Termine sind schon geprüft und können ganz anders geschrieben sein („halb 8“, „7:30 Uhr“). Sie zählen deshalb
     * zusammen wie ein gefundenes Wort und ersetzen keines.
     */
    private static boolean woertlichDa(String punkt, Wortabgleich ergebnis) {
        boolean hatAngaben = !HarteAngaben.aus(punkt).leer();
        String ohneFloskeln = Verneinung.ohneFloskeln(hatAngaben ? HarteAngaben.ohneAngaben(punkt) : punkt);
        List<String> gesucht = Wortabgleich.wesentliche(ohneFloskeln);
        if (gesucht.isEmpty()) {
            return hatAngaben || ergebnis.hatAlle(punkt);
        }
        double gefunden = ergebnis.anteil(gesucht) * gesucht.size();
        int bonus = hatAngaben && gefunden > 0 ? 1 : 0;
        return (gefunden + bonus) / (gesucht.size() + bonus) >= GENUG_WOERTER;
    }

    private static String vergleichbar(String text) {
        return KEIN_TEXT.matcher(EmailSuchNormalisierung.normalisiere(text)).replaceAll(" ").strip();
    }
}
