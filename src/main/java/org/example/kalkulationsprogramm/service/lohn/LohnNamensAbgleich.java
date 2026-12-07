package org.example.kalkulationsprogramm.service.lohn;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.util.suche.EmailSuchNormalisierung;

/**
 * Ordnet einen Namen aus einer Lohnabrechnung (von der KI gelesen) einem Mitarbeiter zu. Rein, ohne
 * Spring und Datenbank.
 *
 * <p>Verglichen werden ganze Wörter nach {@link EmailSuchNormalisierung#normalisiere} (klein, „ü“ = „ue“ =
 * „u“, Akzente weg); Satzzeichen und Bindestriche trennen Wörter. So passen „Mustermann, Max“, „MAX
 * MUSTERMANN“ und „Herr Max Mustermann“. Ein Treffer braucht alle Wörter von Vor- und Nachname. Nur wenn
 * es den nicht gibt, reicht ein eindeutiger Nachname – aber nur, wenn die übrigen Wörter zum Vornamen
 * passen (ganzer Vorname oder Kürzel aus 1–2 Buchstaben wie „M.“) oder Anreden sind; „Anna Mustermann“
 * ist also nie „Max Mustermann“, und „Max Mustermann“ nie „Maximilian Mustermann“.
 * Mehrdeutig heißt kein Treffer: Lieber ordnet der Nutzer selbst zu als falsch.</p>
 *
 * <p>Genutzt von beiden Wegen, auf denen Sammel-PDFs zugeordnet werden: „Sammel-PDF zuordnen“ von Hand
 * ({@link LohnSammelVorschlag}) und der automatische Import aus Steuerberater-Mails
 * ({@code SteuerberaterLohnabrechnungAblage}). So gilt überall dieselbe Regel.</p>
 *
 * <p>Dateinamen ({@link #findeImDateinamen}): Liefert die KI beim Steuerberater-Import keine brauchbare
 * Antwort, sucht {@code SteuerberaterLohnabrechnungAblage.legeNachDateinamenAb} den Mitarbeiter im
 * Dateinamen. Gleiche Wort-Normalisierung, Trenner sind auch „_“, „-“ und „.“, dazu der Übergang
 * zwischen Buchstaben und Ziffern. Der Nachname muss als ganze Wörter vorkommen; passen mehrere
 * Mitarbeiter, muss zusätzlich der Vorname im Dateinamen stehen. Mehrdeutig = kein Treffer. Bewusst
 * hingenommen: Ist ein Nachname zugleich ein gewöhnliches Wort im Dateinamen (etwa „Mai“), trifft er
 * auch ohne Person im Namen – genau wie die frühere Suche.</p>
 */
public final class LohnNamensAbgleich {

    /** Längere Namen sind keine Namen; schützt vor riesigen KI-Antworten. */
    static final int MAX_LAENGE = 200;
    /**
     * Längere Dateinamen kommen aus keinem gängigen Dateisystem (255 ist die übliche Obergrenze für einen
     * Dateinamen); schützt vor manipulierten Mail-Anhängen.
     */
    static final int MAX_DATEINAME_LAENGE = 255;

    /** Längere Restwörter sind kein Kürzel: „Max“ ist nicht „Maximilian“. */
    private static final int MAX_KUERZEL = 2;
    private static final Pattern TRENNER = Pattern.compile("[^\\p{L}\\p{N}]++");
    /** Übergang Buchstabe↔Ziffer; nur Lookarounds ohne Wiederholung (ReDoS-sicher). */
    private static final Pattern BUCHSTABE_ZIFFER = Pattern.compile("(?<=\\p{L})(?=\\p{N})|(?<=\\p{N})(?=\\p{L})");
    private static final Set<String> ANREDEN = Set.of("herr", "herrn", "frau", "hr", "fr", "dr");

    private LohnNamensAbgleich() {
    }

