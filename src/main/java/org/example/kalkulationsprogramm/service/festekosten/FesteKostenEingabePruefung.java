package org.example.kalkulationsprogramm.service.festekosten;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.example.kalkulationsprogramm.domain.BwaKostengruppe;
import org.example.kalkulationsprogramm.domain.FesteKostenRhythmus;
import org.example.kalkulationsprogramm.dto.festekosten.FesteKostenEingabe;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.util.HtmlKlartext;

/**
 * Prüft eine Eingabe „feste Kosten“ und wandelt sie in geprüfte Werte um (rein, ohne Spring).
 * Jede Verletzung wird zu einer {@link UngueltigeEingabeException} mit einem Satz für den
 * Nutzer (HTTP 400 {@code {message}}). Tags in der Bezeichnung fallen weg ({@link HtmlKlartext}),
 * Beträge werden auf Cent gerundet, Monate sind immer der 1. des Monats.
 */
public final class FesteKostenEingabePruefung {

    public static final int MAX_BEZEICHNUNG = 120;
    static final BigDecimal MAX_BETRAG = new BigDecimal("9999999.99");
    private static final Pattern MONAT = Pattern.compile("(\\d{4})-(\\d{2})");
    private static final Pattern KONTO = Pattern.compile("\\d{1,20}");
    private static final int ERSTES_JAHR = 2000;
    private static final int LETZTES_JAHR = 2099;

    /** Geprüfte Werte, bereit zum Speichern. */
    public record Geprueft(String bezeichnung, BigDecimal betrag, FesteKostenRhythmus rhythmus,
            BwaKostengruppe kostengruppe, LocalDate abMonat, LocalDate bisMonat, String bwaKontonummer) {
    }

    private FesteKostenEingabePruefung() {
    }

    public static Geprueft pruefe(FesteKostenEingabe e) {
        if (e == null) {
            throw fehler("Bitte geben Sie an, wofür die Kosten sind.");
        }
        String bezeichnung = bezeichnung(e.bezeichnung());
        BigDecimal betrag = betrag(e.betrag());
        FesteKostenRhythmus rhythmus = FesteKostenRhythmus.lies(e.rhythmus());
        if (rhythmus == null) {
            throw fehler("Bitte wählen Sie, wie oft die Kosten anfallen.");
        }
        BwaKostengruppe gruppe = BwaKostengruppe.lies(e.kostengruppe());
        if (gruppe == null) {
            throw fehler("Bitte wählen Sie eine Kostengruppe.");
        }
        LocalDate ab = monat(e.abMonat());
        if (ab == null) {
            throw fehler("Bitte geben Sie an, ab welchem Monat die Kosten anfallen.");
        }
        LocalDate bis = null;
        if (e.bisMonat() != null && !e.bisMonat().isBlank()) {
            bis = monat(e.bisMonat());
            if (bis == null) {
                throw fehler("Bitte geben Sie das Ende als Monat an.");
            }
            if (bis.isBefore(ab)) {
                throw fehler("Das Ende darf nicht vor dem Beginn liegen.");
            }
        }
        return new Geprueft(bezeichnung, betrag, rhythmus, gruppe, ab, bis, konto(e.bwaKontonummer()));
    }

    private static String bezeichnung(String roh) {
        String text = roh == null ? "" : HtmlKlartext.entferneTags(roh).strip();
        if (text.isEmpty()) {
            throw fehler("Bitte geben Sie an, wofür die Kosten sind.");
        }
        if (text.length() > MAX_BEZEICHNUNG) {
            throw fehler("Die Bezeichnung darf höchstens 120 Zeichen lang sein.");
        }
        return text;
    }

    private static BigDecimal betrag(BigDecimal roh) {
        BigDecimal betrag = roh == null ? null : roh.setScale(2, RoundingMode.HALF_UP);
        if (betrag == null || betrag.signum() <= 0) {
            throw fehler("Der Betrag muss größer als 0 sein.");
        }
        if (betrag.compareTo(MAX_BETRAG) > 0) {
            throw fehler("Der Betrag darf höchstens 9.999.999,99 € sein.");
        }
        return betrag;
    }

    /** „YYYY-MM“ → 1. des Monats; {@code null} bei leerem oder ungültigem Wert. */
    static LocalDate monat(String text) {
        if (text == null) {
            return null;
        }
        Matcher m = MONAT.matcher(text.strip());
        if (!m.matches()) {
            return null;
        }
        int jahr = Integer.parseInt(m.group(1));
        if (jahr < ERSTES_JAHR || jahr > LETZTES_JAHR) {
            return null;
        }
        try {
            return YearMonth.of(jahr, Integer.parseInt(m.group(2))).atDay(1);
        } catch (DateTimeException ungueltig) {
            return null;
        }
    }

    private static String konto(String roh) {
        if (roh == null || roh.isBlank()) {
            return null;
        }
        String konto = roh.strip();
        if (!KONTO.matcher(konto).matches()) {
            throw fehler("Die Kontonummer darf höchstens 20 Ziffern haben.");
        }
        return konto;
    }

    private static UngueltigeEingabeException fehler(String meldung) {
        return new UngueltigeEingabeException(meldung);
    }
}
