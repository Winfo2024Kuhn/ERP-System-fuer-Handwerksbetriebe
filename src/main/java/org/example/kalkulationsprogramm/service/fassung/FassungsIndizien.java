package org.example.kalkulationsprogramm.service.fassung;

import java.math.BigDecimal;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.service.LieferantDokumentAbgleich;
import org.example.kalkulationsprogramm.service.LieferantDokumentAbgleich.Fassungsbezug;

/**
 * Reicht das, was zwei Auftragsbestätigungen verbindet, um nach „neue Version?“ zu fragen?
 *
 * @param genannt    die neue nennt die alte Nummer
 * @param nummer     die neue Nummer baut auf der alten auf („4711“ und „4711-2“)
 * @param nurArtikel außer Artikeln und Mengen verbindet die beiden nichts
 * @param aenderung  gleiche Artikel zu anderem Preis, zeitlich nah und ohne Widerspruch
 */
record FassungsIndizien(boolean genannt, boolean nummer, boolean nurArtikel, boolean aenderung, boolean andereArtikel,
        int punkte, List<String> gruende) {

    /** So viele Punkte braucht eine Frage, etwa gleiche Bestellnummer und ein gleicher Artikel. */
    static final int SCHWELLE = 70;
    /** Eine geänderte AB kommt meist wenige Tage nach der ersten; später ist es eher eine neue Bestellung. */
    static final int TAGE_NUR_ARTIKEL = 30;
    private static final int PUNKTE_GENANNT = 1000;

    /** @param bestellnummerTrennscharf die gemeinsame Bestellnummer steht nur auf wenigen ABs */
    static FassungsIndizien von(LieferantDokument neu, LieferantDokument alt, Fassungsbezug bezug,
            boolean bestellnummerTrennscharf) {
        boolean genannt = bezug.nenntErsetzt() || bezug.nenntNummer();
        List<String> gruende = new ArrayList<>();
        int punkte = bezug.punkte();
        if (genannt) {
            punkte += PUNKTE_GENANNT;
            gruende.add("Nennt " + bezeichnung(alt) + (bezug.nenntErsetzt() ? " als ersetzt" : ""));
        }
        if (bezug.gleicherNummernstamm()) {
            punkte += LieferantDokumentAbgleich.PUNKTE_NUMMERNSTAMM;
            gruende.add("Nummer baut auf " + bezeichnung(alt) + " auf");
        }
        boolean gleicheBestellnummer = bezug.gleicheBestellnummer() && bestellnummerTrennscharf;
        if (gleicheBestellnummer) {
            punkte += LieferantDokumentAbgleich.PUNKTE_KOMMISSION;
            gruende.add("Gleiche Bestellnummer " + neu.getGeschaeftsdaten().getBestellnummer().trim());
        }
        Set<LieferantDokument> neueAngebote = angebote(neu);
        Set<LieferantDokument> alteAngebote = angebote(alt);
        Set<LieferantDokument> gemeinsam = new HashSet<>(neueAngebote);
        gemeinsam.retainAll(alteAngebote);
        boolean gleichesAngebot = !gemeinsam.isEmpty() || bezug.gleicheReferenz();
        if (gleichesAngebot) {
            punkte += LieferantDokumentAbgleich.PUNKTE_KOMMISSION;
            gruende.add("Gleiches Angebot");
        }
        if (bezug.gleicheKommission()) {
            gruende.add("Gleiche Kommission");
        }
        if (bezug.gleicheArtikel() > 0) {
            gruende.add(bezug.gleicheArtikel() == bezug.artikelAlt() ? "Gleiche Artikel"
                    : bezug.gleicheArtikel() + " von " + bezug.artikelAlt() + " Artikeln gleich");
        }
        boolean nurArtikel = !(gleicheBestellnummer || gleichesAngebot || bezug.gleicheKommission());
        boolean widerspruch = bezug.andereBestellnummer() || bezug.andereKommission()
                || !neueAngebote.isEmpty() && !alteAngebote.isEmpty() && gemeinsam.isEmpty();
        boolean aenderung = !widerspruch && bezug.gleicheArtikel() >= 2
                && bezug.gleicheArtikel() * 2 > bezug.artikelAlt() && nah(neu, alt) && andererBetrag(neu, alt);
        boolean andereArtikel = bezug.artikelNeu() > 0 && bezug.artikelAlt() > 0 && bezug.gleicheArtikel() == 0;
        return new FassungsIndizien(genannt, bezug.gleicherNummernstamm(), nurArtikel, aenderung, andereArtikel,
                punkte, List.copyOf(gruende));
    }

    /**
     * Ausdrücklich genannt reicht immer. Ist die alte AB schon geliefert, reicht nur das. Gleiche Artikel allein sind
     * schwach, denn zwei echte Bestellungen sehen genauso aus: Dann muss sich der Preis geändert haben, und nichts darf
     * dagegen sprechen.
     */
    boolean reichen(boolean altGeliefert) {
        if (genannt || altGeliefert) {
            return genannt;
        }
        if (andereArtikel) {
            return false;
        }
        return nummer || (nurArtikel ? aenderung : punkte >= SCHWELLE);
    }

    private static boolean nah(LieferantDokument neu, LieferantDokument alt) {
        var a = neu.getGeschaeftsdaten().getDokumentDatum();
        var b = alt.getGeschaeftsdaten().getDokumentDatum();
        return a != null && b != null && Math.abs(ChronoUnit.DAYS.between(b, a)) <= TAGE_NUR_ARTIKEL;
    }

    private static boolean andererBetrag(LieferantDokument neu, LieferantDokument alt) {
        var n = neu.getGeschaeftsdaten();
        var a = alt.getGeschaeftsdaten();
        return anders(n.getBetragNetto(), a.getBetragNetto()) || anders(n.getBetragBrutto(), a.getBetragBrutto());
    }

    private static boolean anders(BigDecimal a, BigDecimal b) {
        return a != null && b != null && a.compareTo(b) != 0;
    }

    private static Set<LieferantDokument> angebote(LieferantDokument ab) {
        return ab.getVerknuepfteDokumente().stream().filter(d -> d.getTyp() == LieferantDokumentTyp.ANGEBOT)
                .collect(Collectors.toSet());
    }

    /** „AB 1184“, ohne das Kürzel zu verdoppeln. */
    static String bezeichnung(LieferantDokument ab) {
        String nummer = ab.getGeschaeftsdaten() == null ? null : ab.getGeschaeftsdaten().getDokumentNummer();
        if (nummer == null || nummer.isBlank()) {
            return "die ältere AB";
        }
        return nummer.trim().toUpperCase(Locale.ROOT).startsWith("AB") ? nummer.trim() : "AB " + nummer.trim();
    }
}
