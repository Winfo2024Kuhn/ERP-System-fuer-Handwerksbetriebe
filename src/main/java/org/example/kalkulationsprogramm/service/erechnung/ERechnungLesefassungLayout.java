package org.example.kalkulationsprogramm.service.erechnung;

import static org.example.kalkulationsprogramm.service.erechnung.LesefassungBausteine.FETT;
import static org.example.kalkulationsprogramm.service.erechnung.LesefassungBausteine.KLEIN;
import static org.example.kalkulationsprogramm.service.erechnung.LesefassungBausteine.MARKE;
import static org.example.kalkulationsprogramm.service.erechnung.LesefassungBausteine.NAME;
import static org.example.kalkulationsprogramm.service.erechnung.LesefassungBausteine.SUMME;
import static org.example.kalkulationsprogramm.service.erechnung.LesefassungBausteine.TEXT;
import static org.example.kalkulationsprogramm.service.erechnung.LesefassungBausteine.TITEL;
import static org.example.kalkulationsprogramm.service.erechnung.LesefassungBausteine.angaben;
import static org.example.kalkulationsprogramm.service.erechnung.LesefassungBausteine.huelle;
import static org.example.kalkulationsprogramm.service.erechnung.LesefassungBausteine.mitAbstand;
import static org.example.kalkulationsprogramm.service.erechnung.LesefassungBausteine.mitLinieUnten;
import static org.example.kalkulationsprogramm.service.erechnung.LesefassungBausteine.tabelle;
import static org.example.kalkulationsprogramm.service.erechnung.LesefassungBausteine.zeile;
import static org.example.kalkulationsprogramm.service.erechnung.LesefassungBausteine.zelle;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;

import org.example.kalkulationsprogramm.service.erechnung.ERechnungInhalt.Angabe;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungInhalt.Partei;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungInhalt.Position;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungInhalt.Steuer;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungInhalt.Summen;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungInhalt.Zahlung;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungInhalt.ZuAbschlag;
import org.example.kalkulationsprogramm.util.PdfSchriften;
import org.example.kalkulationsprogramm.util.PdfWriterFabrik;
import org.openpdf.text.Document;
import org.openpdf.text.Element;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;

/**
 * Zeichnet die Lesefassung einer E-Rechnung: ein kompaktes A4-Blatt, das aussieht wie eine
 * gewöhnliche Rechnung und sich für den Ordner des Steuerberaters drucken lässt.
 *
 * <p>Aufbau von oben nach unten: Lieferant und Rechnungsdaten, Empfänger und Bezüge, Positionen
 * (Tabellenkopf wiederholt sich auf Folgeseiten), Zahlung neben den Summen, Hinweise. Links
 * bleiben 25 mm Heftrand zum Lochen; die Fußzeile mit Vermerk und „Seite x von y“ liegt im
 * druckbaren Bereich. Leere Angaben nehmen keinen Platz weg. Rein, ohne Spring und ohne Dateien.
 */
final class ERechnungLesefassungLayout {

    /** 25 mm Heftrand. */
    static final float RAND_LINKS = 71f;
    static final float RAND_RECHTS = 42.5f;
    static final float RAND_OBEN = 40f;
    static final float RAND_UNTEN = 52f;
    /** Grundlinie der Fußzeile: 11 mm über der Blattkante. */
    static final float FUSS_GRUNDLINIE = 31f;

    /**
     * So viele Positionen zeigt die Lesefassung höchstens; der Rest steht nur in der XML. Schützt
     * den Mail-Lauf davor, dass eine riesige XML ihn mit einem PDF aus zehntausenden Zeilen aufhält.
     */
    static final int MAX_POSITIONEN = 2000;

    private static final int LINKS = Element.ALIGN_LEFT;
    private static final int RECHTS = Element.ALIGN_RIGHT;

    private ERechnungLesefassungLayout() {
    }

