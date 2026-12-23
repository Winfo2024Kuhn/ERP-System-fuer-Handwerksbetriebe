package org.example.kalkulationsprogramm.service.nummern;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.NummernBereich;
import org.example.kalkulationsprogramm.domain.NummernProtokoll;
import org.example.kalkulationsprogramm.repository.NummernProtokollRepository;
import org.example.kalkulationsprogramm.util.CsvText;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Beschreibt die Nummernvergabe für die Steuerprüfung (GoBD): geltende Regeln, Verfahren und Protokoll.
 * Der Text entsteht aus den eingestellten Regeln, damit Verfahrensdokumentation und Z3-Paket immer das
 * beschreiben, was das Programm wirklich tut.
 */
@Component
@RequiredArgsConstructor
public class NummernBeschreibung {

    private static final int ZEILENLAENGE = 78;
    private static final DateTimeFormatter ZEITPUNKT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final NummernRegeln regeln;
    private final NummernProtokollRepository protokollRepository;

    /** Heute geltende Regeln aller drei Nummernkreise. */
    public String geltendeRegeln() {
        StringBuilder text = new StringBuilder();
        for (NummernBereich bereich : NummernBereich.values()) {
            regel(text, regeln.geltende(bereich));
        }
        return text.toString();
    }

    /** Wie Dokumente und Rechnungen zu ihrer Nummer kommen und warum Zahlen fehlen können. */
    public String verfahren() {
        NummernRegelWerte dokumente = regeln.geltende(NummernBereich.DOKUMENT);
        StringBuilder text = new StringBuilder();
        absatz(text, "", "Das Programm vergibt die Nummer selbst, sobald ein Dokument angelegt wird. Niemand tippt sie ein, "
                + "und sie ändert sich danach nicht mehr. Das Muster legt der Betrieb in den Einstellungen fest. "
                + "Zurzeit gilt:");
        text.append('\n').append(geltendeRegeln());
        absatz(text, "", "In geschweiften Klammern stehen Platzhalter: {JJJJ} und {JJ} das Jahr, {MM} der Monat, {KN} die "
                + "Kundennummer, {KJ} der wievielte Kunde des Jahres, {NR} die laufende Zahl. Die Ziffer hinter dem "
                + "Doppelpunkt nennt die Mindestlänge, vorne wird mit Nullen aufgefüllt.");
        text.append('\n');
        if (dokumente.folgedokumenteUebernehmen()) {
            absatz(text, "", "Folgedokumente übernehmen die Zahl des ersten Dokuments: Auftragsbestätigung, Rechnung, "
                    + "Gutschrift und Storno zu einem Angebot unterscheiden sich nur im Kürzel davor. Gibt es zu einem Vorgang "
                    + "mehrere Dokumente derselben Art, bekommen die weiteren eine Endung: -2, -3 und so weiter.");
        } else {
            absatz(text, "", "Jedes Dokument bekommt eine eigene Zahl, auch wenn es aus einem anderen entstanden ist. "
                    + "Welche Dokumente zusammengehören, steht am Dokument selbst (Spalte VorgaengerNummer im Export).");
        }
        text.append('\n');
        text.append("Warum Zahlen fehlen können:\n").append(lueckengruende());
        text.append('\n');
        absatz(text, "", "Jede Änderung an diesen Einstellungen wird mit Zeitpunkt, Benutzer, altem und neuem Wert "
                + "protokolliert. Das Programm kann Einträge dieses Protokolls weder ändern noch löschen. Es liegt dem Paket für die "
                + "Steuerprüfung als nummern_protokoll.csv bei.");
        return text.toString();
    }

