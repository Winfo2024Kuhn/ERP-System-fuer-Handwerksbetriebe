package org.example.kalkulationsprogramm.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.AusgelesenePosition;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.PositionsSuchtext;
import org.example.kalkulationsprogramm.service.fassung.Fassungen;
import org.springframework.stereotype.Component;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Entscheidet, welche Lieferanten-Dokumente zu einer Dokumentenkette gehören
 * (Angebot → Auftragsbestätigung → Lieferschein → Rechnung → Gutschrift).
 *
 * <p>Früher zählte nur eine einzige Referenznummer. Angebote tragen aber noch
 * keine Bestellnummer, und viele Auftragsbestätigungen nennen die
 * Angebotsnummer nicht – solche Paare blieben unverknüpft. Deshalb sammelt der
 * Abgleich jetzt mehrere Hinweise und vergibt Punkte:
 *
 * <ul>
 *   <li><b>Sicher</b> (immer verknüpfen): Ein Dokument nennt die Nummer des
 *       anderen (in beide Richtungen), oder beide tragen dieselbe
 *       Bestellnummer. Für Rechnung → AB/Lieferschein zählt zusätzlich jede
 *       gemeinsame Nummer (Ziffernfolge ab 5 Stellen), wenn sie trennscharf ist:
 *       nicht über Monate verstreut (sonst ist es meist die Kundennummer) und
 *       das Rechnungsdatum passt zur Lieferung. So hängen auch Teillieferungen
 *       (1 Rechnung, n Lieferscheine) und Teilrechnungen (n Rechnungen, 1 AB)
 *       zusammen.</li>
 *   <li><b>Hinweis</b>: gleiche Kommission/Bauvorhaben, gleicher Betrag,
 *       gleiche Positionen (Artikelnummer oder Bezeichnung, mit Menge und
 *       zeitlicher Nähe, siehe {@link PositionsVergleich}; allein höchstens
 *       {@link #MAX_POSITIONSPUNKTE} Punkte). Zählt nur, wenn das Datum zur Kette passt;
 *       fehlt ein Datum, braucht es mindestens zwei Merkmale. Geliefert wird
 *       höchstens ein Kandidat – und nur, wenn er eindeutig vorne liegt. Der
 *       Aufrufer hängt ihn nur an, wenn noch kein Vorgänger dieses Typs da ist.
 *       Rechnungen bekommen keinen Hinweis-Treffer mehr: Eine falsch
 *       angehängte Rechnung lässt eine Bestellung als erledigt erscheinen.
 *       Solche Paare zeigt die Bestellübersicht nur als Vorschlag.</li>
 * </ul>
 *
 * <p><b>Werkstoffzeugnisse</b> hängen am Lieferschein (oder an der AB, solange
 * kein Lieferschein da ist). Sicher sind sie zusätzlich über eine gleiche
 * Charge. Als Hinweis zählt vor allem der zeitliche Abstand: Maßgeblich ist der
 * kleinere Abstand von Zeugnisdatum oder Eingangsdatum zum Lieferschein – das
 * Datum auf dem Zeugnis ist oft das Prüfdatum im Werk und Monate alt, der
 * Eingang liegt dagegen dicht an der Lieferung. Nähe allein verknüpft nie.
 *
 * <p>Von Hand gelöste Paare (siehe {@link Merkmalspeicher#sperre}) verknüpft
 * der Abgleich nie wieder.
 *
 * <p>Ein geändertes Angebot (Revision) hängt am ursprünglichen Angebot – so
 * landen beide in derselben Kette. Weil das ältere Angebot stets der Vorgänger
 * ist, entsteht keine Verknüpfung in beide Richtungen.
 *
 * <p>Kommission, weitere Referenzen und Positionen liest der Abgleich aus
 * der gespeicherten KI-Antwort. So profitieren auch bereits analysierte
 * Dokumente beim Neu-Verknüpfen, ohne dass die KI noch einmal laufen muss. Hat
 * ein Beleg keine KI-Antwort (E-Rechnung), zählen seine gespeicherten
 * Positionen ({@link GespeichertePositionen}).
 *
 * <p>Nummern, die nur im sichtbaren Text einer E-Rechnung stehen, sucht
 * {@code service/textbezug/} mit denselben Regeln für Datum und Streuung.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LieferantDokumentAbgleich {

    static final int PUNKTE_NUMMERNBEZUG = 100;
    static final int PUNKTE_GLEICHE_BESTELLNUMMER = 80;
    static final int SCHWELLE_SICHER = 80;

    public static final int PUNKTE_KOMMISSION = 40;
    static final int PUNKTE_BETRAG = 40;
    static final int PUNKTE_ARTIKEL = 40;
    static final int PUNKTE_EINZELARTIKEL = 20;
    /** Viele gleiche Positionen (siehe {@link PositionsVergleich.Ergebnis#stark()}). */
    static final int PUNKTE_POSITIONEN_STARK = 60;
    /** Die gleichen Positionen haben überwiegend auch die gleiche Menge. */
    static final int PUNKTE_GLEICHE_MENGEN = 20;
    /** Gleiche Positionen und die Belege liegen zeitlich dicht beieinander. */
    static final int PUNKTE_POSITIONEN_ZEITNAH = 10;
    static final int TAGE_POSITIONEN_ZEITNAH = 30;
    /**
     * Obergrenze für Positionen allein – bewusst unter {@link #SCHWELLE_REVISION} und
     * {@link #SCHWELLE_HINWEIS_OHNE_DATUM}: Zwei Angebote mit derselben Stahlliste sind
     * noch keine Revision, und ohne Datum braucht es weiter ein zweites Merkmal.
     */
    static final int MAX_POSITIONSPUNKTE = 70;
    static final int SCHWELLE_HINWEIS = 40;
    /** Ohne Datum fehlt die zeitliche Grenze – dann reicht ein einzelnes Merkmal nicht. */
    static final int SCHWELLE_HINWEIS_OHNE_DATUM = 80;
    /**
     * Zwei Angebote desselben Bauvorhabens sind nicht automatisch Revisionen
     * voneinander – deshalb braucht eine Revision mindestens zwei Merkmale.
     */
    static final int SCHWELLE_REVISION = 80;
    public static final int PUNKTE_NUMMERNSTAMM = 40;

    /** Werkstoffzeugnis: gleicher Werkstoff und gleiche Abmessung in einer Position. */
    static final int PUNKTE_WERKSTOFF_ABMESSUNG = 30;
    /** Werkstoffzeugnis: Punkte für den Abstand zum Lieferschein (nur mit inhaltlichem Treffer). */
    static final int PUNKTE_ZEUGNIS_BIS_3_TAGE = 30;
    static final int PUNKTE_ZEUGNIS_BIS_14_TAGE = 20;
    static final int PUNKTE_ZEUGNIS_BIS_30_TAGE = 10;
    /**
     * Werkstoffzeugnis: Schwelle für einen Hinweis-Treffer. Die Kommission allein (40)
     * reicht nicht – auf einem Bauvorhaben gibt es meist mehrere Lieferscheine.
     */
    static final int SCHWELLE_ZEUGNIS = 60;
    /** Weiter als so viele Tage vom Lieferschein entfernt gibt es für ein Zeugnis keinen Hinweis. */
    static final int TAGE_ZEUGNIS_MAX = 60;

    /**
     * Revisions-Endung einer Belegnummer: "AN-4711-2", "AN 4711 Rev. 3",
     * "AN-4711/b". Possessive Quantifizierer gegen Backtracking (ReDoS).
     */
    private static final Pattern REVISIONS_ENDUNG = Pattern.compile(
            "(?i)[\\s\\-_/.]++((?:rev|v|version|index|idx)[\\s.]*+)?(?:\\d{1,2}|[a-z])$");
    /** Längere Eingaben sind keine Belegnummer – dort keine Endungs-Erkennung. */
    private static final int MAX_NUMMER_LAENGE = 64;

    /**
     * Teilen mehr Kandidaten dieselbe Bestellnummer, ist sie nicht trennscharf –
     * meist hat die KI dann die Kundennummer als Bestellnummer gelesen.
     */
    public static final int MAX_DOKUMENTE_JE_BESTELLNUMMER = 3;

    /** Ziffernkern-Vergleich erst ab dieser Länge, sonst zu viele Zufallstreffer. */
    private static final int MIN_ZIFFERN_KERN = 5;

    /**
     * Kommt eine gemeinsame Nummer bei diesem Lieferanten über mehr Tage verteilt
     * vor, ist sie nicht trennscharf – meist die Kundennummer.
     */
    static final int TAGE_STREUUNG_MAX = 120;
    /** Die Rechnung darf so viele Tage vor dem Lieferschein/der AB liegen (Vorkasse, Rückdatierung). */
    public static final int TAGE_RECHNUNG_VORHER = 10;
    /** … und so viele Tage danach (Sammelrechnungen, Teilrechnungen). */
    public static final int TAGE_RECHNUNG_NACHHER = 150;

    /**
     * Datumsangaben in Nummernfeldern ("telef. vom 05.08.2026", "2026-08-05").
     * Begrenzte Quantifizierer und Ziffern-Grenzen: "99-2-01234" ist kein Datum.
     */
    private static final Pattern DATUM = Pattern.compile(
            "(?<!\\d)(?:\\d{1,2}[./-]\\d{1,2}[./-](?:\\d{4}|\\d{2})|\\d{4}-\\d{1,2}-\\d{1,2})(?!\\d)");
    private static final Pattern ZIFFERNFOLGE = Pattern.compile("\\d++");
    /**
     * Höchstens so viele Ziffern darf ein Kürzel vor der eigentlichen Nummer haben
     * ("RL 12 - 90445744/01": Belegart + Filiale). Eine Jahreszahl ("RE 2026 12345")
     * bleibt Teil der Nummer – sonst fielen gleiche laufende Nummern verschiedener
     * Jahre zusammen.
     */
    private static final int MAX_KUERZEL_ZIFFERN = 3;
    /**
     * Nach dem Kürzel müssen so viele Ziffern übrig bleiben. Kürzere Reste wie
     * "10023" aus "RE 25-10023" sind eine laufende Nummer, deren zweistellige
     * Jahreszahl eben abgeschnitten wurde.
     */
    private static final int MIN_ZIFFERN_OHNE_KUERZEL = 7;
    private static final int MIN_KOMMISSION_LAENGE = 4;
    /** Teilstring-Treffer erst ab dieser Länge, sonst treffen sich "lager" und "lagerhalle". */
    private static final int MIN_KOMMISSION_TEILSTRING = 8;

    private final ObjectMapper objectMapper;
    private final GespeichertePositionen gespeichertePositionen;

    /**
     * Welche Dokumenttypen in der Kette direkt vor dem gegebenen Typ stehen.
     */
    public static List<LieferantDokumentTyp> vorgaengerTypen(LieferantDokumentTyp typ) {
        if (typ == null) {
            return List.of();
        }
        return switch (typ) {
            case RECHNUNG -> List.of(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, LieferantDokumentTyp.LIEFERSCHEIN);
            case GUTSCHRIFT -> List.of(LieferantDokumentTyp.RECHNUNG);
            case LIEFERSCHEIN -> List.of(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG);
            // Zeugnis -> Lieferschein; AB nur, solange der Lieferschein noch fehlt
            case WERKSTOFFZEUGNIS -> List.of(LieferantDokumentTyp.LIEFERSCHEIN,
                    LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG);
            case AUFTRAGSBESTAETIGUNG -> List.of(LieferantDokumentTyp.ANGEBOT);
            // Geändertes Angebot -> ursprüngliches Angebot
            case ANGEBOT -> List.of(LieferantDokumentTyp.ANGEBOT);
            default -> List.of();
        };
    }

    /**
     * Position in der Dokumentenkette (Angebot zuerst). Bewusst explizit statt
     * Enum-Reihenfolge, damit ein Umsortieren des Enums nichts verschiebt.
     */
    public static int kettenRang(LieferantDokumentTyp typ) {
        if (typ == null) {
            return Integer.MAX_VALUE;
        }
        return switch (typ) {
            case ANGEBOT -> 0;
            case AUFTRAGSBESTAETIGUNG -> 1;
            case LIEFERSCHEIN -> 2;
            case WERKSTOFFZEUGNIS -> 3;
            case RECHNUNG -> 4;
            case GUTSCHRIFT -> 5;
            default -> 6;
        };
    }

    /**
     * Ergebnis eines Abgleichs.
     *
     * @param sicher  alle sicheren Vorgänger – immer verknüpfen
     * @param hinweis bester Hinweis-Treffer, nur gesetzt wenn es keinen sicheren gibt
     */
    public record Ergebnis(List<LieferantDokument> sicher, LieferantDokument hinweis) {

        static final Ergebnis LEER = new Ergebnis(List.of(), null);
    }

    /**
     * Zwischenspeicher für die Merkmale eines Abgleich-Laufs. Beim Neu-Verknüpfen
     * vieler Dokumente würde sonst die KI-Antwort jedes Kandidaten für jedes
     * Dokument erneut eingelesen. Nur für einen Lauf verwenden – ändern sich
     * Geschäftsdaten, ist der Inhalt veraltet.
     */
    public static final class Merkmalspeicher {
        private final Map<LieferantGeschaeftsdokument, Merkmale> werte = new IdentityHashMap<>();
        private final Map<Collection<LieferantDokument>, Streuung> streuungen = new IdentityHashMap<>();
        /** Gespeicherte Positionen der Belege ohne KI-Antwort, nach ID der Geschäftsdaten. */
        private final Map<Long, List<AusgelesenePosition>> positionen = new HashMap<>();
        private final Set<String> gesperrt = new HashSet<>();
        /** Überholte Fassungen je geltendem Beleg; siehe {@link #ueberholt}. */
        private final Map<Long, List<LieferantDokument>> ueberholte = new HashMap<>();
        private final Map<Long, Long> geltende = new HashMap<>();

        /**
         * Merkt ein von Hand gelöstes Paar vor: Der Abgleich verknüpft es in diesem
         * Lauf nicht – egal in welcher Richtung.
         */
        public void sperre(Long dokumentId, Long verknuepftId) {
            if (dokumentId != null && verknuepftId != null) {
                gesperrt.add(dokumentId + ":" + verknuepftId);
                gesperrt.add(verknuepftId + ":" + dokumentId);
            }
        }

        /**
         * Merkt vor, dass eine neuere Fassung gilt. Nennt ein Beleg noch die alte Nummer, zählt das für die
         * geltende; Betrag und Artikel der alten zählen nicht mehr.
         */
        public void ueberholt(LieferantDokument alt, Long geltendeId) {
            if (geltende.putIfAbsent(alt.getId(), geltendeId) == null) {
                ueberholte.computeIfAbsent(geltendeId, id -> new ArrayList<>()).add(alt);
            }
        }

        public boolean istUeberholt(LieferantDokument dokument) {
            return geltende.containsKey(dokument.getId());
        }

        /** Wurde dieses Paar von Hand gelöst? */
        public boolean istGesperrt(Long a, Long b) {
            return a != null && b != null && !gesperrt.isEmpty() && gesperrt.contains(a + ":" + b);
        }
    }

    /**
     * Über welchen Zeitraum jede Nummer bei einem Lieferanten vorkommt. Eine
     * Kundennummer steht auf allen Belegen eines Jahres, eine Auftragsnummer nur
     * auf den Belegen einer Bestellung.
     *
     * <p>Rechnungen (mit Gutschriften) und die übrigen Belege zählen getrennt:
     * Zwischen Lieferschein und Rechnung dürfen bis zu
     * {@link #TAGE_RECHNUNG_NACHHER} Tage liegen – das allein ist keine Streuung.
     * Gestreut ist eine Nummer erst, wenn die Lieferscheine/ABs untereinander oder
     * die Rechnungen untereinander weit auseinanderliegen.
     */
    public static final class Streuung {
        static final Streuung LEER = new Streuung(Map.of(), Map.of());

        private final Map<String, LocalDate[]> spannen;
        /** Wie viele ABs/Lieferscheine des Lieferanten die Nummer tragen. */
        private final Map<String, Integer> bestellHaeufigkeit;

        private Streuung(Map<String, LocalDate[]> spannen, Map<String, Integer> bestellHaeufigkeit) {
            this.spannen = spannen;
            this.bestellHaeufigkeit = bestellHaeufigkeit;
        }

        /** Auf wie vielen ABs/Lieferscheinen die Nummer steht – mindestens 1. */
        int haeufigkeit(String nummer) {
            return Math.max(1, bestellHaeufigkeit.getOrDefault(nummer, 0));
        }

        /**
         * Größte Spanne der Nummer – getrennt bei den Rechnungen (inklusive
         * {@code rechnungsDatum}) und den übrigen Belegen (inklusive {@code bestellDatum}).
         */
        long tage(String nummer, LocalDate rechnungsDatum, LocalDate bestellDatum) {
            return Math.max(spanne(schluessel(true, nummer), rechnungsDatum),
                    spanne(schluessel(false, nummer), bestellDatum));
        }

        private long spanne(String schluessel, LocalDate datum) {
            LocalDate[] spanne = spannen.get(schluessel);
            if (spanne == null) {
                return 0;
            }
            LocalDate min = spanne[0].isBefore(datum) ? spanne[0] : datum;
            LocalDate max = spanne[1].isAfter(datum) ? spanne[1] : datum;
            return ChronoUnit.DAYS.between(min, max);
        }

        static String schluessel(boolean rechnung, String nummer) {
            return (rechnung ? "R:" : "B:") + nummer;
        }

        static boolean zaehltAlsRechnung(LieferantDokumentTyp typ) {
            return typ == LieferantDokumentTyp.RECHNUNG || typ == LieferantDokumentTyp.GUTSCHRIFT;
        }
    }

    /**
     * Streuung der Nummern über die gegebenen Dokumente (desselben Lieferanten).
     * Wird je Sammlung im Speicher gemerkt – die Sammlung darf sich während des
     * Laufs nicht ändern.
     */
    public Streuung streuung(Collection<LieferantDokument> dokumente, Merkmalspeicher speicher) {
        if (dokumente == null || dokumente.isEmpty()) {
            return Streuung.LEER;
        }
        Streuung vorhanden = speicher.streuungen.get(dokumente);
        if (vorhanden != null) {
            return vorhanden;
        }
        ladePositionen(dokumente.stream(), speicher);
        Map<String, LocalDate[]> spannen = new HashMap<>();
        Map<String, Integer> bestellHaeufigkeit = new HashMap<>();
        Set<String> gezaehlt = new HashSet<>();
        for (LieferantDokument d : dokumente) {
            if (d == null || d.getGeschaeftsdaten() == null) {
                continue;
            }
            Merkmale m = merkmale(d.getTyp(), d.getGeschaeftsdaten(), speicher);
            // Zeugnisse sind keine Bestellbelege; ihr Datum (Prüfdatum im Werk) würde
            // die Spannen nur verzerren.
            if (m.typ() == LieferantDokumentTyp.WERKSTOFFZEUGNIS) {
                continue;
            }
            if (istBestellDokument(m.typ())) {
                // Zwei Fassungen sind eine Bestellung; doppelt gezählt sähe ihre Nummer unspezifisch aus.
                String bestellung = bestellung(d, m, speicher);
                m.tokens().keySet().stream().filter(n -> gezaehlt.add(bestellung + "|" + n))
                        .forEach(n -> bestellHaeufigkeit.merge(n, 1, Integer::sum));
            }
            if (m.datum() == null) {
                continue;
            }
            boolean rechnung = Streuung.zaehltAlsRechnung(m.typ());
            for (String nummer : m.tokens().keySet()) {
                LocalDate[] spanne = spannen.computeIfAbsent(Streuung.schluessel(rechnung, nummer),
                        n -> new LocalDate[] { m.datum(), m.datum() });
                if (m.datum().isBefore(spanne[0])) {
                    spanne[0] = m.datum();
                }
                if (m.datum().isAfter(spanne[1])) {
                    spanne[1] = m.datum();
                }
            }
        }
        Streuung streuung = new Streuung(spannen, bestellHaeufigkeit);
        speicher.streuungen.put(dokumente, streuung);
        return streuung;
    }

    /** Gleich für alle Fassungen einer Auftragsbestätigung, sonst je Beleg verschieden. */
    private static String bestellung(LieferantDokument d, Merkmale m, Merkmalspeicher speicher) {
        Long geltende = speicher.geltende.get(d.getId());
        if (geltende != null || speicher.ueberholte.containsKey(d.getId())) {
            return "#" + (geltende != null ? geltende : d.getId());
        }
        return Fassungen.moeglich(m.typ()) && m.nummer() != null ? m.typ() + m.nummer()
                : "@" + System.identityHashCode(d);
    }

    public Merkmalspeicher neuerSpeicher() {
        return new Merkmalspeicher();
    }

    /**
     * Lädt die gespeicherten Positionen dieser Belege in den Speicher, soweit sie fehlen. Wer viele
     * Belege nacheinander bewertet, ruft das vorher einmal für alle auf (eine Abfrage).
     */
    public void ladePositionen(Stream<LieferantDokument> dokumente, Merkmalspeicher speicher) {
        gespeichertePositionen.ergaenze(dokumente, speicher.positionen);
    }

    /** Wie {@link #findeVorgaenger(LieferantDokument, LieferantGeschaeftsdokument, Collection, Merkmalspeicher)} mit eigenem Speicher. */
    public Ergebnis findeVorgaenger(LieferantDokument dokument,
            LieferantGeschaeftsdokument geschaeftsdaten, Collection<LieferantDokument> kandidaten) {
        return findeVorgaenger(dokument, geschaeftsdaten, kandidaten, neuerSpeicher());
    }

    /**
     * Sucht unter den Kandidaten die Vorgänger-Dokumente des gegebenen Dokuments.
     *
     * @param dokument        das Dokument, dessen Vorgänger gesucht werden
     * @param geschaeftsdaten seine Geschäftsdaten (können bei der Erstanalyse noch
     *                        nicht am Dokument hängen)
     * @param kandidaten      Dokumente desselben Lieferanten; ungeeignete Typen und
     *                        das Dokument selbst werden ignoriert
     * @param speicher        Merkmal-Zwischenspeicher des laufenden Abgleichs
     */
    public Ergebnis findeVorgaenger(LieferantDokument dokument, LieferantGeschaeftsdokument geschaeftsdaten,
            Collection<LieferantDokument> kandidaten, Merkmalspeicher speicher) {
        if (dokument == null || geschaeftsdaten == null || kandidaten == null) {
            return Ergebnis.LEER;
        }
        List<LieferantDokumentTyp> typen = vorgaengerTypen(dokument.getTyp());
        if (typen.isEmpty()) {
            return Ergebnis.LEER;
        }

        ladePositionen(Stream.concat(kandidaten.stream(), Stream.of(dokument)), speicher);
        Merkmale ich = mitEingang(merkmale(dokument.getTyp(), geschaeftsdaten, speicher), dokument);
        Streuung streuung = streuung(kandidaten, speicher);
        List<Kandidat> bewertbar = new ArrayList<>();
        for (LieferantDokument kandidat : kandidaten) {
            if (kandidat == null || kandidat == dokument || !typen.contains(kandidat.getTyp())
                    || kandidat.getGeschaeftsdaten() == null
                    || (kandidat.getId() != null && kandidat.getId().equals(dokument.getId()))
                    || speicher.istGesperrt(dokument.getId(), kandidat.getId())) {
                continue;
            }
            Merkmale merkmale = merkmale(kandidat.getTyp(), kandidat.getGeschaeftsdaten(), speicher);
            // Bei gleichem Typ (Angebots-Revision) ist nur das ältere Dokument Vorgänger.
            if (kandidat.getTyp() == dokument.getTyp() && !istAelter(kandidat, merkmale, dokument, ich)) {
                continue;
            }
            bewertbar.add(new Kandidat(kandidat, merkmale));
        }

        long gleicheBestellnummer = ich.bestellnummer() == null ? 0
                : bewertbar.stream().filter(k -> ich.bestellnummer().equals(k.merkmale().bestellnummer()))
                        .map(k -> bestellung(k.dokument(), k.merkmale(), speicher)).distinct().count();
        boolean bestellnummerTrennscharf = gleicheBestellnummer > 0
                && gleicheBestellnummer <= MAX_DOKUMENTE_JE_BESTELLNUMMER;
        // Eine Rechnung hängt nur an sicheren Treffern: Eine falsch angehängte Rechnung
        // ließe eine offene Bestellung als erledigt erscheinen.
        boolean nurSicher = dokument.getTyp() == LieferantDokumentTyp.RECHNUNG;

        List<LieferantDokument> sicher = new ArrayList<>();
        List<SichererTreffer> nummernTreffer = new ArrayList<>();
        List<Bewertung> hinweise = new ArrayList<>();
        for (Kandidat k : bewertbar) {
            boolean revision = k.merkmale().typ() == ich.typ();
            // Eine Bestellnummer tragen Angebote nicht – für Revisionen zählt sie nicht.
            Sicherheit sicherheit = sicherheit(ich, k.merkmale(), bestellnummerTrennscharf && !revision, streuung);
            if (sicherheit.punkte() >= SCHWELLE_SICHER) {
                sicher.add(k.dokument());
                if (nutztGemeinsameNummer(ich, k.merkmale())) {
                    nummernTreffer.add(new SichererTreffer(k.dokument(), sicherheit.ueberGemeinsameNummer(),
                            spezifitaet(ich, k.merkmale(), streuung)));
                }
                log.debug("[Abgleich] Sicherer Treffer: Dokument {} -> {} ({} Punkte)",
                        dokument.getId(), k.dokument().getId(), sicherheit.punkte());
                continue;
            }
            if (nurSicher) {
                continue;
            }
            // Ein Zeugnis hängt per Hinweis nur am Lieferschein – an der AB nur über
            // einen sicheren Bezug (z. B. die genannte Auftragsnummer).
            if (istZeugnis(ich) && k.merkmale().typ() != LieferantDokumentTyp.LIEFERSCHEIN) {
                continue;
            }
            int hinweisPunkte = hinweisPunkte(ich, k.merkmale());
            if (revision && gleicherNummernstamm(ich, k.merkmale())) {
                hinweisPunkte += PUNKTE_NUMMERNSTAMM;
            }
            int schwelle = schwelle(ich, k.merkmale(), revision);
            if (hinweisPunkte >= schwelle) {
                hinweise.add(new Bewertung(k.dokument(), hinweisPunkte));
            }
        }

        if (!sicher.isEmpty()) {
            sicher.removeAll(unspezifischeTreffer(nummernTreffer));
            // Ein Zeugnis gehört zur Lieferung: Steht der Lieferschein sicher fest,
            // hängt es nicht zusätzlich an der AB derselben Bestellung.
            if (istZeugnis(ich) && sicher.stream().anyMatch(d -> d.getTyp() == LieferantDokumentTyp.LIEFERSCHEIN)) {
                sicher.removeIf(d -> d.getTyp() == LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG);
            }
            return new Ergebnis(List.copyOf(sicher), null);
        }
        if (hinweise.isEmpty()) {
            return Ergebnis.LEER;
        }

        hinweise.sort(Comparator.comparingInt(Bewertung::punkte).reversed());
        Bewertung beste = hinweise.get(0);
        List<LieferantDokument> gleichauf = hinweise.stream()
                .filter(b -> b.punkte() == beste.punkte())
                .map(Bewertung::dokument)
                .toList();
        if (gleichauf.size() > 1) {
            // Mehrere Fassungen desselben Belegs sind kein Widerspruch: dann gilt die neueste.
            LieferantDokument neueste = neuesteFassung(gleichauf);
            if (neueste != null) {
                log.debug("[Abgleich] Hinweis-Treffer: Dokument {} -> neueste Fassung {}",
                        dokument.getId(), neueste.getId());
                return new Ergebnis(List.of(), neueste);
            }
            log.debug("[Abgleich] Dokument {}: mehrere Kandidaten gleichauf mit {} Punkten – kein Hinweis-Treffer",
                    dokument.getId(), beste.punkte());
            return Ergebnis.LEER;
        }
        log.debug("[Abgleich] Hinweis-Treffer: Dokument {} -> {} ({} Punkte)",
                dokument.getId(), beste.dokument().getId(), beste.punkte());
        return new Ergebnis(List.of(), beste.dokument());
    }

    // ------------------------------------------------------- Einschätzung

    /** Ab dieser Trefferquote gilt ein Paar als sicher – der Import hätte es selbst verknüpft. */
    public static final int QUOTE_SICHER = 95;
    /** Höchste Quote für reine Hinweise: Ohne Nummernbezug bleibt ein Rest Unsicherheit. */
    static final int QUOTE_HINWEIS_MAX = 94;
    static final int ABZUG_ANDERER_LIEFERANT = 25;
    /** Quote bei Nummernbezug – noch sicherer als eine gleiche Bestellnummer. */
    static final int QUOTE_NUMMERNBEZUG = 97;
    /** Je so viele Hinweispunkte steigt ein sicherer Treffer um einen Prozentpunkt. */
    static final int HINWEISPUNKTE_JE_PROZENT_SICHER = 20;
    /** Hinweis-Quote = Sockel + Punkte × Faktor (gedeckelt bei {@link #QUOTE_HINWEIS_MAX}). */
    static final int QUOTE_HINWEIS_SOCKEL = 45;
    static final double QUOTE_HINWEIS_FAKTOR = 0.6;
    /** Nur zeitliche Nähe ohne weiteres Merkmal – reicht für die Sortierung, nicht für die Karte. */
    static final int QUOTE_NUR_ZEITNAH = 25;
    static final int QUOTE_NUR_ZEITLICH_PASSEND = 15;
    static final int QUOTE_OHNE_DATUM = 10;
    static final int TAGE_ZEITNAH = 45;

    /**
     * Einschätzung für die Oberfläche: wie wahrscheinlich ein Vorgänger zum
     * Nachfolger gehört, mit den Gründen in Klartext.
     *
     * @param trefferquote 0–100 %
     * @param sicher       ein Nummernbezug oder eine trennscharfe Bestellnummer
     * @param gruende      kurze, verständliche Begründungen („Gleiche Bestellnummer“)
     */
    public record Einschaetzung(int trefferquote, boolean sicher, List<String> gruende) {
    }

    /**
     * Schätzt ein, wie gut ein Vorgänger (z. B. AB oder Lieferschein) zu einem
     * Nachfolger (z. B. Rechnung) passt. Nutzt dieselben Merkmale und Punkte wie
     * {@link #findeVorgaenger}, liefert aber für jedes Paar eine Quote statt einer
     * Ja/Nein-Entscheidung – auch für Paare, die der Import bewusst nicht verknüpft
     * hat (Gleichstand, fehlendes Datum, anderer Lieferant).
     *
     * @param bestellnummerTrennscharf ob die gemeinsame Bestellnummer unter den
     *                                 Kandidaten selten genug ist, um sicher zu zählen
     *                                 (nur für Bestellnummern ohne 5-stellige Nummer)
     * @param streuung                 Streuung der Nummern beim Lieferanten, siehe
     *                                 {@link #streuung}; {@code null} = nur dieses Paar
     */
    public Einschaetzung schaetzeEin(LieferantDokument nachfolger, LieferantDokument vorgaenger,
            boolean bestellnummerTrennscharf, Streuung streuung, Merkmalspeicher speicher) {
        if (nachfolger == null || vorgaenger == null
                || nachfolger.getGeschaeftsdaten() == null || vorgaenger.getGeschaeftsdaten() == null) {
            return new Einschaetzung(0, false, List.of());
        }
        ladePositionen(Stream.of(nachfolger, vorgaenger), speicher);
        Merkmale ich = mitEingang(merkmale(nachfolger.getTyp(), nachfolger.getGeschaeftsdaten(), speicher),
                nachfolger);
        Merkmale vor = merkmale(vorgaenger.getTyp(), vorgaenger.getGeschaeftsdaten(), speicher);
        List<String> gruende = new ArrayList<>();

        boolean gleicherLieferant = nachfolger.getLieferant() != null && vorgaenger.getLieferant() != null
                && nachfolger.getLieferant().getId() != null
                && nachfolger.getLieferant().getId().equals(vorgaenger.getLieferant().getId());
        if (gleicherLieferant) {
            gruende.add("Gleicher Lieferant");
        } else {
            gruende.add("Anderer Lieferant");
        }

        Sicherheit sicherheit = sicherheitMitAltenFassungen(ich, vorgaenger, bestellnummerTrennscharf,
                streuung != null ? streuung : Streuung.LEER, speicher);
        int sicherePunkte = sicherheit.punkte();
        boolean gleicheBestellnummer = ich.bestellnummer() != null && ich.bestellnummer().equals(vor.bestellnummer());
        if (sicherePunkte >= SCHWELLE_SICHER) {
            gruende.add(sicherheit.grund());
        } else if (gleicheBestellnummer) {
            gruende.add("Gleiche Bestellnummer (bei mehreren Belegen)");
        }

        boolean datumPasst = datumPasst(ich, vor);
        PositionsVergleich.Ergebnis positionen = PositionsVergleich.vergleiche(ich.positionen(), vor.positionen());
        int hinweisPunkte = hinweisPunkte(ich, vor, positionen);
        if (datumPasst) {
            if (kommissionPasst(ich.kommission(), vor.kommission())) {
                gruende.add("Gleiche Kommission");
            }
            if (betragPasst(ich, vor)) {
                gruende.add("Gleicher Betrag");
            }
            if (positionen.passt()) {
                gruende.add(positionen.gleich() == 1 && positionen.kleinere() == 1
                        ? "Gleiche Position"
                        : positionen.gleich() + " von " + positionen.kleinere() + " Positionen gleich");
                if (positionen.mengenPassen()) {
                    gruende.add("Gleiche Mengen");
                }
            }
            if (istZeugnis(ich) && gleicherWerkstoffUndMass(ich, vor)) {
                gruende.add("Gleicher Werkstoff und gleiche Abmessung");
            }
            if (sicherePunkte < SCHWELLE_SICHER && gleicheBestellnummer) {
                // Nicht trennscharf, aber immer noch ein Hinweis
                hinweisPunkte += PUNKTE_KOMMISSION;
            }
        }
        Long zeugnisAbstand = istZeugnis(ich) ? zeugnisAbstand(ich, vor) : null;
        if (zeugnisAbstand != null) {
            gruende.add(!datumPasst ? "Liegt zeitlich zu weit auseinander"
                    : zeugnisAbstand == 0 ? "Am selben Tag"
                    : zeugnisAbstand == 1 ? "1 Tag Abstand" : zeugnisAbstand + " Tage Abstand");
        } else if (ich.datum() != null && vor.datum() != null) {
            long tage = ChronoUnit.DAYS.between(vor.datum(), ich.datum());
            if (!datumPasst) {
                gruende.add("Datum passt nicht zur Bestellung");
            } else if (tage >= 0) {
                gruende.add(tage == 0 ? "Am selben Tag" : tage == 1 ? "1 Tag danach" : tage + " Tage danach");
            }
        } else {
            gruende.add("Datum fehlt");
        }

        int quote;
        boolean sicher = sicherePunkte >= SCHWELLE_SICHER;
        if (sicher) {
            quote = Math.min(100, (sicherePunkte >= PUNKTE_NUMMERNBEZUG ? QUOTE_NUMMERNBEZUG : QUOTE_SICHER)
                    + hinweisPunkte / HINWEISPUNKTE_JE_PROZENT_SICHER);
        } else if (hinweisPunkte > 0) {
            // Ohne Datum fehlt die zeitliche Grenze – der Import verlangt dann doppelt so viel.
            int punkte = hatDatum(ich, vor) ? hinweisPunkte : hinweisPunkte / 2;
            quote = Math.min(QUOTE_HINWEIS_MAX, QUOTE_HINWEIS_SOCKEL + (int) (punkte * QUOTE_HINWEIS_FAKTOR));
        } else if (datumPasst && ich.datum() != null && vor.datum() != null) {
            // Nur zeitliche Nähe: kein Beleg, aber für die Sortierung hilfreich
            long tage = ChronoUnit.DAYS.between(vor.datum(), ich.datum());
            quote = tage >= 0 && tage <= TAGE_ZEITNAH ? QUOTE_NUR_ZEITNAH : QUOTE_NUR_ZEITLICH_PASSEND;
        } else {
            quote = datumPasst ? QUOTE_OHNE_DATUM : 0;
        }
        if (!gleicherLieferant) {
            quote = Math.max(0, quote - ABZUG_ANDERER_LIEFERANT);
            sicher = sicher && quote >= QUOTE_SICHER;
        }
        return new Einschaetzung(quote, sicher, List.copyOf(gruende));
    }

    /** Nennt der Nachfolger noch die Nummer einer überholten Fassung, zählt das für die geltende. */
    private Sicherheit sicherheitMitAltenFassungen(Merkmale ich, LieferantDokument vorgaenger,
            boolean bestellnummerTrennscharf, Streuung streuung, Merkmalspeicher speicher) {
        return Stream.concat(Stream.of(vorgaenger),
                        speicher.ueberholte.getOrDefault(vorgaenger.getId(), List.of()).stream())
                .filter(v -> v.getGeschaeftsdaten() != null)
                .map(v -> sicherheit(ich, merkmale(v.getTyp(), v.getGeschaeftsdaten(), speicher),
                        bestellnummerTrennscharf, streuung))
                .reduce((a, b) -> b.punkte() > a.punkte() ? b : a).orElse(Sicherheit.KEINE);
    }

    /**
     * Was eine Auftragsbestätigung mit einer älteren verbindet. Grundlage für die Frage „Neue Version?“
     * ({@code service/fassung}); verknüpft wird danach nie von selbst.
     *
     * @param nenntErsetzt         die neue nennt die Nummer der alten als ersetzt
     * @param nenntNummer          die neue nennt die Nummer der alten unter ihren Bezügen
     * @param andereBestellnummer  beide tragen eine eigene Bestellnummer, aber verschiedene
     * @param punkte               Hinweispunkte aus Kommission, Betrag, Artikeln, Mengen und Nähe
     * @param gleicheArtikel       Warenpositionen, die auf beiden stehen
     */
    public record Fassungsbezug(boolean nenntErsetzt, boolean nenntNummer, boolean gleicherNummernstamm,
            boolean gleicheBestellnummer, boolean andereBestellnummer, boolean gleicheReferenz,
            boolean gleicheKommission, boolean andereKommission, int punkte, int gleicheArtikel, int artikelNeu,
            int artikelAlt) {
    }

    public Fassungsbezug fassungsbezug(LieferantDokument neu, LieferantDokument alt, Merkmalspeicher speicher) {
        Merkmale n = merkmale(neu.getTyp(), neu.getGeschaeftsdaten(), speicher);
        Merkmale a = merkmale(alt.getTyp(), alt.getGeschaeftsdaten(), speicher);
        // Artikel nur bei nahen Belegen vergleichen, das ist der teure Teil.
        PositionsVergleich.Ergebnis positionen = datumPasst(n, a)
                ? PositionsVergleich.vergleiche(n.positionen(), a.positionen()) : PositionsVergleich.Ergebnis.KEINS;
        boolean kommission = kommissionPasst(n.kommission(), a.kommission());
        return new Fassungsbezug(
                n.ersetztNummer() != null && gleicheZiffern(n.ersetztNummer(), a.nummer()),
                a.nummer() != null && n.referenzen().contains(a.nummer())
                        || datumPasst(n, a) && nenntZiffernkern(n.referenzen(), a.nummer()),
                gleicherNummernstamm(n, a),
                n.bestellnummer() != null && n.bestellnummer().equals(a.bestellnummer()),
                n.bestellnummer() != null && a.bestellnummer() != null && !n.bestellnummer().equals(a.bestellnummer()),
                n.referenzen().stream().anyMatch(a.referenzen()::contains),
                kommission, n.kommission() != null && a.kommission() != null && !kommission,
                hinweisPunkte(n, a, positionen), positionen.gleich(), n.positionen().size(), a.positionen().size());
    }

    /** „1184“ meint „AB 1184“: Beim ausdrücklich ersetzten Beleg schreibt der Lieferant das Kürzel oft nicht mit. */
    private static boolean gleicheZiffern(String genannt, String nummer) {
        return nummer != null && (genannt.equals(nummer)
                || genannt.replaceAll("[^0-9]", "").equals(nummer.replaceAll("[^0-9]", ""))
                        && (genannt.chars().allMatch(Character::isDigit) || nummer.chars().allMatch(Character::isDigit)));
    }

    /**
     * Liegt der Kandidat zeitlich vor dem Dokument? Maßgeblich ist das Belegdatum,
     * bei gleichem oder fehlendem Datum die Reihenfolge des Eingangs (ID).
     */
    private static boolean istAelter(LieferantDokument kandidat, Merkmale kandidatMerkmale,
            LieferantDokument dokument, Merkmale dokumentMerkmale) {
        LocalDate a = kandidatMerkmale.datum();
        LocalDate b = dokumentMerkmale.datum();
        if (a != null && b != null && !a.isEqual(b)) {
            return a.isBefore(b);
        }
        return kandidat.getId() != null && dokument.getId() != null && kandidat.getId() < dokument.getId();
    }

    /**
     * Sind alle gleichauf liegenden Kandidaten Fassungen desselben Angebots oder derselben AB (über
     * Revisions-Verknüpfungen zusammenhängend, egal in welcher Richtung), gilt die
     * neueste. Ungerichtet, weil Änderungen oft alle am Ursprung hängen (Stern:
     * v2 -> v1, v3 -> v1).
     */
    private static LieferantDokument neuesteFassung(List<LieferantDokument> gleichauf) {
        LieferantDokumentTyp typ = gleichauf.getFirst().getTyp();
        if (!Fassungen.moeglich(typ) || gleichauf.stream().anyMatch(d -> d.getTyp() != typ)) {
            return null;
        }
        LieferantDokument neueste = gleichauf.stream()
                .max(Comparator.comparing((LieferantDokument d) -> d.getGeschaeftsdaten().getDokumentDatum(),
                        Comparator.nullsFirst(Comparator.naturalOrder()))
                        .thenComparing(LieferantDokument::getId, Comparator.nullsFirst(Comparator.naturalOrder())))
                .orElse(null);
        if (neueste == null) {
            return null;
        }
        Set<LieferantDokument> erreichbar = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        java.util.ArrayDeque<LieferantDokument> offen = new java.util.ArrayDeque<>();
        offen.add(neueste);
        while (!offen.isEmpty()) {
            LieferantDokument aktuell = offen.poll();
            if (!erreichbar.add(aktuell)) {
                continue;
            }
            fassungsNachbarn(aktuell, gleichauf).forEach(offen::add);
        }
        return erreichbar.containsAll(gleichauf) ? neueste : null;
    }

    /**
     * Belege gleicher Art, die mit dem Dokument in irgendeiner Richtung verknüpft sind. Die
     * Rückrichtung kommt aus {@code verknuepftVon} und – weil das in einem
     * laufenden Stapel nicht im Speicher nachgezogen wird – zusätzlich aus den
     * Verknüpfungen der gleichauf liegenden Kandidaten.
     */
    private static List<LieferantDokument> fassungsNachbarn(LieferantDokument dokument,
            List<LieferantDokument> gleichauf) {
        List<LieferantDokument> nachbarn = new ArrayList<>(dokument.getVerknuepfteDokumente());
        nachbarn.addAll(dokument.getVerknuepftVon());
        gleichauf.stream()
                .filter(k -> k.getVerknuepfteDokumente().contains(dokument))
                .forEach(nachbarn::add);
        return nachbarn.stream().filter(n -> n.getTyp() == dokument.getTyp()).toList();
    }

    // ------------------------------------------------------------------ Punkte

    static final String GRUND_BELEGNUMMER = "Belegnummer wird genannt";
    static final String GRUND_BESTELLNUMMER = "Gleiche Bestellnummer";

    /**
     * @param punkte {@link #PUNKTE_NUMMERNBEZUG}, {@link #PUNKTE_GLEICHE_BESTELLNUMMER} oder 0
     * @param grund  Begründung in Klartext, nur bei Punkten gesetzt
     */
    private record Sicherheit(int punkte, String grund, boolean ueberGemeinsameNummer) {
        static final Sicherheit KEINE = new Sicherheit(0, null, false);

        Sicherheit(int punkte, String grund) {
            this(punkte, grund, false);
        }
    }

    /**
     * @param ueberGemeinsameNummer nur über eine gemeinsame Nummer gefunden (nicht über die Belegnummer)
     * @param spezifitaet           auf wie vielen ABs/Lieferscheinen die genaueste gemeinsame Nummer
     *                              steht; {@code null}, wenn es keine gemeinsame Nummer gibt
     */
    private record SichererTreffer(LieferantDokument dokument, boolean ueberGemeinsameNummer, Integer spezifitaet) {
    }

    /**
     * „Die genauere Nummer gewinnt“: Trifft eine Rechnung Lieferschein A über die
     * Auftragsnummer (steht nur auf A) und Lieferschein B nur über die Kundennummer
     * (steht auf A und B), gehört sie zu A. Bei jungen Lieferanten ist eine
     * Kundennummer noch nicht über Monate verstreut – ohne diese Regel hinge die
     * Rechnung an fremden Bestellungen. Teillieferungen bleiben zusammen: Dort tragen
     * alle Lieferscheine dieselben Nummern und sind gleich genau.
     *
     * <p>Treffer über die Belegnummer werden nie aussortiert, setzen aber den Maßstab.
     * Verglichen wird je Belegart: AB und Lieferschein derselben Bestellung sind keine
     * Konkurrenten – nennt die Rechnung den Lieferschein ausdrücklich, bleibt die AB dran.
     */
    private static List<LieferantDokument> unspezifischeTreffer(List<SichererTreffer> treffer) {
        Map<LieferantDokumentTyp, Integer> genauesteJeTyp = new java.util.EnumMap<>(LieferantDokumentTyp.class);
        for (SichererTreffer t : treffer) {
            if (t.spezifitaet() != null) {
                genauesteJeTyp.merge(t.dokument().getTyp(), t.spezifitaet(), Math::min);
            }
        }
        return treffer.stream()
                .filter(t -> t.ueberGemeinsameNummer() && t.spezifitaet() != null
                        && t.spezifitaet() > genauesteJeTyp.get(t.dokument().getTyp()))
                .map(SichererTreffer::dokument)
                .toList();
    }

    /** Häufigkeit der genauesten trennscharfen Nummer, die beide Belege tragen. */
    private static Integer spezifitaet(Merkmale rechnung, Merkmale vorgaenger, Streuung streuung) {
        if (!datumImRechnungsfenster(rechnung, vorgaenger)) {
            return null;
        }
        Integer beste = null;
        for (Map.Entry<String, NummernToken> eintrag : rechnung.tokens().entrySet()) {
            if (trennscharf(eintrag, vorgaenger, rechnung, streuung)) {
                int haeufigkeit = streuung.haeufigkeit(eintrag.getKey());
                beste = beste == null ? haeufigkeit : Math.min(beste, haeufigkeit);
            }
        }
        return beste;
    }

    private static boolean istBestellDokument(LieferantDokumentTyp typ) {
        return typ == LieferantDokumentTyp.LIEFERSCHEIN || typ == LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG;
    }

    private Sicherheit sicherheit(Merkmale ich, Merkmale vorgaenger, boolean bestellnummerTrennscharf,
            Streuung streuung) {
        if (nenntNummerExakt(ich, vorgaenger.nummer()) || nenntNummerExakt(vorgaenger, ich.nummer())) {
            return new Sicherheit(PUNKTE_NUMMERNBEZUG, GRUND_BELEGNUMMER);
        }
        // Der Ziffernkern ist unschärfer (gleich aufgebaute Nummernkreise verschiedener
        // Firmen) – deshalb nur für ausdrücklich genannte Belegnummern und nur, wenn
        // das Datum zur Kette passt.
        if (datumPasst(ich, vorgaenger) && (nenntZiffernkern(ich.referenzen(), vorgaenger.nummer())
                || nenntZiffernkern(vorgaenger.referenzen(), ich.nummer())
                || nenntNummerOhneKuerzel(ich, vorgaenger)
                || nenntNummerOhneKuerzel(vorgaenger, ich))) {
            return new Sicherheit(PUNKTE_NUMMERNBEZUG, GRUND_BELEGNUMMER);
        }
        if (istZeugnisZuBestellung(ich, vorgaenger)) {
            String charge = gemeinsameCharge(ich, vorgaenger);
            if (charge != null) {
                return new Sicherheit(PUNKTE_NUMMERNBEZUG, "Gleiche Charge " + charge);
            }
        }
        if (nutztGemeinsameNummer(ich, vorgaenger)) {
            String grund = gemeinsameNummer(ich, vorgaenger, streuung);
            if (grund != null) {
                return new Sicherheit(PUNKTE_GLEICHE_BESTELLNUMMER, grund, true);
            }
            // Bestellnummern mit echter Nummer entscheidet allein die Streuung –
            // die feste Höchstzahl je Bestellnummer bräche sonst Teillieferungen.
            if (ich.bestellnummerMitNummer()) {
                return Sicherheit.KEINE;
            }
        }
        if (bestellnummerTrennscharf && ich.bestellnummer() != null
                && ich.bestellnummer().equals(vorgaenger.bestellnummer())) {
            return new Sicherheit(PUNKTE_GLEICHE_BESTELLNUMMER, GRUND_BESTELLNUMMER);
        }
        return Sicherheit.KEINE;
    }

    /**
     * Rechnung bzw. Werkstoffzeugnis zu Lieferschein/AB: Hier zählt auch eine
     * gemeinsame trennscharfe Nummer (meist die Auftragsnummer) als sicher.
     */
    private static boolean nutztGemeinsameNummer(Merkmale ich, Merkmale vorgaenger) {
        return (ich.typ() == LieferantDokumentTyp.RECHNUNG || istZeugnis(ich))
                && istBestellDokument(vorgaenger.typ());
    }

    private static boolean istZeugnisZuBestellung(Merkmale ich, Merkmale vorgaenger) {
        return istZeugnis(ich) && istBestellDokument(vorgaenger.typ());
    }

    private static boolean istZeugnis(Merkmale m) {
        return m.typ() == LieferantDokumentTyp.WERKSTOFFZEUGNIS;
    }

    /** Eine Charge, die auf beiden Belegen steht – oder {@code null}. */
    private static String gemeinsameCharge(Merkmale a, Merkmale b) {
        return a.chargen().stream().filter(b.chargen()::contains).sorted().findFirst().orElse(null);
    }

    private static boolean gleicherWerkstoffUndMass(Merkmale a, Merkmale b) {
        return a.werkstoffMasse().stream().anyMatch(b.werkstoffMasse()::contains);
    }

    /**
     * Kleinerer Abstand in Tagen von Zeugnisdatum oder Eingangsdatum zum Datum des
     * Lieferscheins/der AB; {@code null}, wenn kein Paar von Daten vorliegt.
     */
    private static Long zeugnisAbstand(Merkmale zeugnis, Merkmale vorgaenger) {
        if (vorgaenger.datum() == null) {
            return null;
        }
        Long abstand = null;
        for (LocalDate datum : new LocalDate[] { zeugnis.datum(), zeugnis.eingang() }) {
            if (datum != null) {
                long tage = Math.abs(ChronoUnit.DAYS.between(vorgaenger.datum(), datum));
                abstand = abstand == null ? tage : Math.min(abstand, tage);
            }
        }
        return abstand;
    }

    /** Punkte für die zeitliche Nähe eines Zeugnisses zum Lieferschein. */
    static int zeugnisZeitPunkte(long tage) {
        if (tage <= 3) {
            return PUNKTE_ZEUGNIS_BIS_3_TAGE;
        }
        if (tage <= 14) {
            return PUNKTE_ZEUGNIS_BIS_14_TAGE;
        }
        return tage <= 30 ? PUNKTE_ZEUGNIS_BIS_30_TAGE : 0;
    }

    /** Liegen für das Paar Daten vor, mit denen sich der Abstand prüfen lässt? */
    private static boolean hatDatum(Merkmale ich, Merkmale vorgaenger) {
        return istZeugnis(ich) ? zeugnisAbstand(ich, vorgaenger) != null
                : ich.datum() != null && vorgaenger.datum() != null;
    }

    private static int schwelle(Merkmale ich, Merkmale vorgaenger, boolean revision) {
        if (revision) {
            return SCHWELLE_REVISION;
        }
        if (!hatDatum(ich, vorgaenger)) {
            return SCHWELLE_HINWEIS_OHNE_DATUM;
        }
        return istZeugnis(ich) ? SCHWELLE_ZEUGNIS : SCHWELLE_HINWEIS;
    }

    /**
     * Sucht eine Nummer, die Rechnung und Lieferschein/AB gemeinsam tragen und die
     * trennscharf ist: Das Rechnungsdatum passt zur Lieferung, und die Nummer ist
     * beim Lieferanten nicht über Monate verstreut.
     *
     * @return Begründung oder {@code null}
     */
    private static String gemeinsameNummer(Merkmale rechnung, Merkmale vorgaenger, Streuung streuung) {
        if (!datumImRechnungsfenster(rechnung, vorgaenger)) {
            return null;
        }
        for (Map.Entry<String, NummernToken> eintrag : rechnung.tokens().entrySet()) {
            if (trennscharf(eintrag, vorgaenger, rechnung, streuung)) {
                return grund(eintrag.getKey(), eintrag.getValue(), vorgaenger.tokens().get(eintrag.getKey()),
                        rechnung.typ(), vorgaenger.typ());
            }
        }
        return null;
    }

    /**
     * Rechnung zwischen 10 Tage vor und 150 Tage nach dem Lieferschein/der AB;
     * Werkstoffzeugnis höchstens {@link #TAGE_ZEUGNIS_MAX} Tage entfernt.
     */
    private static boolean datumImRechnungsfenster(Merkmale rechnung, Merkmale vorgaenger) {
        if (istZeugnis(rechnung)) {
            Long abstand = zeugnisAbstand(rechnung, vorgaenger);
            return abstand != null && abstand <= TAGE_ZEUGNIS_MAX && !rechnung.tokens().isEmpty();
        }
        return !rechnung.tokens().isEmpty() && datumImRechnungsfenster(rechnung.datum(), vorgaenger.datum());
    }

    /**
     * Liegt die Rechnung zwischen {@link #TAGE_RECHNUNG_VORHER} Tage vor und
     * {@link #TAGE_RECHNUNG_NACHHER} Tage nach dem Lieferschein/der AB? Fehlt ein Datum: nein.
     */
    public static boolean datumImRechnungsfenster(LocalDate rechnung, LocalDate vorgaenger) {
        if (rechnung == null || vorgaenger == null) {
            return false;
        }
        long abstand = ChronoUnit.DAYS.between(vorgaenger, rechnung);
        return abstand >= -TAGE_RECHNUNG_VORHER && abstand <= TAGE_RECHNUNG_NACHHER;
    }

    /**
     * Ist die Belegnummer eines Lieferscheins/einer AB beim Lieferanten nicht über Monate verstreut
     * (dann ist sie meist die Kundennummer)? Nummern unter {@link #MIN_ZIFFERN_KERN} Ziffern: nein.
     */
    public static boolean belegnummerTrennscharf(String belegnummer, LocalDate rechnung, LocalDate vorgaenger,
            Streuung streuung) {
        String kern = ziffernKern(ohneDatum(belegnummer));
        return kern != null && streuung.tage(kern, rechnung, vorgaenger) <= TAGE_STREUUNG_MAX;
    }

    /** Die Nummer steht auf beiden Belegen und ist beim Lieferanten nicht über Monate verstreut. */
    private static boolean trennscharf(Map.Entry<String, NummernToken> eintrag, Merkmale vorgaenger,
            Merkmale rechnung, Streuung streuung) {
        NummernToken andere = vorgaenger.tokens().get(eintrag.getKey());
        // Ein Zeugnisdatum ist oft das Prüfdatum im Werk – maßgeblich ist dann die Lieferung.
        LocalDate datum = istZeugnis(rechnung) ? vorgaenger.datum() : rechnung.datum();
        return andere != null && eintrag.getValue().passtZu(andere)
                && streuung.tage(eintrag.getKey(), datum, vorgaenger.datum()) <= TAGE_STREUUNG_MAX;
    }

    private static String grund(String nummer, NummernToken rechnung, NummernToken vorgaenger,
            LieferantDokumentTyp eigenerTyp, LieferantDokumentTyp vorgaengerTyp) {
        if (rechnung.felder().contains(Feld.BESTELLNUMMER) && vorgaenger.felder().contains(Feld.BESTELLNUMMER)) {
            return GRUND_BESTELLNUMMER + " " + nummer;
        }
        if (vorgaenger.felder().contains(Feld.BELEGNUMMER)) {
            String wer = eigenerTyp == LieferantDokumentTyp.WERKSTOFFZEUGNIS ? "Zeugnis" : "Rechnung";
            return wer + (vorgaengerTyp == LieferantDokumentTyp.LIEFERSCHEIN ? " nennt Lieferschein "
                    : " nennt Auftragsbestätigung ") + nummer;
        }
        return "Gleiche Auftragsnummer " + nummer;
    }

    private int hinweisPunkte(Merkmale ich, Merkmale vorgaenger) {
        return hinweisPunkte(ich, vorgaenger, PositionsVergleich.vergleiche(ich.positionen(), vorgaenger.positionen()));
    }

    private int hinweisPunkte(Merkmale ich, Merkmale vorgaenger, PositionsVergleich.Ergebnis positionen) {
        if (!datumPasst(ich, vorgaenger)) {
            return 0;
        }
        int punkte = 0;
        if (kommissionPasst(ich.kommission(), vorgaenger.kommission())) {
            punkte += PUNKTE_KOMMISSION;
        }
        if (betragPasst(ich, vorgaenger)) {
            punkte += PUNKTE_BETRAG;
        }
        punkte += positionsPunkte(ich, vorgaenger, positionen);
        if (istZeugnis(ich)) {
            if (gleicherWerkstoffUndMass(ich, vorgaenger)) {
                punkte += PUNKTE_WERKSTOFF_ABMESSUNG;
            }
            // Nähe zählt nur zusammen mit einem inhaltlichen Treffer.
            Long abstand = zeugnisAbstand(ich, vorgaenger);
            if (punkte > 0 && abstand != null) {
                punkte += zeugnisZeitPunkte(abstand);
            }
        }
        return punkte;
    }

    /**
     * Der Vorgänger muss vor dem Dokument liegen (mit etwas Spielraum für
     * Rückdatierungen). Angebote dürfen deutlich älter sein als die AB – zwischen
     * Angebot und Bestellung vergehen oft Monate.
     */
    private boolean datumPasst(Merkmale ich, Merkmale vorgaenger) {
        if (istZeugnis(ich)) {
            Long abstand = zeugnisAbstand(ich, vorgaenger);
            return abstand == null || abstand <= TAGE_ZEUGNIS_MAX;
        }
        if (ich.datum() == null || vorgaenger.datum() == null) {
            return true;
        }
        boolean angebot = vorgaenger.typ() == LieferantDokumentTyp.ANGEBOT;
        LocalDate fruehestens = ich.datum().minusDays(angebot ? 365 : 120);
        LocalDate spaetestens = ich.datum().plusDays(angebot ? 14 : 31);
        return !vorgaenger.datum().isBefore(fruehestens) && !vorgaenger.datum().isAfter(spaetestens);
    }

    private boolean betragPasst(Merkmale ich, Merkmale vorgaenger) {
        // Gutschriften mindern die positive Rechnung; die Betragsgröße muss übereinstimmen.
        boolean nurBetrag = ich.typ() == LieferantDokumentTyp.GUTSCHRIFT;
        return gleich(ich.brutto(), vorgaenger.brutto(), nurBetrag)
                || gleich(ich.netto(), vorgaenger.netto(), nurBetrag);
    }

    private static boolean gleich(BigDecimal a, BigDecimal b, boolean nurBetrag) {
        if (a == null || b == null || a.signum() == 0) {
            return false;
        }
        return nurBetrag ? a.abs().compareTo(b.abs()) == 0 : a.compareTo(b) == 0;
    }

    /**
     * Gleicher Stamm zählt nur, wenn eine Nummer der unveränderte Ursprung ist
     * ("AN-4711" zu "AN-4711-2") oder eine Endung ausdrücklich eine Revision nennt
     * ("Rev. 2"). Sonst hätten fortlaufende Kreise wie "2026-1" und "2026-2"
     * denselben Stamm.
     */
    private static boolean gleicherNummernstamm(Merkmale a, Merkmale b) {
        Nummernstamm x = a.nummernstamm();
        Nummernstamm y = b.nummernstamm();
        if (x == null || y == null || !x.stamm().equals(y.stamm())) {
            return false;
        }
        return x.ohneEndung() != y.ohneEndung() || x.revisionsWort() || y.revisionsWort();
    }

    private static boolean kommissionPasst(String a, String b) {
        if (a == null || b == null) {
            return false;
        }
        if (a.equals(b)) {
            return true;
        }
        String kurz = a.length() <= b.length() ? a : b;
        String lang = kurz == a ? b : a;
        return kurz.length() >= MIN_KOMMISSION_TEILSTRING && lang.contains(kurz);
    }

    /**
     * Punkte für gleiche Positionen (Artikelnummer oder Bezeichnung). Weggefallene
     * oder neue Positionen schaden nicht, solange der Großteil des kleineren
     * Belegs im anderen wiederkehrt. Gleiche Mengen und zeitliche Nähe geben
     * Zuschläge – zusammen ergibt das höchstens einen Hinweis, nie einen
     * sicheren Treffer (der braucht eine Nummer).
     */
    private static int positionsPunkte(Merkmale ich, Merkmale vorgaenger, PositionsVergleich.Ergebnis ergebnis) {
        if (!ergebnis.passt()) {
            return 0;
        }
        int punkte = ergebnis.stark() ? PUNKTE_POSITIONEN_STARK
                : ergebnis.gleich() >= 2 ? PUNKTE_ARTIKEL
                : PUNKTE_EINZELARTIKEL;
        if (ergebnis.mengenPassen()) {
            punkte += PUNKTE_GLEICHE_MENGEN;
        }
        // Gedeckelt wird vor dem Zeitbonus – sonst lägen ein naher und ein ferner
        // Beleg mit gleicher Liste gleichauf.
        punkte = Math.min(punkte, MAX_POSITIONSPUNKTE - PUNKTE_POSITIONEN_ZEITNAH);
        Long abstand = istZeugnis(ich) ? zeugnisAbstand(ich, vorgaenger)
                : ich.datum() != null && vorgaenger.datum() != null
                        ? Math.abs(ChronoUnit.DAYS.between(vorgaenger.datum(), ich.datum()))
                        : null;
        if (abstand != null && abstand <= TAGE_POSITIONEN_ZEITNAH) {
            punkte += PUNKTE_POSITIONEN_ZEITNAH;
        }
        return punkte;
    }

    /**
     * Nennt das Dokument die Belegnummer des anderen, wenn man auf einer Seite das
     * Kürzel weglässt ("90445744/01" zu "RL 12 - 90445744/01")? Unschärfer als der
     * exakte Vergleich – der Aufrufer prüft deshalb vorher das Datum.
     */
    private static boolean nenntNummerOhneKuerzel(Merkmale dokument, Merkmale anderes) {
        if (anderes.nummer() == null) {
            return false;
        }
        Set<String> genannt = new HashSet<>(dokument.referenzen());
        genannt.addAll(dokument.referenzenOhneKuerzel());
        if (dokument.bestellnummer() != null) {
            genannt.add(dokument.bestellnummer());
        }
        return (anderes.nummerOhneKuerzel() != null && genannt.contains(anderes.nummerOhneKuerzel()))
                || dokument.referenzenOhneKuerzel().contains(anderes.nummer())
                || nenntZiffernkern(dokument.referenzenOhneKuerzel(), anderes.nummer())
                || nenntZiffernkern(genannt, anderes.nummerOhneKuerzel());
    }

    /**
     * Nennt das Dokument die Nummer als Referenz? Die eigene Bestellnummer zählt
     * mit ("Ihre Bestellung: Angebot 4711").
     */
    private static boolean nenntNummerExakt(Merkmale dokument, String nummer) {
        return nummer != null && (dokument.referenzen().contains(nummer) || nummer.equals(dokument.bestellnummer()));
    }

    private static boolean nenntZiffernkern(Set<String> referenzen, String nummer) {
        if (nummer == null || referenzen.isEmpty()) {
            return false;
        }
        // "AB 4711234" vs. "4711234": Präfixe schreibt jeder Lieferant anders.
        String kern = ziffernKern(nummer);
        return kern != null && referenzen.stream().map(LieferantDokumentAbgleich::ziffernKern)
                .anyMatch(kern::equals);
    }

    // --------------------------------------------------------------- Merkmale

    private Merkmale merkmale(LieferantDokumentTyp typ, LieferantGeschaeftsdokument gd, Merkmalspeicher speicher) {
        return speicher.werte.computeIfAbsent(gd, g -> merkmale(typ, g, speicher.positionen.get(g.getId())));
    }

    /** @param gespeichert Positionen aus der Datenbank, nur für Belege ohne KI-Antwort; sonst {@code null} */
    private Merkmale merkmale(LieferantDokumentTyp typ, LieferantGeschaeftsdokument gd,
            List<AusgelesenePosition> gespeichert) {
        String nummer = normalisiereNummer(gd.getDokumentNummer());
        String nummerOhneKuerzel = normalisiereNummer(ohneKuerzel(gd.getDokumentNummer()));
        // "telef. vom 05.08.2026" und "Mail vom 7.5" sind keine Bestellnummern
        String bestellnummer = ohneFreitext(normalisiereNummer(ohneDatum(gd.getBestellnummer())));

        Set<String> referenzen = new HashSet<>();
        // Fassungen ohne Kürzel getrennt: Sie zählen nur, wenn das Datum passt.
        Set<String> referenzenOhneKuerzel = new HashSet<>();
        fuegeNummerHinzu(referenzen, referenzenOhneKuerzel, gd.getReferenzNummer());
        fuegeOhneKuerzelHinzu(referenzenOhneKuerzel, gd.getBestellnummer());

        Map<String, NummernToken> tokens = new TreeMap<>();
        sammleNummern(gd.getDokumentNummer(), Feld.BELEGNUMMER, tokens);
        sammleNummern(gd.getBestellnummer(), Feld.BESTELLNUMMER, tokens);
        sammleNummern(gd.getReferenzNummer(), Feld.REFERENZ, tokens);
        boolean bestellnummerMitNummer = tokens.values().stream()
                .anyMatch(t -> t.felder().contains(Feld.BESTELLNUMMER));

        String kommission = null;
        String ersetztNummer = null;
        List<AusgelesenePosition> positionen = gespeichert;
        JsonNode json = leseKiAntwort(gd.getAiRawJson());
        if (json != null) {
            JsonNode weitere = json.get("weitereReferenzen");
            if (weitere != null && weitere.isArray()) {
                weitere.forEach(r -> {
                    String wert = r.isString() ? r.asString("") : null;
                    fuegeNummerHinzu(referenzen, referenzenOhneKuerzel, wert);
                    sammleNummern(wert, Feld.REFERENZ, tokens);
                });
            } else if (weitere != null && weitere.isString()) {
                for (String teil : weitere.asString("").split("[,;]")) {
                    fuegeNummerHinzu(referenzen, referenzenOhneKuerzel, teil);
                    sammleNummern(teil, Feld.REFERENZ, tokens);
                }
            }
            kommission = normalisiereKommission(text(json, "kommission"));
            ersetztNummer = normalisiereNummer(text(json, "ersetztNummer"));
            positionen = LieferantDokumentPositionService.ausKiAntwort(json);
        }
        if (nummer != null) {
            referenzen.remove(nummer);
        }
        if (nummer != null) {
            referenzenOhneKuerzel.remove(nummer);
        }
        if (nummerOhneKuerzel != null) {
            referenzen.remove(nummerOhneKuerzel);
            referenzenOhneKuerzel.remove(nummerOhneKuerzel);
        }

        LocalDate eingang = gd.getDokument() != null ? eingangsdatum(gd.getDokument()) : null;
        return new Merkmale(typ, nummer, nummerOhneKuerzel, zerlegeNummer(gd.getDokumentNummer()), referenzen,
                referenzenOhneKuerzel, bestellnummer,
                kommission, gd.getDokumentDatum(), gd.getBetragNetto(), gd.getBetragBrutto(),
                PositionsVergleich.merkmale(positionen),
                tokens, bestellnummerMitNummer, eingang, chargen(positionen), werkstoffMasse(positionen),
                ersetztNummer);
    }

    private static LocalDate eingangsdatum(LieferantDokument dokument) {
        return dokument.getUploadDatum() != null ? dokument.getUploadDatum().toLocalDate() : null;
    }

    /**
     * Bei der Erstanalyse hängen die Geschäftsdaten noch nicht am Dokument – das
     * Eingangsdatum kommt dann vom Dokument selbst.
     */
    private static Merkmale mitEingang(Merkmale m, LieferantDokument dokument) {
        if (m.eingang() != null || dokument == null || eingangsdatum(dokument) == null) {
            return m;
        }
        return new Merkmale(m.typ(), m.nummer(), m.nummerOhneKuerzel(), m.nummernstamm(), m.referenzen(),
                m.referenzenOhneKuerzel(), m.bestellnummer(),
                m.kommission(), m.datum(), m.netto(), m.brutto(), m.positionen(), m.tokens(),
                m.bestellnummerMitNummer(), eingangsdatum(dokument), m.chargen(), m.werkstoffMasse(),
                m.ersetztNummer());
    }

    private static Set<String> chargen(List<AusgelesenePosition> positionen) {
        if (positionen == null) {
            return Set.of();
        }
        Set<String> chargen = new HashSet<>();
        for (AusgelesenePosition p : positionen) {
            String charge = p == null ? null : PositionsSuchtext.charge(p.charge());
            if (charge != null) {
                chargen.add(charge);
            }
        }
        return chargen;
    }

    /**
     * „Werkstoff|Abmessung“ je Position. Der Lieferzustand hinter „+“ zählt nicht
     * („S235JR+AR“ = „S235JR“), Leerraum auch nicht („50 x 5“ = „50x5“).
     */
    private static Set<String> werkstoffMasse(List<AusgelesenePosition> positionen) {
        if (positionen == null) {
            return Set.of();
        }
        Set<String> ergebnis = new HashSet<>();
        for (AusgelesenePosition p : positionen) {
            if (p == null) {
                continue;
            }
            String werkstoff = PositionsSuchtext.normalisiere(p.werkstoff());
            String mass = PositionsSuchtext.normalisiere(p.abmessung());
            if (werkstoff == null || mass == null) {
                continue;
            }
            int plus = werkstoff.indexOf('+');
            String kern = (plus > 0 ? werkstoff.substring(0, plus) : werkstoff).replace(" ", "");
            ergebnis.add(kern + "|" + mass.replace(" ", ""));
        }
        return ergebnis;
    }

    /** Woher eine Nummer stammt – nur für die Begründung. */
    private enum Feld {
        BELEGNUMMER, BESTELLNUMMER, REFERENZ
    }

    /**
     * Eine Nummer (Ziffern ohne führende Nullen) mit den Buchstaben ihres Feldes.
     * Der Ziffernkern eines ganzen Feldes trägt die Buchstaben mit ("AB" für
     * "AB-2026-00123"), damit gleich aufgebaute Nummernkreise verschiedener
     * Belegarten nicht zusammenfallen. Eine einzelne Ziffernfolge hat keine.
     */
    private record NummernToken(Set<String> vorsilben, Set<Feld> felder) {

        boolean passtZu(NummernToken andere) {
            if (vorsilben.contains("") || andere.vorsilben.contains("")) {
                return true;
            }
            return vorsilben.stream().anyMatch(andere.vorsilben::contains);
        }
    }

    /**
     * Zerlegt ein Nummernfeld: (a) jede Ziffernfolge ab 5 Stellen, (b) der
     * Ziffernkern des ganzen Feldes ("99-2-01234" → 99201234). Datumsangaben
     * zählen nicht.
     */
    private static void sammleNummern(String feld, Feld art, Map<String, NummernToken> ziel) {
        if (feld == null || feld.isBlank()) {
            return;
        }
        String text = ohneDatum(feld);
        Matcher folge = ZIFFERNFOLGE.matcher(text);
        while (folge.find()) {
            String ziffern = ohneFuehrendeNullen(folge.group());
            if (ziffern.length() >= MIN_ZIFFERN_KERN) {
                merkeNummer(ziel, ziffern, "", art);
            }
        }
        if (text.length() <= MAX_NUMMER_LAENGE) {
            String kern = ohneFuehrendeNullen(text.replaceAll("[^0-9]", ""));
            if (kern.length() >= MIN_ZIFFERN_KERN) {
                merkeNummer(ziel, kern, text.replaceAll("[^A-Za-z]", "").toUpperCase(Locale.ROOT), art);
            }
            // "RL 12 - 90445744/01": Das Kürzel "12" gehört nicht zum Ziffernkern.
            String ohneKuerzel = ohneKuerzel(text);
            if (ohneKuerzel != null) {
                String kurzKern = ohneFuehrendeNullen(ohneKuerzel.replaceAll("[^0-9]", ""));
                if (kurzKern.length() >= MIN_ZIFFERN_KERN) {
                    merkeNummer(ziel, kurzKern, ohneKuerzel.replaceAll("[^A-Za-z]", "").toUpperCase(Locale.ROOT), art);
                }
            }
        }
    }

    private static void merkeNummer(Map<String, NummernToken> ziel, String ziffern, String vorsilbe, Feld art) {
        NummernToken token = ziel.computeIfAbsent(ziffern,
                z -> new NummernToken(new HashSet<>(), EnumSet.noneOf(Feld.class)));
        token.vorsilben().add(vorsilbe);
        token.felder().add(art);
    }

    private static String ohneFuehrendeNullen(String ziffern) {
        return ziffern.replaceFirst("^0++", "");
    }

    /**
     * Freitext wie "MAILVOM75" (aus "Mail vom 7.5") ist keine Bestellnummer:
     * Eine echte Nummer hat mindestens so viele Ziffern wie Buchstaben. Bewusst
     * fallen damit auch Mischtexte wie "BV Halle 3" weg – sie sind eher Kommission
     * als Bestellnummer und verbanden sonst fremde Aufträge.
     */
    static String ohneFreitext(String normalisiert) {
        if (normalisiert == null) {
            return null;
        }
        long ziffern = normalisiert.chars().filter(Character::isDigit).count();
        return ziffern * 2 >= normalisiert.length() ? normalisiert : null;
    }

    /** Der Text ohne Datumsangaben („telef. vom 05.08.2026“) – ein Datum ist keine Belegnummer. */
    public static String ohneDatum(String text) {
        return text == null ? null : DATUM.matcher(text).replaceAll(" ");
    }

    /** Belegnummer ohne Revisions-Endung: "AN-4711-2" und "AN-4711" ergeben "AN4711". */
    static String nummernstamm(String nummer) {
        Nummernstamm stamm = zerlegeNummer(nummer);
        return stamm != null ? stamm.stamm() : null;
    }

    private static Nummernstamm zerlegeNummer(String nummer) {
        if (nummer == null) {
            return null;
        }
        String roh = nummer.trim();
        if (roh.length() > MAX_NUMMER_LAENGE) {
            String normalisiert = normalisiereNummer(roh);
            return normalisiert != null ? new Nummernstamm(normalisiert, true, false) : null;
        }
        java.util.regex.Matcher endung = REVISIONS_ENDUNG.matcher(roh);
        boolean hatEndung = endung.find();
        String stamm = normalisiereNummer(hatEndung ? roh.substring(0, endung.start()) : roh);
        if (stamm == null) {
            return null;
        }
        return new Nummernstamm(stamm, !hatEndung, hatEndung && endung.group(1) != null);
    }

    private JsonNode leseKiAntwort(String aiRawJson) {
        if (aiRawJson == null || aiRawJson.isBlank()) {
            return null;
        }
        try {
            JsonNode json = objectMapper.readTree(aiRawJson);
            return json != null && json.isObject() ? json : null;
        } catch (Exception e) {
            // Nur der Fehlertyp: Jackson-Meldungen zitieren Teile des Inhalts (DSGVO).
            log.debug("[Abgleich] KI-Antwort nicht lesbar: {}", e.getClass().getSimpleName());
            return null;
        }
    }

    private static String text(JsonNode node, String feld) {
        JsonNode wert = node == null ? null : node.get(feld);
        return wert != null && wert.isString() ? wert.asString("") : null;
    }

    /** Merkt die Nummer – und, falls sie ein Kürzel trägt, getrennt ihre Fassung ohne Kürzel. */
    private static void fuegeNummerHinzu(Set<String> ziel, Set<String> ohneKuerzelZiel, String roh) {
        String nummer = normalisiereNummer(roh);
        if (nummer != null) {
            ziel.add(nummer);
        }
        fuegeOhneKuerzelHinzu(ohneKuerzelZiel, roh);
    }

    private static void fuegeOhneKuerzelHinzu(Set<String> ziel, String roh) {
        String ohneKuerzel = normalisiereNummer(ohneKuerzel(roh));
        if (ohneKuerzel != null) {
            ziel.add(ohneKuerzel);
        }
    }

    /**
     * Schneidet ein Kürzel vor der eigentlichen Nummer ab: "RL 12 - 90445744/01" →
     * "90445744/01", "AG 12 - 90421491" → "90421491". Die eigentliche Nummer beginnt
     * mit der ersten Ziffernfolge ab {@link #MIN_ZIFFERN_KERN} Stellen; davor dürfen
     * höchstens {@link #MAX_KUERZEL_ZIFFERN} Ziffern stehen, danach mindestens
     * {@link #MIN_ZIFFERN_OHNE_KUERZEL}. Ohne Ziffern im Kürzel
     * ("AB 4711234") gibt es nichts abzuschneiden – das erledigt schon die
     * Normalisierung.
     *
     * @return die Nummer ohne Kürzel oder {@code null}, wenn es keines gibt
     */
    static String ohneKuerzel(String nummer) {
        if (nummer == null || nummer.length() > MAX_NUMMER_LAENGE) {
            return null;
        }
        String text = ohneDatum(nummer);
        Matcher folge = ZIFFERNFOLGE.matcher(text);
        while (folge.find()) {
            if (folge.group().length() >= MIN_ZIFFERN_KERN) {
                long kuerzelZiffern = text.substring(0, folge.start()).chars().filter(Character::isDigit).count();
                String rest = text.substring(folge.start());
                long restZiffern = rest.chars().filter(Character::isDigit).count();
                return kuerzelZiffern > 0 && kuerzelZiffern <= MAX_KUERZEL_ZIFFERN
                        && restZiffern >= MIN_ZIFFERN_OHNE_KUERZEL ? rest : null;
            }
        }
        return null;
    }

    /**
     * Räumt ein Nummernfeld aus der KI-Antwort auf, bevor es gespeichert wird:
     * Leerraum zusammenziehen ("RL 12 -  904" → "RL 12 - 904"). Werte ohne echte
     * Nummer verwirft es – ein reines Datum ("17.09.2026" aus "Bestellung vom"),
     * reiner Text ("KUGR" = Kundenkürzel, "tel", "KOM: Halle vom 18.09.2026") und
     * Text über {@link #MAX_NUMMER_LAENGE} Zeichen.
     * Die gedruckte Schreibweise bleibt sonst erhalten, damit man den Beleg wiederfindet.
     *
     * @return bereinigter Wert oder {@code null}
     */
    public static String bereinigeNummernfeld(String roh) {
        if (roh == null) {
            return null;
        }
        String wert = roh.replaceAll("\\s++", " ").trim();
        // Längerer Text ist ein Satz ("Bestellung vom … telefonisch durch …"), keine Nummer.
        if (wert.isEmpty() || wert.length() > MAX_NUMMER_LAENGE) {
            return null;
        }
        return ohneDatum(wert).chars().anyMatch(Character::isDigit) ? wert : null;
    }

    /**
     * Nur Buchstaben und Ziffern, Großschreibung. Werte ohne Ziffer ("telefonisch",
     * "Herr Mustermann") sind keine Nummer und werden verworfen.
     */
    static String normalisiereNummer(String nummer) {
        if (nummer == null) {
            return null;
        }
        String normalisiert = nummer.replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
        if (normalisiert.length() < 3 || normalisiert.chars().noneMatch(Character::isDigit)) {
            return null;
        }
        return normalisiert;
    }

    private static String ziffernKern(String nummer) {
        if (nummer == null) {
            return null;
        }
        String ziffern = nummer.replaceAll("[^0-9]", "").replaceFirst("^0++", "");
        return ziffern.length() >= MIN_ZIFFERN_KERN ? ziffern : null;
    }

    static String normalisiereKommission(String kommission) {
        if (kommission == null) {
            return null;
        }
        String normalisiert = kommission.toLowerCase(Locale.GERMAN).replaceAll("[^\\p{L}\\p{N}]", "");
        return normalisiert.length() >= MIN_KOMMISSION_LAENGE ? normalisiert : null;
    }

    /**
     * @param ohneEndung    die Nummer hat keine Revisions-Endung (= möglicher Ursprung)
     * @param revisionsWort die Endung nennt ausdrücklich eine Revision ("Rev", "V", "Index")
     */
    private record Nummernstamm(String stamm, boolean ohneEndung, boolean revisionsWort) {
    }

    /**
     * @param tokens                 alle Nummern des Dokuments, sortiert (Begründungen bleiben stabil)
     * @param nummerOhneKuerzel      Belegnummer ohne Kürzel davor ("RL 12 - 90445744/01" → "9044574401"),
     *                               {@code null}, wenn sie keines hat
     * @param referenzenOhneKuerzel  genannte Nummern (Referenzen, Bestellnummer) ohne Kürzel – nur mit
     *                               Datumsprüfung verwenden
     * @param bestellnummerMitNummer die Bestellnummer enthält eine Nummer ab 5 Stellen
     * @param ersetztNummer          Nummer des Belegs, den dieser laut eigenem Text ersetzt
     */
    private record Merkmale(LieferantDokumentTyp typ, String nummer, String nummerOhneKuerzel,
            Nummernstamm nummernstamm,
            Set<String> referenzen, Set<String> referenzenOhneKuerzel,
            String bestellnummer, String kommission, LocalDate datum, BigDecimal netto, BigDecimal brutto,
            List<PositionsVergleich.Merkmal> positionen, Map<String, NummernToken> tokens,
            boolean bestellnummerMitNummer, LocalDate eingang, Set<String> chargen, Set<String> werkstoffMasse,
            String ersetztNummer) {
    }

    private record Kandidat(LieferantDokument dokument, Merkmale merkmale) {
    }

    private record Bewertung(LieferantDokument dokument, int punkte) {
    }
}