    static byte[] zeichne(ERechnungInhalt rechnung, String vermerk) {
        ByteArrayOutputStream aus = new ByteArrayOutputStream(32 * 1024);
        Document blatt = new Document(PageSize.A4, RAND_LINKS, RAND_RECHTS, RAND_OBEN, RAND_UNTEN);
        PdfWriter schreiber = PdfWriterFabrik.writer(blatt, aus);
        String kennung = rechnung.nummer() == null ? null
                : rechnung.art() + " " + gekuerzt(ERechnungTexte.einzeilig(rechnung.nummer()), 40);
        schreiber.setPageEvent(new LesefassungBausteine.Fusszeile(vermerk, kennung, FUSS_GRUNDLINIE));
        blatt.addTitle("Lesefassung" + (kennung == null ? "" : " " + kennung));
        blatt.open();
        blatt.add(kopf(rechnung));
        blatt.add(empfaengerUndBezuege(rechnung));
        if (!rechnung.positionen().isEmpty()) {
            blatt.add(positionen(rechnung));
        }
        blatt.add(zahlungUndSummen(rechnung));
        hinweise(blatt, rechnung);
        blatt.close();
        return aus.toByteArray();
    }

    // ---- Kopf: Lieferant links, Rechnungsdaten rechts ----------------------------------------

    private static PdfPTable kopf(ERechnungInhalt rechnung) {
        PdfPTable kopf = tabelle(56f, 44f);
        kopf.addCell(mitAbstand(mitLinieUnten(zelle(lieferant(rechnung.verkaeufer()), LINKS)), 0f, 12f));

        PdfPTable daten = tabelle(1f);
        daten.addCell(zelle(rechnung.art(), TITEL, LINKS));
        List<Angabe> zeilen = new ArrayList<>();
        zeilen.add(new Angabe("Nummer", rechnung.nummer() == null ? "–" : ERechnungTexte.einzeilig(rechnung.nummer())));
        fuege(zeilen, "Datum", ERechnungTexte.datum(rechnung.datum()));
        fuege(zeilen, "Fällig am", ERechnungTexte.datum(rechnung.faellig()));
        fuege(zeilen, "Lieferdatum", ERechnungTexte.datum(rechnung.lieferdatum()));
        fuege(zeilen, "Leistungszeitraum", rechnung.leistungszeitraum());
        daten.addCell(huelle(angaben(zeilen, 40f, 60f)));
        PdfPCell rechts = mitLinieUnten(huelle(daten));
        rechts.setPaddingBottom(5f);
        kopf.addCell(rechts);
        kopf.setSpacingAfter(7f);
        return kopf;
    }

    private static Phrase lieferant(Partei partei) {
        Phrase block = new Phrase();
        if (partei == null) {
            return block;
        }
        zeile(block, partei.name(), NAME);
        zeile(block, partei.zusatz(), TEXT);
        zeile(block, String.join(" · ", partei.anschrift()), TEXT);
        zeile(block, verbunden(" · ", partei.ansprechpartner(), mit("Tel. ", partei.telefon()), partei.email()),
                KLEIN);
        zeile(block, verbunden(" · ", mit("USt-IdNr. ", partei.ustId()), mit("Steuernummer ", partei.steuernummer()),
                mit("Register ", partei.kennung())), KLEIN);
        return block;
    }

    // ---- Empfänger links, Bezüge rechts -------------------------------------------------------

