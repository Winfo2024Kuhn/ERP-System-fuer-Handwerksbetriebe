package org.example.kalkulationsprogramm.service.nummern;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.NummernBereich;
import org.example.kalkulationsprogramm.domain.NummernFormat;
import org.example.kalkulationsprogramm.domain.NummernZaehlbereich;
import org.example.kalkulationsprogramm.domain.NummernZeitraum;

/** Regeln der Nummernkreise in Alltagssprache: Erklärung, Änderungstext und Bezeichnungen (rein, ohne Spring). */
final class NummernTexte {

    private NummernTexte() {
    }

    static String bereich(NummernBereich bereich) {
        return switch (bereich) {
            case AUFTRAG -> "Aufträge";
            case DOKUMENT -> "Dokumente";
            case ANFRAGE -> "Anfragen";
        };
    }

    static String typ(AusgangsGeschaeftsDokumentTyp typ) {
        return switch (typ) {
            case ANGEBOT -> "Angebot";
            case NACHTRAGSANGEBOT -> "Nachtragsangebot";
            case AUFTRAGSBESTAETIGUNG -> "Auftragsbestätigung";
            case RECHNUNG -> "Rechnung";
            case TEILRECHNUNG -> "Teilrechnung";
            case ABSCHLAGSRECHNUNG -> "Abschlagsrechnung";
            case SCHLUSSRECHNUNG -> "Schlussrechnung";
            case GUTSCHRIFT -> "Gutschrift";
            case STORNO -> "Stornorechnung";
            case ZAHLUNGSERINNERUNG -> "Zahlungserinnerung";
            case ERSTE_MAHNUNG -> "1. Mahnung";
            case ZWEITE_MAHNUNG -> "2. Mahnung";
        };
    }

    /** Wie gezählt wird, für die Vorschau und die Verfahrensdokumentation. */
    static String zaehlung(NummernRegelWerte regel) {
        if (!regel.eigenesMuster()) {
            return regel.bereich() == NummernBereich.AUFTRAG
                    ? "Jeder Kunde bekommt im Jahr eine feste dreistellige Zahl. Dahinter zählen seine Aufträge ab 00, jedes Jahr neu."
                    : "Anfragen bekommen keine eigene Nummer.";
        }
        StringBuilder text = new StringBuilder(switch (regel.zaehltNeu()) {
            case NIE -> "Zählt immer weiter";
            case JAHR -> "Zählt jedes Jahr neu bei " + regel.ersteZahl();
            case MONAT -> "Zählt jeden Monat neu bei " + regel.ersteZahl();
        });
        text.append(regel.zaehltJeKunde() ? ", für jeden Kunden einzeln." : ", gemeinsam für den ganzen Betrieb.");
        if (regel.zerlegtesMuster().hatKundeImJahr()) {
            text.append(" Jeder neue Kunde im Jahr bekommt die nächste Kundenzahl und behält sie bis Jahresende.");
        }
        if (regel.folgedokumenteUebernehmen()) {
            text.append(" Folgedokumente übernehmen die Zahl des ersten Dokuments.");
        }
        return text.toString();
    }

    /** Lesbarer Unterschied „Feld: alt → neu“; leere Liste, wenn sich nichts geändert hat. */
    static List<String> unterschiede(NummernRegelWerte alt, NummernRegelWerte neu) {
        List<String> texte = new ArrayList<>();
        unterschied(texte, "Nummer", format(alt.format()), format(neu.format()));
        unterschied(texte, "Muster", alt.muster(), neu.muster());
        unterschied(texte, "Text vor der Nummer", alt.praefix(), neu.praefix());
        unterschied(texte, "Text hinter der Nummer", alt.suffix(), neu.suffix());
        unterschied(texte, "Zählt neu", zeitraum(alt.zaehltNeu()), zeitraum(neu.zaehltNeu()));
        unterschied(texte, "Zählt je", zaehlbereich(alt.zaehltJe()), zaehlbereich(neu.zaehltJe()));
        unterschied(texte, "Erste Zahl", String.valueOf(alt.ersteZahl()), String.valueOf(neu.ersteZahl()));
        unterschied(texte, "Folgedokumente übernehmen die Nummer", jaNein(alt.folgedokumenteUebernehmen()),
                jaNein(neu.folgedokumenteUebernehmen()));
        for (AusgangsGeschaeftsDokumentTyp typ : AusgangsGeschaeftsDokumentTyp.values()) {
            unterschied(texte, "Kürzel " + typ(typ), alt.praefix(typ), neu.praefix(typ));
        }
        return texte;
    }

    static void unterschied(List<String> texte, String feld, String alt, String neu) {
        if (!Objects.equals(alt, neu)) {
            texte.add(feld + ": " + (alt.isEmpty() ? "leer" : alt) + " → " + (neu.isEmpty() ? "leer" : neu));
        }
    }

    private static String format(NummernFormat format) {
        return format == NummernFormat.STANDARD ? "wie mitgeliefert" : "eigenes Muster";
    }

    static String zeitraum(NummernZeitraum zeitraum) {
        return switch (zeitraum) {
            case NIE -> "nie";
            case JAHR -> "jedes Jahr";
            case MONAT -> "jeden Monat";
        };
    }

    private static String zaehlbereich(NummernZaehlbereich zaehlbereich) {
        return zaehlbereich == NummernZaehlbereich.KUNDE ? "Kunde" : "Betrieb";
    }

    private static String jaNein(boolean wert) {
        return wert ? "ja" : "nein";
    }
}
