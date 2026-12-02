package org.example.kalkulationsprogramm.service.zeitbericht;

import org.example.kalkulationsprogramm.domain.KorrekturTyp;
import org.example.kalkulationsprogramm.service.Urlaubskonto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * Inhalt eines Mitarbeiter-Berichts (Stundenzettel) für einen Zeitraum, der spätestens gestern endet.
 *
 * <p>Alle Stundenwerte liegen auf Hundertstel gerundet vor (wie {@code anzahl_in_stunden} der Buchungen und die
 * Stunden der Abwesenheiten). Summen, Wochen, Monate und das Stundenkonto werden <em>aus den Tagen</em>
 * abgeleitet – so ergeben die gedruckten Zeilen immer exakt die gedruckten Summen.
 *
 * @param korrekturen        nicht stornierte Zeitkonto-Korrekturen (Stunden und Urlaub) mit Datum im Zeitraum
 * @param stundenkontoVorher Plus-/Minusstunden seit Eintritt bis zum Vortag des Zeitraums, inkl. Korrekturen
 * @param urlaub             Urlaubskonto des Jahres, in dem der Zeitraum endet (heutiger Stand)
 * @param urlaubVorher       Urlaub im Jahr des Urlaubskontos vor dem Zeitraum (für „Monat für Monat“)
 * @param ohneStundenkonto   {@code true} bei Geschäftsführern: sie führen kein Stundenkonto, der Bericht zeigt
 *                           dann weder Stundenkonto-Rechnung noch Stundenkonto-Spalte
 */