    private static PdfPTable empfaengerUndBezuege(ERechnungInhalt rechnung) {
        PdfPTable zeileZwei = tabelle(56f, 44f);
        Phrase empfaenger = new Phrase();
        zeile(empfaenger, "Rechnung an", MARKE);
        Partei kaeufer = rechnung.kaeufer();
        if (kaeufer != null) {
            zeile(empfaenger, kaeufer.name(), FETT);
            zeile(empfaenger, kaeufer.zusatz(), TEXT);
            kaeufer.anschrift().forEach(anschriftZeile -> zeile(empfaenger, anschriftZeile, TEXT));
            zeile(empfaenger, verbunden(" · ", mit("z. Hd. ", kaeufer.ansprechpartner()),
                    mit("USt-IdNr. ", kaeufer.ustId())), KLEIN);
        }
        zeileZwei.addCell(mitAbstand(zelle(empfaenger, LINKS), 0f, 12f));

        List<Angabe> bezuege = new ArrayList<>(rechnung.bezuege());
        Partei ort = rechnung.lieferort();
        if (ort != null) {
            fuege(bezuege, "Lieferort", verbunden(", ", ort.name(), String.join(", ", ort.anschrift())));
        }
        zeileZwei.addCell(huelle(angaben(bezuege, 40f, 60f)));
        zeileZwei.setSpacingAfter(9f);
        return zeileZwei;
    }

    // ---- Positionen ---------------------------------------------------------------------------

    private static PdfPTable positionen(ERechnungInhalt rechnung) {
        PdfPTable tabelle = tabelle(5f, 46f, 9f, 8f, 13f, 6f, 13f);
        String waehrung = rechnung.waehrung() == null ? "" : " " + rechnung.waehrung();
        String[] koepfe = { "Pos.", "Bezeichnung", "Menge", "Einheit", "Einzelpreis", "USt", "Gesamt" + waehrung };
        for (int spalte = 0; spalte < koepfe.length; spalte++) {
            PdfPCell kopf = mitLinieUnten(zelle(koepfe[spalte], MARKE, spalte < 2 || spalte == 3 ? LINKS : RECHTS));
            kopf.setBackgroundColor(LesefassungBausteine.KOPF_GRUND);
            kopf.setPadding(3f);
            tabelle.addCell(kopf);
        }
        tabelle.setHeaderRows(1);
        List<Position> alle = rechnung.positionen();
        for (Position position : alle.subList(0, Math.min(alle.size(), MAX_POSITIONEN))) {
            tabelle.addCell(positionsZelle(new Phrase(text(position.nr()), TEXT), LINKS));
            tabelle.addCell(positionsZelle(bezeichnung(position), LINKS));
            tabelle.addCell(positionsZelle(new Phrase(ERechnungTexte.menge(position.menge()), TEXT), RECHTS));
            tabelle.addCell(positionsZelle(new Phrase(text(position.einheit()), TEXT), LINKS));
            tabelle.addCell(positionsZelle(new Phrase(einzelpreis(position), TEXT), RECHTS));
            tabelle.addCell(positionsZelle(new Phrase(position.ustSatz() == null ? ""
                    : ERechnungTexte.prozent(position.ustSatz()), TEXT), RECHTS));
            tabelle.addCell(positionsZelle(new Phrase(ERechnungTexte.betrag(position.gesamt()), TEXT), RECHTS));
        }
        if (alle.size() > MAX_POSITIONEN) {
            PdfPCell rest = positionsZelle(new Phrase((alle.size() - MAX_POSITIONEN)
                    + " weitere Positionen stehen nur in der XML-Datei.", FETT), LINKS);
            rest.setColspan(7);
            tabelle.addCell(rest);
        }
        tabelle.setSpacingAfter(8f);
        return tabelle;
    }

    private static PdfPCell positionsZelle(Phrase inhalt, int ausrichtung) {
        PdfPCell zelle = mitLinieUnten(zelle(inhalt, ausrichtung));
        zelle.setPadding(3f);
        zelle.setPaddingTop(2f);
        return zelle;
    }

