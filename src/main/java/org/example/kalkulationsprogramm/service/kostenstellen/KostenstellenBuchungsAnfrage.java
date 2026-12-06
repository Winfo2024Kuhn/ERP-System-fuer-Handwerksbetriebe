package org.example.kalkulationsprogramm.service.kostenstellen;

import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung.Filter;
import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung.Quelle;
import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung.Sortierung;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Geprüfte Eingaben der Buchungsliste einer Kostenstelle. Nimmt die Parameter als Text, damit auch
 * „abc“ als Jahr eine verständliche Meldung bekommt, und begrenzt Seite und Seitengröße.
 *
 * @param suche getrimmt; {@code null}, wenn kürzer als {@value #SUCHE_MIN}
 */
public record KostenstellenBuchungsAnfrage(Integer jahr, Integer monat, String suche, Long lieferantId,
        Quelle quelle, Sortierung sortierung, int seite, int seitenGroesse) {

    public static final int GROESSE_STANDARD = 25;
    static final int GROESSE_MAX = 100;
    /** Höchste Seite; mit {@link #GROESSE_MAX} bleibt der Versatz sicher im Zahlenbereich von {@code int}. */
    static final int SEITE_MAX = 1_000_000;
    static final int SUCHE_MIN = 2;
    static final int SUCHE_MAX = 200;
    static final int JAHR_MIN = 2000;
    static final int JAHR_MAX = 2100;
    private static final String MONAT_UNGUELTIG = "Bitte einen Monat von 1 bis 12 wählen.";

    /** Die Filter so, wie sie der Client schickt. */
    public record Eingabe(String jahr, String monat, String suche, String lieferantId, String quelle,
            String sortierung) {
    }

    /** Geprüftes Jahr mit optionalem Monat; beide {@code null} = kein Zeitraum gewählt. */
    public record Zeitraum(Integer jahr, Integer monat) {
    }

    /** @throws ResponseStatusException 400 mit einem Satz für den Nutzer */
    public static KostenstellenBuchungsAnfrage von(Eingabe eingabe, int page, int size) {
        Zeitraum zeitraum = zeitraum(eingabe.jahr(), eingabe.monat());
        return new KostenstellenBuchungsAnfrage(zeitraum.jahr(), zeitraum.monat(), suche(eingabe.suche()),
                lieferantId(eingabe.lieferantId()),
                auswahl(Quelle.class, eingabe.quelle(), null),
                auswahl(Sortierung.class, eingabe.sortierung(), Sortierung.DATUM_AB),
                Math.clamp(page, 0, SEITE_MAX), Math.clamp(size, 1, GROESSE_MAX));
    }

    /** @throws ResponseStatusException 400, wenn Jahr oder Monat nicht passen oder der Monat ohne Jahr kommt */
    public static Zeitraum zeitraum(String jahr, String monat) {
        Integer j = zahl(jahr, JAHR_MIN, JAHR_MAX, "Bitte ein Jahr zwischen 2000 und 2100 wählen.");
        if (j == null && !leer(monat)) {
            throw ungueltig("Bitte zum Monat auch ein Jahr wählen.");
        }
        return new Zeitraum(j, zahl(monat, 1, 12, MONAT_UNGUELTIG));
    }

    /** @throws ResponseStatusException 400, wenn der Monat nicht zwischen 1 und 12 liegt */
    public static void pruefeMonat(Integer monat) {
        if (monat != null && (monat < 1 || monat > 12)) {
            throw ungueltig(MONAT_UNGUELTIG);
        }
    }

    /** Erste Zeile der Seite (ab 0). */
    public int versatz() {
        return Math.toIntExact((long) seite * seitenGroesse);
    }

    public Filter filter(long kostenstelleId) {
        return new Filter(kostenstelleId, jahr, monat, suche, lieferantId, quelle);
    }

    private static String suche(String suche) {
        String text = suche == null ? "" : suche.trim();
        if (text.length() > SUCHE_MAX) {
            throw ungueltig("Der Suchbegriff ist zu lang.");
        }
        return text.length() < SUCHE_MIN ? null : text;
    }

    private static Long lieferantId(String text) {
        if (leer(text)) {
            return null;
        }
        try {
            long id = Long.parseLong(text.trim());
            if (id > 0) {
                return id;
            }
        } catch (NumberFormatException e) {
            // gleiche Meldung wie bei 0 oder negativ
        }
        throw ungueltig("Diesen Lieferanten gibt es nicht.");
    }

    private static <E extends Enum<E>> E auswahl(Class<E> typ, String text, E standard) {
        if (leer(text)) {
            return standard;
        }
        for (E wert : typ.getEnumConstants()) {
            if (wert.name().equals(text.trim())) {
                return wert;
            }
        }
        throw ungueltig("Diese Auswahl gibt es nicht.");
    }

    private static Integer zahl(String text, int min, int max, String meldung) {
        if (leer(text)) {
            return null;
        }
        try {
            int wert = Integer.parseInt(text.trim());
            if (wert >= min && wert <= max) {
                return wert;
            }
        } catch (NumberFormatException e) {
            // gleiche Meldung wie außerhalb des Bereichs
        }
        throw ungueltig(meldung);
    }

    private static boolean leer(String text) {
        return text == null || text.isBlank();
    }

    private static ResponseStatusException ungueltig(String meldung) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, meldung);
    }
}
