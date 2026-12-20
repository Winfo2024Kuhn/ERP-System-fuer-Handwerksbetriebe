package org.example.kalkulationsprogramm.service.preisuebernahme;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.util.suche.EmailSuchNormalisierung;

/**
 * Schlaegt zu einer neuen Artikelnummer den Artikel vor, dessen Name am besten zur Positionsbezeichnung
 * passt. Rein, ohne Spring und Datenbank.
 *
 * <p>Regel: Beide Texte werden wie in der Suche normalisiert ({@link EmailSuchNormalisierung}: klein,
 * Umlaute, Akzente) und in Woerter zerlegt; Abmessungen wie „50x5“ zaehlen als „50“ und „5“. Punkte =
 * Anteil der Positionswoerter, die auch beim Artikel stehen, dazu ein Pluspunkt, wenn die Abmessung
 * (0,2) bzw. der Werkstoff (0,1) der Position ganz beim Artikel stehen. Vorgeschlagen wird nur, wenn
 * mindestens zwei Woerter passen (bei einem Ein-Wort-Text eines), der Bestwert mindestens
 * {@value #MINDESTENS} ist und der Zweitbeste mindestens {@value #ABSTAND} Punkte dahinter liegt -
 * sonst lieber kein Vorschlag als ein falscher.
 */
public final class ArtikelVorschlagRegel {

    static final double MINDESTENS = 0.5;
    static final double ABSTAND = 0.15;

    /** Trennt an allem ausser Buchstaben und Ziffern; possessiv. */
    private static final Pattern TRENNER = Pattern.compile("[^a-z0-9]++");
    /** „50x5“ → „50 5“: x zwischen zwei Ziffern ist ein Mass-Trenner. */
    private static final Pattern MASS_X = Pattern.compile("(?<=\\d)x(?=\\d)");

    /** Ein Artikel, der in Frage kommt, mit seinem Text (Name, Produkttext, Werkstoff). */
    public record Kandidat(Long artikelId, String text) {
    }

    private ArtikelVorschlagRegel() {
    }

    /** @return ID des eindeutig besten Artikels, sonst leer */
    public static Optional<Long> besterTreffer(String bezeichnung, String abmessung, String werkstoff,
            List<Kandidat> kandidaten) {
        Set<String> position = woerter(String.join(" ", text(bezeichnung), text(abmessung), text(werkstoff)));
        if (position.isEmpty() || kandidaten == null || kandidaten.isEmpty()) {
            return Optional.empty();
        }
        Set<String> abmessungWoerter = woerter(abmessung);
        Set<String> werkstoffWoerter = woerter(werkstoff);
        int mindestTreffer = position.size() == 1 ? 1 : 2;

        Long bester = null;
        double besterWert = -1;
        double zweiterWert = -1;
        for (Kandidat kandidat : kandidaten) {
            Set<String> artikel = woerter(kandidat.text());
            long treffer = position.stream().filter(artikel::contains).count();
            if (treffer < mindestTreffer) {
                continue;
            }
            double wert = (double) treffer / position.size()
                    + (enthaeltAlle(artikel, abmessungWoerter) ? 0.2 : 0)
                    + (enthaeltAlle(artikel, werkstoffWoerter) ? 0.1 : 0);
            if (wert > besterWert) {
                zweiterWert = besterWert;
                besterWert = wert;
                bester = kandidat.artikelId();
            } else if (wert > zweiterWert) {
                zweiterWert = wert;
            }
        }
        boolean eindeutig = besterWert >= MINDESTENS && besterWert - zweiterWert >= ABSTAND;
        return eindeutig ? Optional.ofNullable(bester) : Optional.empty();
    }

    private static boolean enthaeltAlle(Set<String> artikel, Set<String> teil) {
        return !teil.isEmpty() && artikel.containsAll(teil);
    }

    private static String text(String wert) {
        return wert == null ? "" : wert;
    }

    static Set<String> woerter(String text) {
        String normal = MASS_X.matcher(EmailSuchNormalisierung.normalisiere(text)).replaceAll(" ");
        return Arrays.stream(TRENNER.split(normal))
                .filter(w -> w.length() >= 2 || (!w.isEmpty() && Character.isDigit(w.charAt(0))))
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }
}