    /** Erste Zeile der Bezeichnung normal, alles Weitere klein und grau darunter. */
    private static Phrase bezeichnung(Position position) {
        Phrase phrase = new Phrase();
        String[] zeilen = text(position.bezeichnung()).split("\n");
        zeile(phrase, zeilen[0], TEXT);
        for (int i = 1; i < zeilen.length; i++) {
            zeile(phrase, zeilen[i], KLEIN);
        }
        if (position.beschreibung() != null && !position.beschreibung().equals(position.bezeichnung())) {
            zeile(phrase, position.beschreibung(), KLEIN);
        }
        zeile(phrase, String.join(" · ", position.details()), KLEIN);
        return phrase;
    }

    private static String einzelpreis(Position position) {
        String preis = ERechnungTexte.preis(position.einzelpreis());
        BigDecimal basis = position.preisBasisMenge();
        boolean jeMehrere = basis != null && basis.compareTo(BigDecimal.ONE) != 0 && basis.signum() != 0;
        return jeMehrere && !preis.isEmpty() ? preis + " / " + ERechnungTexte.menge(basis) : preis;
    }

    // ---- Zahlung links, Summen rechts ---------------------------------------------------------

    private static PdfPTable zahlungUndSummen(ERechnungInhalt rechnung) {
        PdfPTable block = tabelle(54f, 46f);
        block.addCell(mitAbstand(huelle(zahlung(rechnung)), 0f, 18f));
        block.addCell(huelle(summen(rechnung)));
        block.setKeepTogether(true);
        block.setSpacingAfter(8f);
        return block;
    }

    private static PdfPTable zahlung(ERechnungInhalt rechnung) {
        Zahlung zahlung = rechnung.zahlung();
        List<Angabe> zeilen = new ArrayList<>();
        fuege(zeilen, "Fällig am", ERechnungTexte.datum(rechnung.faellig()));
        if (zahlung != null) {
            fuege(zeilen, "Zahlungsart", zahlung.art());
            fuege(zeilen, "Empfänger", zahlung.kontoinhaber());
            fuege(zeilen, "IBAN", zahlung.iban());
            fuege(zeilen, "BIC", zahlung.bic());
            fuege(zeilen, "Verwendungszweck", zahlung.verwendungszweck());
            fuege(zeilen, "Mandat", zahlung.mandat());
            fuege(zeilen, "Gläubiger-ID", zahlung.glaeubigerId());
            fuege(zeilen, "Abbuchung von", zahlung.abbuchungskonto());
        }
        PdfPTable tabelle = tabelle(1f);
        if (zeilen.isEmpty() && (zahlung == null || zahlung.bedingungen().isEmpty())) {
            tabelle.addCell(zelle("", TEXT, LINKS));
            return tabelle;
        }
        tabelle.addCell(zelle("Zahlung", MARKE, LINKS));
        tabelle.addCell(huelle(angaben(zeilen, 32f, 68f)));
        if (zahlung != null) {
            zahlung.bedingungen().forEach(bedingung -> tabelle.addCell(zelle(bedingung, TEXT, LINKS)));
        }
        return tabelle;
    }

