package org.example.kalkulationsprogramm.service.nummern;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.NummernBereich;
import org.example.kalkulationsprogramm.domain.NummernFormat;
import org.example.kalkulationsprogramm.domain.NummernZaehlbereich;
import org.example.kalkulationsprogramm.domain.NummernZeitraum;
import org.example.kalkulationsprogramm.dto.Nummern.DokumentPraefixDto;
import org.example.kalkulationsprogramm.dto.Nummern.NummernRegelDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;

/**
 * Prüft den Entwurf eines Nummernkreises und macht daraus {@link NummernRegelWerte} (rein, ohne Spring).
 * Abgelehnt wird alles, was zwangsläufig doppelte Nummern ergäbe – etwa „jedes Jahr neu zählen“ ohne Jahr
 * in der Nummer. Die Meldungen gehen so an den Anwender und wiederholen seine Eingabe nicht.
 */
final class NummernRegelPruefung {

    /** Längste fertige Nummer; die Spalten haben darüber hinaus Platz für die Endungen -2, -3 … */
    static final int MAX_NUMMER = 60;
    private static final int MAX_ZUSATZ = 10;

    private NummernRegelPruefung() {
    }

    /** @param bisher geltende Regel; bei STANDARD bleibt ihr Muster für später stehen */
    static NummernRegelWerte pruefe(NummernRegelWerte bisher, NummernRegelDto dto) {
        NummernBereich bereich = bisher.bereich();
        NummernFormat format = auswahl(NummernFormat.class, dto.format(), "Bitte wähle, woher die Nummer kommt.");
        if (format == NummernFormat.STANDARD) {
            if (bereich == NummernBereich.DOKUMENT) {
                throw new UngueltigeEingabeException("Dokumente brauchen immer ein eigenes Muster.");
            }
            return new NummernRegelWerte(bereich, format, bisher.muster(), bisher.praefix(), bisher.suffix(),
                    bisher.zaehltNeu(), bisher.zaehltJe(), bisher.ersteZahl(), false, Map.of());
        }
        NummernMuster muster = NummernMuster.von(dto.muster());
        NummernZeitraum zaehltNeu = auswahl(NummernZeitraum.class, dto.zaehltNeu(), 
                "Bitte wähle, wann die Zählung wieder von vorne beginnt (zählt neu).");
        NummernZaehlbereich zaehltJe = auswahl(NummernZaehlbereich.class, dto.zaehltJe(),
                "Bitte wähle, ob der Betrieb oder jeder Kunde für sich gezählt wird (zählt je).");
        pruefeZaehlung(muster, zaehltNeu, zaehltJe);

        boolean dokument = bereich == NummernBereich.DOKUMENT;
        String praefix = dokument ? "" : zusatz(dto.praefix(), "vor");
        String suffix = zusatz(dto.suffix(), "hinter");
        Map<AusgangsGeschaeftsDokumentTyp, String> praefixe = dokument
                ? dokumentPraefixe(bisher.dokumentPraefixe(), dto.dokumentPraefixe()) : Map.of();
        Collection<String> alle = dokument ? praefixe.values() : List.of(praefix);
        pruefeAnfang(muster, alle);
        pruefeVerwechselbar(alle);
        pruefeLaenge(muster, alle, suffix);
        return new NummernRegelWerte(bereich, format, muster.toString(), praefix, suffix, zaehltNeu, zaehltJe,
                ersteZahl(dto.ersteZahl()), dokument && Boolean.TRUE.equals(dto.folgedokumenteUebernehmen()), praefixe);
    }

    private static void pruefeZaehlung(NummernMuster muster, NummernZeitraum zaehltNeu, NummernZaehlbereich zaehltJe) {
        if (muster.hatKundeImJahr() && !(zaehltNeu == NummernZeitraum.JAHR && zaehltJe == NummernZaehlbereich.KUNDE
                && muster.hatJahr())) {
            throw new UngueltigeEingabeException("„Kunde im Jahr“ geht nur, wenn jeder Kunde für sich zählt, jedes Jahr neu, "
                    + "und das Jahr in der Nummer steht.");
        }
        if (zaehltNeu == NummernZeitraum.JAHR && !muster.hatJahr()) {
            throw new UngueltigeEingabeException("Wenn jedes Jahr neu gezählt wird, muss das Jahr in der Nummer stehen. "
                    + "Sonst gäbe es dieselbe Nummer nächstes Jahr noch einmal.");
        }
        if (zaehltNeu == NummernZeitraum.MONAT && !(muster.hatMonat() && muster.hatJahr())) {
            throw new UngueltigeEingabeException("Wenn jeden Monat neu gezählt wird, müssen Monat und Jahr in der Nummer stehen. "
                    + "Sonst gäbe es dieselbe Nummer später noch einmal.");
        }
        if (zaehltJe == NummernZaehlbereich.KUNDE && !muster.brauchtKunde()) {
            throw new UngueltigeEingabeException("Wenn jeder Kunde für sich zählt, muss die Kundennummer oder „Kunde im Jahr“ "
                    + "in der Nummer stehen. Sonst bekämen zwei Kunden dieselbe Nummer.");
        }
    }

