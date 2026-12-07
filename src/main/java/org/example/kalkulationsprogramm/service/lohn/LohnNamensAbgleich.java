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
 */
public final class LohnNamensAbgleich {

    /** Längere Namen sind keine Namen; schützt vor riesigen KI-Antworten. */
    static final int MAX_LAENGE = 200;
    /** Längere Restwörter sind kein Kürzel: „Max“ ist nicht „Maximilian“. */
    private static final int MAX_KUERZEL = 2;
    private static final Pattern TRENNER = Pattern.compile("[^\\p{L}\\p{N}]++");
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
