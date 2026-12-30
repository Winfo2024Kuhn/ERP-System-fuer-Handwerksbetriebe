package org.example.kalkulationsprogramm.service.fassung;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentRef;

/**
 * Welches Angebot, welche Auftragsbestätigung gilt noch? Einzige Stelle, die das entscheidet: Die Übersicht zeigt
 * danach „Alte Version“, Rechnungsvorschlag und Wareneingang rechnen danach nur mit der geltenden AB.
 *
 * <p>Ein Beleg ist überholt, wenn in derselben Kette
 * <ul>
 *   <li>ein neuerer mit gleicher Art und Nummer steht (Leerzeichen und Groß-/Kleinschreibung egal) oder</li>
 *   <li>jemand bestätigt hat, dass ein anderer gleicher Art ihn ersetzt.</li>
 * </ul>
 * Die Bestätigung geht vor. Reine Funktionen ohne Datenbank. Abfragen nutzen dieselbe Regel in
 * {@code repository/UeberholteBelege}; dort steht auch, wo sie weniger weit sucht als hier.
 */
public final class Fassungen {

    /**
     * Liegen zwei Belege gleicher Nummer weiter auseinander, sind es wohl zwei Bestellungen: Manche Lieferanten
     * fangen jedes Jahr wieder bei 1 an. Dann verknüpft der Abgleich sie nicht von selbst.
     */
    public static final int TAGE_GLEICHE_NUMMER = 180;

    private Fassungen() {
    }

    /** So viel von einem Beleg, wie die Regel braucht. */
    public record Beleg(Long id, LieferantDokumentTyp typ, String nummer, LocalDate datum) {

        public static Beleg von(LieferantDokument d) {
            var daten = d.getGeschaeftsdaten();
            return new Beleg(d.getId(), d.getTyp(), daten == null ? null : daten.getDokumentNummer(),
                    daten == null ? null : daten.getDokumentDatum());
        }

        public static Beleg von(DokumentRef d) {
            return new Beleg(d.id, d.typ, d.dokumentNummer, d.dokumentDatum);
        }
    }

    /**
     * Der direkt neuere Beleg.
     *
     * @param bestaetigt jemand hat die Ersetzung bestätigt; sonst ergibt sie sich aus der gleichen Nummer
     */
    public record Nachfolger(Long id, boolean bestaetigt) {
    }

    /** Nur Angebote und Auftragsbestätigungen haben Fassungen. Rechnungen gelten immer alle. */
    public static boolean moeglich(LieferantDokumentTyp typ) {
        return typ == LieferantDokumentTyp.ANGEBOT || typ == LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG;
    }

    /** Gleiche Art und gleiche Nummer; {@code false}, wenn die Art keine Fassungen hat oder eine Nummer fehlt. */
    public static boolean gleicheNummer(Beleg a, Beleg b) {
        String schluessel = schluessel(a);
        return schluessel != null && schluessel.equals(schluessel(b));
    }

    private static String schluessel(Beleg b) {
        if (!moeglich(b.typ()) || b.nummer() == null) {
            return null;
        }
        String nummer = b.nummer().replaceAll("\\s++", "").toLowerCase(Locale.ROOT);
        return nummer.isEmpty() ? null : b.typ() + ":" + nummer;
    }

    /**
     * Der jeweils direkte Nachfolger aller überholten Belege einer Kette.
     *
     * @param bestaetigt bestätigte Ersetzungen, alt → neu; Belege außerhalb der Kette oder mit anderer Art (jemand
     *                   hat sie danach geändert) zählen nicht
     */
    public static Map<Long, Nachfolger> nachfolger(Collection<Beleg> kette, Map<Long, Long> bestaetigt) {
        Map<Long, Beleg> nachId = new LinkedHashMap<>();
        kette.forEach(b -> nachId.put(b.id(), b));
        Map<Long, Nachfolger> ergebnis = new HashMap<>();
        for (Beleg b : nachId.values()) {
            Long neu = bestaetigt.get(b.id());
            if (neu != null && nachId.containsKey(neu) && moeglich(b.typ()) && nachId.get(neu).typ() == b.typ()
                    && !erreicht(neu, b.id(), ergebnis)) {
                ergebnis.put(b.id(), new Nachfolger(neu, true));
            }
        }
        for (List<Beleg> fassungen : gruppen(nachId.values(), ergebnis)) {
            for (int i = 0; i + 1 < fassungen.size(); i++) {
                Long alt = fassungen.get(i).id();
                Long neu = fassungen.get(i + 1).id();
                if (!ergebnis.containsKey(alt) && !erreicht(neu, alt, ergebnis)) {
                    ergebnis.put(alt, new Nachfolger(neu, false));
                }
            }
        }
        return ergebnis;
    }

    /** Wie {@link #nachfolger}, für Aufrufer mit vollständigen Dokumenten. */
    public static Map<Long, Nachfolger> nachfolgerVon(Collection<LieferantDokument> kette, Map<Long, Long> bestaetigt) {
        return nachfolger(kette.stream().map(Beleg::von).toList(), bestaetigt);
    }

    /** Der am Ende geltende Beleg; der Beleg selbst, wenn ihn nichts ersetzt. */
    public static Long geltende(Long id, Map<Long, Nachfolger> nachfolger) {
        Set<Long> gesehen = new HashSet<>();
        Long aktuell = id;
        while (nachfolger.containsKey(aktuell) && gesehen.add(aktuell)) {
            aktuell = nachfolger.get(aktuell).id();
        }
        return aktuell;
    }

    /**
     * Älteste zuerst. Fehlt bei einem Beleg das Datum, entscheidet für alle der Eingang (ID): Sonst widersprächen
     * sich die Vergleiche.
     */
    public static List<Beleg> vonAltNachNeu(Collection<Beleg> gleicheNummer) {
        boolean alleMitDatum = gleicheNummer.stream().allMatch(b -> b.datum() != null);
        Comparator<Beleg> nachId = Comparator.comparing(Beleg::id);
        return gleicheNummer.stream()
                .sorted(alleMitDatum ? Comparator.comparing(Beleg::datum).thenComparing(nachId) : nachId).toList();
    }

    /** Fassungen je Nummer, ohne die, die laut Bestätigung schon durch eine andere der Gruppe ersetzt sind. */
    private static List<List<Beleg>> gruppen(Collection<Beleg> belege, Map<Long, Nachfolger> bestaetigt) {
        Map<String, List<Beleg>> jeNummer = new LinkedHashMap<>();
        for (Beleg b : belege) {
            String schluessel = schluessel(b);
            if (schluessel != null) {
                jeNummer.computeIfAbsent(schluessel, k -> new ArrayList<>()).add(b);
            }
        }
        return jeNummer.values().stream().map(g -> vonAltNachNeu(g.stream()
                .filter(b -> !bestaetigt.containsKey(b.id()) || !enthaelt(g, bestaetigt.get(b.id()).id())).toList()))
                .toList();
    }

    private static boolean enthaelt(List<Beleg> belege, Long id) {
        return belege.stream().anyMatch(b -> b.id().equals(id));
    }

    private static boolean erreicht(Long von, Long ziel, Map<Long, Nachfolger> nachfolger) {
        Set<Long> gesehen = new HashSet<>();
        for (Long aktuell = von; aktuell != null && gesehen.add(aktuell);) {
            if (aktuell.equals(ziel)) {
                return true;
            }
            Nachfolger naechster = nachfolger.get(aktuell);
            aktuell = naechster == null ? null : naechster.id();
        }
        return false;
    }
}