    private static PdfPTable summen(ERechnungInhalt rechnung) {
        Summen summen = rechnung.summen();
        String waehrung = rechnung.waehrung() == null ? "" : " " + rechnung.waehrung();
        PdfPTable tabelle = tabelle(60f, 40f);
        boolean mitZuAbschlag = !rechnung.zuAbschlaege().isEmpty();
        if (mitZuAbschlag) {
            summe(tabelle, "Summe Positionen", summen.positionen());
            for (ZuAbschlag eintrag : rechnung.zuAbschlaege()) {
                BigDecimal betrag = eintrag.betrag() == null || eintrag.zuschlag() ? eintrag.betrag()
                        : eintrag.betrag().negate();
                summe(tabelle, ERechnungTexte.einzeilig(eintrag.grund()), betrag);
            }
        }
        summe(tabelle, "Nettobetrag", summen.netto());
        for (Steuer steuer : rechnung.steuern()) {
            String name = ERechnungTexte.steuerart(steuer.kategorie(), steuer.satz());
            boolean mehrere = rechnung.steuern().size() > 1;
            summe(tabelle, mehrere && steuer.basis() != null
                    ? name + " auf " + ERechnungTexte.betrag(steuer.basis()) : name, steuer.betrag());
        }
        if (rechnung.steuern().isEmpty()) {
            summe(tabelle, "Umsatzsteuer", summen.steuer());
        }
        BigDecimal zahlbetrag = summen.zahlbetrag();
        boolean abweichend = zahlbetrag != null && summen.brutto() != null
                && zahlbetrag.compareTo(summen.brutto()) != 0;
        if (abweichend) {
            summe(tabelle, "Bruttobetrag", summen.brutto());
            summe(tabelle, "Bereits gezahlt", summen.vorauszahlung() == null ? null
                    : summen.vorauszahlung().negate());
            summe(tabelle, "Rundung", summen.rundung() == null || summen.rundung().signum() == 0 ? null
                    : summen.rundung());
        }
        BigDecimal schluss = zahlbetrag != null ? zahlbetrag : summen.brutto();
        if (schluss != null) {
            PdfPCell name = zelle(abweichend ? "Zu zahlen" : "Gesamtbetrag", SUMME, LINKS);
            PdfPCell wert = zelle(ERechnungTexte.betrag(schluss) + waehrung, SUMME, RECHTS);
            for (PdfPCell zelle : List.of(name, wert)) {
                zelle.setBorder(Rectangle.TOP);
                zelle.setBorderColor(PdfSchriften.TEXTFARBE);
                zelle.setBorderWidth(0.8f);
                zelle.setPaddingTop(3f);
                tabelle.addCell(zelle);
            }
        }
        for (Steuer steuer : rechnung.steuern()) {
            if (steuer.befreiungsgrund() != null) {
                PdfPCell grund = zelle(ERechnungTexte.einzeilig(steuer.befreiungsgrund()), KLEIN, LINKS);
                grund.setColspan(2);
                tabelle.addCell(grund);
            }
        }
        return tabelle;
    }

    private static void summe(PdfPTable tabelle, String name, BigDecimal betrag) {
        if (betrag == null) {
            return;
        }
        tabelle.addCell(zelle(name, TEXT, LINKS));
        tabelle.addCell(zelle(ERechnungTexte.betrag(betrag), TEXT, RECHTS));
    }

    // ---- Hinweise -----------------------------------------------------------------------------

    private static void hinweise(Document blatt, ERechnungInhalt rechnung) {
        if (rechnung.hinweise().isEmpty()) {
            return;
        }
        Paragraph marke = new Paragraph("Hinweise", MARKE);
        marke.setLeading(10f);
        blatt.add(marke);
        for (String hinweis : rechnung.hinweise()) {
            Paragraph absatz = new Paragraph(hinweis, TEXT);
            absatz.setLeading(11f);
            absatz.setSpacingAfter(2f);
            blatt.add(absatz);
        }
    }

    // ---- kleine Helfer ------------------------------------------------------------------------

    private static void fuege(List<Angabe> ziel, String name, String wert) {
        if (wert != null && !wert.isBlank()) {
            ziel.add(new Angabe(name, ERechnungTexte.einzeilig(wert)));
        }
    }

    private static String mit(String vorsatz, String wert) {
        return wert == null || wert.isBlank() ? null : vorsatz + ERechnungTexte.einzeilig(wert);
    }

    private static String verbunden(String trenner, String... teile) {
        StringJoiner verbunden = new StringJoiner(trenner);
        for (String teil : teile) {
            if (teil != null && !teil.isBlank()) {
                verbunden.add(ERechnungTexte.einzeilig(teil));
            }
        }
        return verbunden.length() == 0 ? null : verbunden.toString();
    }

    private static String text(String wert) {
        return wert == null ? "" : wert;
    }

    private static String gekuerzt(String text, int laenge) {
        return text.length() <= laenge ? text : text.substring(0, laenge - 1) + "…";
    }
}
