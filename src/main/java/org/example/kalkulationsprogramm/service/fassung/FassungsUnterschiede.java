package org.example.kalkulationsprogramm.service.fassung;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.example.kalkulationsprogramm.domain.AusgelesenePosition;
import org.example.kalkulationsprogramm.service.PositionsVergleich;
import org.example.kalkulationsprogramm.service.PositionsVergleich.Merkmal;
import org.example.kalkulationsprogramm.service.fassung.FassungsVergleich.Stand;

/** Sagt in kurzen Sätzen, was sich von der alten zur neuen Auftragsbestätigung geändert hat. */
public final class FassungsUnterschiede {

    private static final DateTimeFormatter DATUM = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final int MAX_BEZEICHNUNG = 60;

    private FassungsUnterschiede() {
    }

    /** Artikel, Betrag, Liefertermin. Was auf einer Seite fehlt, wird nicht erwähnt. */
    public static List<String> texte(Stand neu, Stand alt) {
        List<String> texte = new ArrayList<>(artikel(neu.positionen(), alt.positionen()));
        String betrag = neu.netto() != null && alt.netto() != null ? betrag(neu.netto(), alt.netto())
                : betrag(neu.brutto(), alt.brutto());
        if (betrag != null) {
            texte.add(betrag);
        }
        LocalDate termin = neu.liefertermin();
        if (termin != null && alt.liefertermin() != null && !termin.equals(alt.liefertermin())) {
            texte.add("Liefertermin jetzt " + DATUM.format(termin) + " statt " + DATUM.format(alt.liefertermin()));
        }
        return texte;
    }

    private static List<String> artikel(List<AusgelesenePosition> neu, List<AusgelesenePosition> alt) {
        List<AusgelesenePosition> neue = vergleichbar(neu);
        List<AusgelesenePosition> alte = vergleichbar(alt);
        if (neue.isEmpty() || alte.isEmpty()) {
            return List.of();
        }
        List<Merkmal> neueMerkmale = PositionsVergleich.merkmale(neue);
        List<Merkmal> alteMerkmale = PositionsVergleich.merkmale(alte);
        var paare = PositionsVergleich.paare(neueMerkmale, alteMerkmale);
        var gefundenNeu = paare.stream().map(PositionsVergleich.Paar::a).collect(Collectors.toSet());
        var gefundenAlt = paare.stream().map(PositionsVergleich.Paar::b).collect(Collectors.toSet());

        List<String> texte = new ArrayList<>();
        ergaenze(texte, "neu", IntStream.range(0, neueMerkmale.size()).filter(i -> !gefundenNeu.contains(i))
                .mapToObj(neue::get).toList());
        ergaenze(texte, "weniger", IntStream.range(0, alteMerkmale.size()).filter(i -> !gefundenAlt.contains(i))
                .mapToObj(alte::get).toList());
        List<String> mengen = paare.stream().filter(p -> andereMenge(neue.get(p.a()), alte.get(p.b())))
                .map(p -> "Menge jetzt " + zahl(neue.get(p.a()).menge()) + " statt " + zahl(alte.get(p.b()).menge())
                        + ": " + bezeichnung(neue.get(p.a())))
                .toList();
        if (mengen.size() == 1) {
            texte.add(mengen.getFirst());
        } else if (!mengen.isEmpty()) {
            texte.add(mengen.size() + " Mengen geändert");
        }
        return texte.isEmpty() ? List.of("gleiche Artikel") : texte;
    }

    /** Nur Positionen, die der Vergleich kennt; so passen die Stellen in beiden Listen zusammen. */
    private static List<AusgelesenePosition> vergleichbar(List<AusgelesenePosition> positionen) {
        return positionen == null ? List.of()
                : positionen.stream().filter(p -> !PositionsVergleich.merkmale(List.of(p)).isEmpty()).toList();
    }

    private static void ergaenze(List<String> texte, String wort, List<AusgelesenePosition> artikel) {
        if (artikel.size() == 1) {
            texte.add("1 Artikel " + wort + ": " + bezeichnung(artikel.getFirst()));
        } else if (!artikel.isEmpty()) {
            texte.add(artikel.size() + " Artikel " + wort);
        }
    }

    private static boolean andereMenge(AusgelesenePosition a, AusgelesenePosition b) {
        return a.menge() != null && b.menge() != null && a.menge().compareTo(b.menge()) != 0;
    }

    private static String bezeichnung(AusgelesenePosition p) {
        String text = p.bezeichnung() == null || p.bezeichnung().isBlank() ? p.externeArtikelnummer()
                : p.bezeichnung().replaceAll("\\s++", " ").trim();
        return text.length() <= MAX_BEZEICHNUNG ? text : text.substring(0, MAX_BEZEICHNUNG - 1).trim() + "…";
    }

    private static String betrag(BigDecimal neu, BigDecimal alt) {
        if (neu == null || alt == null || alt.signum() == 0 || neu.compareTo(alt) == 0) {
            return null;
        }
        BigDecimal unterschied = neu.subtract(alt);
        String richtung = unterschied.signum() < 0 ? " günstiger" : " teurer";
        BigDecimal prozent = unterschied.abs().multiply(BigDecimal.valueOf(100))
                .divide(alt.abs(), 1, RoundingMode.HALF_UP);
        return prozent.signum() == 0 ? format("#,##0.00").format(unterschied.abs()) + " €" + richtung
                : zahl(prozent) + " %" + richtung;
    }

    private static String zahl(BigDecimal wert) {
        return format("#,##0.###").format(wert);
    }

    private static DecimalFormat format(String muster) {
        return new DecimalFormat(muster, DecimalFormatSymbols.getInstance(Locale.GERMANY));
    }
}