    /**
     * Warum in der Folge der Rechnungsnummern Zahlen fehlen können, je Grund ein Absatz mit „* “. Hängt an
     * der geltenden Regel; Verfahrensdokumentation und INFO.txt nehmen beide diesen Text.
     */
    public String lueckengruende() {
        NummernRegelWerte regel = regeln.geltende(NummernBereich.DOKUMENT);
        StringBuilder text = new StringBuilder();
        if (regel.zaehltJeKunde()) {
            absatz(text, "* ", "Jeder Kunde hat seine eigene Zählung. Vollständigkeit lässt sich deshalb nur je Kunde prüfen, "
                    + "nicht über alle Rechnungen hinweg.");
        }
        if (regel.folgedokumenteUebernehmen()) {
            absatz(text, "* ", "Eine Zahl steht für einen Vorgang, nicht für eine Rechnung. Wurde aus dem Angebot mit der Zahl 8 "
                    + "kein Auftrag, gibt es keine Rechnung mit der Zahl 8. Das Angebot steht in dokumente.csv, "
                    + "wenn sein Datum in den Prüfungszeitraum fällt.");
        } else {
            absatz(text, "* ", (regel.zaehltJeKunde() ? "Innerhalb eines Kunden zählen alle Dokumentarten in einer Reihe. "
                    : "Alle Dokumente zählen gemeinsam. ")
                    + "Auch Angebote und Auftragsbestätigungen verbrauchen eine Zahl, deshalb steigen die Rechnungsnummern "
                    + "allein betrachtet nicht in Einerschritten.");
        }
        absatz(text, "* ", "Ein gelöschter Entwurf behält seine Nummer. Sie wird nie ein zweites Mal vergeben und steht mit dem "
                + "Eintrag GELOESCHT im Prüfprotokoll (audit.csv).");
        absatz(text, "* ", "Die nächste Nummer wurde in den Einstellungen höher gesetzt oder das Muster geändert. Wer das wann getan "
                + "hat, steht im Protokoll der Nummern-Einstellungen (nummern_protokoll.csv).");
        return text.toString();
    }

    /** Alle Änderungen an den Nummern-Einstellungen, unabhängig vom Prüfungszeitraum. */
    public String protokollCsv() {
        StringBuilder csv = new StringBuilder("Zeitpunkt;Benutzer;Bereich;Aenderung\n");
        for (NummernProtokoll eintrag : protokollRepository.findAllByOrderByIdAsc()) {
            csv.append(CsvText.zelle(eintrag.getZeitpunkt().format(ZEITPUNKT))).append(';')
                    .append(CsvText.zelle(eintrag.getBenutzer())).append(';')
                    .append(CsvText.zelle(NummernTexte.bereich(eintrag.getBereich()))).append(';')
                    .append(CsvText.zelle(eintrag.getBeschreibung())).append('\n');
        }
        return csv.toString();
    }

    private static void regel(StringBuilder text, NummernRegelWerte regel) {
        text.append(NummernTexte.bereich(regel.bereich())).append('\n');
        if (regel.eigenesMuster()) {
            absatz(text, "   ", "Muster: " + regel.muster());
            if (!regel.praefix().isEmpty()) {
                absatz(text, "   ", "Text vor der Nummer: " + regel.praefix());
            }
            if (regel.bereich() == NummernBereich.DOKUMENT) {
                absatz(text, "   ", "Text vor der Nummer: " + kuerzel(regel));
            }
            if (!regel.suffix().isEmpty()) {
                absatz(text, "   ", "Text hinter der Nummer: " + regel.suffix());
            }
        }
        absatz(text, "   ", NummernTexte.zaehlung(regel));
        text.append('\n');
    }

    private static String kuerzel(NummernRegelWerte regel) {
        List<String> kuerzel = new ArrayList<>();
        for (AusgangsGeschaeftsDokumentTyp typ : AusgangsGeschaeftsDokumentTyp.values()) {
            if (typ.hatNummernkreis()) {
                kuerzel.add(NummernTexte.typ(typ) + " " + (regel.praefix(typ).isEmpty() ? "ohne" : regel.praefix(typ)));
            }
        }
        return String.join(", ", kuerzel);
    }

    /** Bricht an Leerzeichen um; Folgezeilen sind so weit eingerückt wie der Anfang. */
    private static void absatz(StringBuilder text, String anfang, String inhalt) {
        StringBuilder zeile = new StringBuilder(anfang);
        String einzug = " ".repeat(anfang.length());
        boolean leer = true;
        for (String wort : inhalt.split(" ")) {
            if (!leer && zeile.length() + 1 + wort.length() > ZEILENLAENGE) {
                text.append(zeile).append('\n');
                zeile = new StringBuilder(einzug);
                leer = true;
            }
            zeile.append(leer ? "" : " ").append(wort);
            leer = false;
        }
        text.append(zeile).append('\n');
    }
}