    private static Map<AusgangsGeschaeftsDokumentTyp, String> dokumentPraefixe(
            Map<AusgangsGeschaeftsDokumentTyp, String> bisher, List<DokumentPraefixDto> neu) {
        Map<AusgangsGeschaeftsDokumentTyp, String> praefixe = new EnumMap<>(AusgangsGeschaeftsDokumentTyp.class);
        praefixe.putAll(bisher);
        for (DokumentPraefixDto eintrag : neu == null ? List.<DokumentPraefixDto>of() : neu) {
            String meldung = "Eines der Dokumente gibt es nicht. Bitte lade die Seite neu.";
            AusgangsGeschaeftsDokumentTyp typ = auswahl(AusgangsGeschaeftsDokumentTyp.class,
                    eintrag == null ? null : eintrag.typ(), meldung);
            if (!typ.hatNummernkreis()) {
                throw new UngueltigeEingabeException(meldung);
            }
            praefixe.put(typ, zusatz(eintrag.praefix(), "vor"));
        }
        return Collections.unmodifiableMap(praefixe);
    }

    private static String zusatz(String text, String stelle) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        if (text.length() > MAX_ZUSATZ) {
            throw new UngueltigeEingabeException("Der Text " + stelle + " der Nummer darf höchstens " + MAX_ZUSATZ
                    + " Zeichen haben.");
        }
        if (!NummernZeichen.alleErlaubt(text)) {
            throw new UngueltigeEingabeException("Im Text " + stelle + " der Nummer sind nur " + NummernZeichen.ERLAUBT_TEXT
                    + " erlaubt.");
        }
        return text;
    }

    /** Eine Nummer am Anfang mit „-“ oder „.“ stört Dateinamen, Tabellen (Formel) und das Sortieren. */
    private static void pruefeAnfang(NummernMuster muster, Collection<String> praefixe) {
        boolean erlaubt = praefixe.stream().allMatch(praefix -> praefix.isEmpty()
                ? muster.beginntErlaubt() : !NummernZeichen.istTrennzeichen(praefix.charAt(0)));
        if (!erlaubt) {
            throw new UngueltigeEingabeException("Die Nummer muss mit einem Buchstaben, einer Ziffer oder einem Baustein "
                    + "beginnen, nicht mit einem Trennzeichen.");
        }
    }

    /** „R-“ neben „r-“: Zwei Rechnungen hießen dann fast gleich, und Offene Posten vergleichen ohne Groß/Klein. */
    private static void pruefeVerwechselbar(Collection<String> praefixe) {
        long verschieden = praefixe.stream().distinct().count();
        if (praefixe.stream().map(praefix -> praefix.toLowerCase(Locale.ROOT)).distinct().count() < verschieden) {
            throw new UngueltigeEingabeException("Zwei Kürzel unterscheiden sich nur in Groß- und Kleinschreibung. "
                    + "Bitte schreibe sie gleich oder nimm ein anderes.");
        }
    }

    private static void pruefeLaenge(NummernMuster muster, Collection<String> praefixe, String suffix) {
        int praefix = praefixe.stream().mapToInt(String::length).max().orElse(0);
        int laenge = praefix + suffix.length()
                + muster.fuelle(new NummernWerte(LocalDate.of(2026, 12, 31), "1042", 999, 99_999)).length();
        if (laenge > MAX_NUMMER) {
            throw new UngueltigeEingabeException("Die fertige Nummer wird länger als " + MAX_NUMMER
                    + " Zeichen. Bitte kürze das Muster.");
        }
    }

    private static int ersteZahl(Integer wert) {
        if (wert == null) {
            return 1;
        }
        if (wert != 0 && wert != 1) {
            throw new UngueltigeEingabeException("Die Zählung beginnt entweder bei 0 oder bei 1.");
        }
        return wert;
    }

    private static <E extends Enum<E>> E auswahl(Class<E> art, String wert, String meldung) {
        for (E konstante : art.getEnumConstants()) {
            if (konstante.name().equals(wert)) {
                return konstante;
            }
        }
        throw new UngueltigeEingabeException(meldung);
    }
}