    /**
     * Der eine passende Mitarbeiter aus {@code aktive}, sonst leer (kein Name, länger als
     * {@value #MAX_LAENGE} Zeichen, kein Treffer oder mehrdeutig).
     */
    public static Optional<Mitarbeiter> finde(String name, List<Mitarbeiter> aktive) {
        if (name == null || name.isBlank() || name.length() > MAX_LAENGE) {
            return Optional.empty();
        }
        Set<String> woerter = woerter(name);
        if (woerter.isEmpty()) {
            return Optional.empty();
        }
        List<Mitarbeiter> voll = aktive.stream()
                .filter(m -> !woerter(m.getNachname()).isEmpty() && !woerter(m.getVorname()).isEmpty())
                .filter(m -> woerter.containsAll(woerter(m.getNachname()))
                        && woerter.containsAll(woerter(m.getVorname())))
                .toList();
        if (!voll.isEmpty()) {
            return voll.size() == 1 ? Optional.of(voll.get(0)) : Optional.empty();
        }
        List<Mitarbeiter> nurNachname = aktive.stream()
                .filter(m -> !woerter(m.getNachname()).isEmpty() && woerter.containsAll(woerter(m.getNachname())))
                .toList();
        if (nurNachname.size() != 1) {
            return Optional.empty();
        }
        Mitarbeiter kandidat = nurNachname.get(0);
        Set<String> rest = new HashSet<>(woerter);
        rest.removeAll(woerter(kandidat.getNachname()));
        Set<String> vorname = woerter(kandidat.getVorname());
        boolean restPasst = rest.stream().allMatch(w -> ANREDEN.contains(w) || vorname.contains(w)
                || (w.length() <= MAX_KUERZEL && vorname.stream().anyMatch(v -> v.startsWith(w))));
        return restPasst ? Optional.of(kandidat) : Optional.empty();
    }

    /**
     * Rückfall ohne KI-Antwort: der eine aktive Mitarbeiter, dessen Nachname als ganze Wörter im
     * Dateinamen steht. Passen mehrere, entscheidet der Vorname (alle Wörter ebenfalls im Dateinamen);
     * bleibt es mehrdeutig, ist es kein Treffer. Teilwörter zählen nie („Mustermannsen“ ist nicht
     * „Mustermann“). Leer bei fehlendem oder über {@value #MAX_DATEINAME_LAENGE} Zeichen langem Namen.
     */
    public static Optional<Mitarbeiter> findeImDateinamen(String dateiname, List<Mitarbeiter> aktive) {
        if (dateiname == null || dateiname.isBlank() || dateiname.length() > MAX_DATEINAME_LAENGE) {
            return Optional.empty();
        }
        Set<String> woerter = dateinamenWoerter(dateiname);
        List<Mitarbeiter> nachname = aktive.stream()
                .filter(m -> !woerter(m.getNachname()).isEmpty() && woerter.containsAll(woerter(m.getNachname())))
                .toList();
        if (nachname.size() == 1) {
            return Optional.of(nachname.get(0));
        }
        List<Mitarbeiter> mitVorname = nachname.stream()
                .filter(m -> !woerter(m.getVorname()).isEmpty() && woerter.containsAll(woerter(m.getVorname())))
                .toList();
        return mitVorname.size() == 1 ? Optional.of(mitVorname.get(0)) : Optional.empty();
    }

    /** Wörter wie bei {@link #woerter}, zusätzlich getrennt zwischen Buchstaben und Ziffern („Mustermann2026“). */
    private static Set<String> dateinamenWoerter(String dateiname) {
        Set<String> ergebnis = new HashSet<>();
        for (String wort : woerter(dateiname)) {
            ergebnis.addAll(Arrays.asList(BUCHSTABE_ZIFFER.split(wort)));
        }
        ergebnis.remove("");
        return ergebnis;
    }

    private static Set<String> woerter(String text) {
        String normal = EmailSuchNormalisierung.normalisiere(text);
        if (normal.isEmpty()) {
            return Set.of();
        }
        Set<String> ergebnis = new HashSet<>(Arrays.asList(TRENNER.split(normal)));
        ergebnis.remove("");
        return ergebnis;
    }
}