public record MitarbeiterBerichtDaten(String name, LocalDate von, LocalDate bis, List<Tag> tage,
        List<Korrektur> korrekturen, BigDecimal stundenkontoVorher, Urlaubskonto urlaub, UrlaubVorher urlaubVorher,
        boolean ohneStundenkonto) {

    public MitarbeiterBerichtDaten {
        tage = List.copyOf(tage);
        korrekturen = List.copyOf(korrekturen);
    }

    /** Bericht mit Stundenkonto (alle außer Geschäftsführern). */
    public MitarbeiterBerichtDaten(String name, LocalDate von, LocalDate bis, List<Tag> tage,
            List<Korrektur> korrekturen, BigDecimal stundenkontoVorher, Urlaubskonto urlaub,
            UrlaubVorher urlaubVorher) {
        this(name, von, bis, tage, korrekturen, stundenkontoVorher, urlaub, urlaubVorher, false);
    }

    /** Kacheln oben: jeweils exakt die Summe der Tageszeilen. */
    public Summen summen() {
        return Summen.aus(tage);
    }

    /** Stand vorher + Plus/Minus im Zeitraum + Stundenkorrekturen = Stand am Ende. */
    public Stundenkonto stundenkonto() {
        return new Stundenkonto(von.minusDays(1), stundenkontoVorher, summen().differenz(),
                stundenKorrekturen(korrekturen), bis);
    }

    /** Wochen Montag bis Sonntag; am Rand des Zeitraums nur mit den Tagen im Zeitraum. */
    public List<BerichtAbschnitte.Abschnitt> wochen() {
        return BerichtAbschnitte.wochen(tage);
    }

    /** Ein Eintrag je (angebrochenem) Kalendermonat, Stundenkonto und Resturlaub fortlaufend. */
    public List<BerichtMonate.Monat> monate() {
        return BerichtMonate.aus(this);
    }

    static BigDecimal summe(Stream<BigDecimal> werte) {
        return werte.reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    static BigDecimal stundenKorrekturen(List<Korrektur> korrekturen) {
        return summe(korrekturen.stream().filter(Korrektur::istStunden).map(Korrektur::wert));
    }

    /**
     * Ein Kalendertag.
     *
     * @param soll            Sollstunden laut Zeitkonto (Feiertag zählt als bezahlter Arbeitstag)
     * @param arbeit          Summe der Buchungsstunden ohne Pausen (je Buchung wie {@code anzahl_in_stunden})
     * @param abwesenheiten   Urlaub, Krankheit, Fortbildung, Zeitausgleich an diesem Tag (meist keine oder eine)
     * @param feiertag        Name des Feiertags, sonst {@code null}
     * @param feiertagStunden Feiertagsgutschrift
     */
    public record Tag(LocalDate datum, BigDecimal soll, BigDecimal arbeit, List<Abwesend> abwesenheiten,
            String feiertag, BigDecimal feiertagStunden) {

        public Tag {
            abwesenheiten = List.copyOf(abwesenheiten);
        }

        /** Gutschrift aus Abwesenheiten (ohne Zeitausgleich) plus Feiertagsgutschrift. */
        public BigDecimal gutschrift() {
            return summe(abwesenheiten.stream().map(Abwesend::gutschrift)).add(feiertagStunden);
        }

        /** Gestempelte Arbeit + Gutschrift. Zeitausgleich zählt nicht – der Tag baut Überstunden ab. */
        public BigDecimal ist() {
            return arbeit.add(gutschrift());
        }

        public BigDecimal differenz() {
            return ist().subtract(soll);
        }

        /** Urlaub in Tagen (halber Tag 0,5). */
        public BigDecimal urlaubTage() {
            return tage(Abwesenheitsart.URLAUB);
        }

        /** Tage einer Abwesenheitsart an diesem Tag (0, 0,5 oder 1). */
        public BigDecimal tage(Abwesenheitsart art) {
            return summe(abwesenheiten.stream().filter(a -> a.art() == art).map(Abwesend::tage));
        }

        /** Feiertag in Tagen: voller Feiertag 1, halber (Gutschrift unter dem Soll) 0,5, ohne Gutschrift 0. */
        public BigDecimal feiertagTage() {
            if (feiertagStunden.signum() <= 0) {
                return BigDecimal.ZERO;
            }
            return feiertagStunden.compareTo(soll) < 0 ? new BigDecimal("0.5") : BigDecimal.ONE;
        }

        /** Was in der Spalte „Abwesenheit“ steht: ein Feiertag geht vor, sonst die erste Abwesenheit. */
        public Abwesenheitsart art() {
            if (feiertag != null) {
                return Abwesenheitsart.FEIERTAG;
            }
            return abwesenheiten.isEmpty() ? null : abwesenheiten.get(0).art();
        }
    }

    /**
     * Eine Abwesenheit an einem Tag.
     *
     * @param stunden gebuchte Stunden
     * @param tage    Anteil eines Tages (0,5 oder 1) – Urlaub wie im Urlaubskonto, die übrigen Arten nach
     *                derselben Regel ({@code UrlaubstageRechner.anteil}: höchstens halbes Tagessoll = ½ Tag)
     */
    public record Abwesend(Abwesenheitsart art, BigDecimal stunden, BigDecimal tage) {

        /** Stunden, die ins Ist zählen: alles außer Zeitausgleich. */
        public BigDecimal gutschrift() {
            return art.zaehltInsIst() ? stunden : BigDecimal.ZERO;
        }
    }

    /**
     * Urlaub im Jahr des Urlaubskontos vor Beginn des Zeitraums.
     *
     * @param tage        genommene Urlaubstage
     * @param korrekturen Summe der Urlaubskorrekturen
     */
    public record UrlaubVorher(BigDecimal tage, BigDecimal korrekturen) {

        public static final UrlaubVorher KEINER = new UrlaubVorher(BigDecimal.ZERO, BigDecimal.ZERO);
    }

    /**
     * Summen über Tage – für die Kacheln (ganzer Zeitraum), Wochen und Monate. Stunden für Soll, Arbeit und Ist,
     * Abwesenheiten in Tagen.
     */
    public record Summen(BigDecimal soll, BigDecimal arbeit, BigDecimal ist, BigDecimal urlaubTage,
            BigDecimal krankTage, BigDecimal fortbildungTage, BigDecimal feiertagTage) {

        static Summen aus(List<Tag> tage) {
            return new Summen(summe(tage, Tag::soll), summe(tage, Tag::arbeit), summe(tage, Tag::ist),
                    summe(tage, Tag::urlaubTage), summe(tage, t -> t.tage(Abwesenheitsart.KRANK)),
                    summe(tage, t -> t.tage(Abwesenheitsart.FORTBILDUNG)), summe(tage, Tag::feiertagTage));
        }

        public BigDecimal differenz() {
            return ist.subtract(soll);
        }

        /** Was die Abschnitte (Woche) in der Spalte „Abwesenheit“ zeigen: Ist minus Arbeit. */
        public BigDecimal gutschrift() {
            return ist.subtract(arbeit);
        }

        private static BigDecimal summe(List<Tag> tage, Function<Tag, BigDecimal> wert) {
            return MitarbeiterBerichtDaten.summe(tage.stream().map(wert));
        }
    }

    /**
     * Rechnung des Stundenkontos, wie sie gedruckt wird.
     *
     * @param standVorherAm Vortag des Zeitraums
     * @param korrekturen   Summe der Stundenkorrekturen im Zeitraum
     */
    public record Stundenkonto(LocalDate standVorherAm, BigDecimal standVorher, BigDecimal plusMinus,
            BigDecimal korrekturen, LocalDate standAm) {

        public BigDecimal stand() {
            return standVorher.add(plusMinus).add(korrekturen);
        }
    }

    /**
     * Eine Zeitkonto-Korrektur im Zeitraum.
     *
     * @param wert  Stunden (Typ STUNDEN) bzw. Urlaubstage (Typ URLAUB), mit Vorzeichen
     * @param grund vom Büro eingetragener Grund, kann {@code null} sein
     */
    public record Korrektur(LocalDate datum, KorrekturTyp typ, BigDecimal wert, String grund) {

        /** Nur Stundenkorrekturen zählen ins Stundenkonto (wie {@code MonatsSaldoService}). */
        public boolean istStunden() {
            return typ == KorrekturTyp.STUNDEN;
        }
    }
}
