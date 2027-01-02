package org.example.kalkulationsprogramm.service.rechnungpdf;

import static org.example.kalkulationsprogramm.service.rechnungpdf.RechnungPdfStil.AKZENTFARBE;
import static org.example.kalkulationsprogramm.service.rechnungpdf.RechnungPdfStil.LINIE_STAERKE;
import static org.example.kalkulationsprogramm.service.rechnungpdf.RechnungPdfStil.TEXT_GEDAEMPFT;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.service.RechnungPdfService.AbrechnungsverlaufPdfDto;
import org.example.kalkulationsprogramm.service.RechnungPdfService.AbschlagInfoPdfDto;
import org.example.kalkulationsprogramm.service.RechnungPdfService.ContentBlockDto;
import org.example.kalkulationsprogramm.service.RechnungPdfService.RechnungDto;
import org.example.kalkulationsprogramm.service.steuer.DokumentSteuer;
import org.example.kalkulationsprogramm.service.steuer.SteuerRechnung;
import org.example.kalkulationsprogramm.util.PdfSchriften;
import org.example.kalkulationsprogramm.util.RabattRechner;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.Phrase;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;

/**
 * Summenblock im Rechnungs-PDF: Netto, Rabatt, Umsatzsteuer und Gesamtsumme bzw. Zahlbetrag. Mit
 * Bezug zu Angebot oder Auftragsbestätigung setzt stattdessen {@link RechnungAbrechnungsstandPdf}
 * die Zeilen. Reine Klasse ohne Spring.
 *
 * <p>Ohne Umsatzsteuer ({@link DokumentSteuer#weistSteuerAus()} ist {@code false}) fehlen die Zeile
 * „Umsatzsteuer“ und die Wörter „netto“/„brutto“; unter der Summe steht der Hinweis der Steuerart.
 * Ganz unten folgt bei Dokumenten mit Skonto der {@link SkontoSatz}.
 */
public final class RechnungSummenPdf {

    private final DokumentSteuer steuer;
    private final boolean abschlag;
    private final BigDecimal positionenNetto;
    /** Netto vor dem Gesamtrabatt: Abschlagsbetrag oder Summe der Positionen. */
    private final BigDecimal netto;
    /** {@code null} ohne Rabatt. */
    private final BigDecimal rabattProzent;
    private final BigDecimal rabattBetrag;
    private final BigDecimal nettoNachRabatt;
    private final AbschlagInfoPdfDto abschlagInfo;
    private final NumberFormat nf = SummenblockBausteine.betragsformat();
    private final Font normalFont = PdfSchriften.brieftext(10, Font.NORMAL, PdfSchriften.TEXTFARBE);

    private RechnungSummenPdf(List<ContentBlockDto> bloecke, RechnungDto daten) {
        steuer = daten.steuer();
        positionenNetto = bloecke.stream()
                .filter(block -> block.isService() && block.gesamt() != null && !block.optional())
                .map(ContentBlockDto::gesamt)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        abschlag = daten.betragNetto() != null;
        netto = abschlag ? daten.betragNetto() : positionenNetto;
        // Rundung zentral über RabattRechner, damit gespeicherter Betrag, E-Rechnung und diese
        // Anzeige nicht um einen Cent auseinanderlaufen.
        rabattProzent = RabattRechner.normalisiereProzent(daten.globalRabattProzent()) != null
                ? daten.globalRabattProzent() : null;
        rabattBetrag = RabattRechner.rabattBetrag(netto, daten.globalRabattProzent());
        nettoNachRabatt = RabattRechner.nettoNachRabatt(netto, daten.globalRabattProzent());
        abschlagInfo = daten.abschlagInfo();
    }

    /**
     * Baut den Summenblock als eine Zelle, damit er nie über zwei Seiten zerrissen wird.
     *
     * @param bloecke Inhalt, dessen Positionen zur Summe zählen (Bedarfspositionen nicht)
     * @return leer bei Mahnungen: Dort steht der offene Betrag schon in der Forderungs-Box
     */
    public static Optional<PdfPTable> tabelle(List<ContentBlockDto> bloecke, RechnungDto daten) {
        if (daten.kopfdaten().istMahnung()) {
            return Optional.empty();
        }
        // Immer drei Spalten: Bezeichnung | Prozent | Betrag
        PdfPTable summen = new PdfPTable(new float[] { 6f, 2f, 2f });
        summen.setWidthPercentage(100);
        BigDecimal zahlbetrag = new RechnungSummenPdf(bloecke, daten).fuelle(summen, daten.abrechnungsverlauf(),
                daten.kopfdaten().dokumentTyp());
        SkontoSatz.haengeAn(summen, daten, zahlbetrag);
        return Optional.of(zusammengehalten(summen));
    }

    /** Gedruckter Zahlbetrag des ganzen Dokuments, aus derselben Rechnung wie {@link #tabelle}. */
    static BigDecimal zahlbetrag(RechnungDto daten) {
        List<ContentBlockDto> bloecke = daten.contentBlocks() == null ? List.of() : daten.contentBlocks();
        return new RechnungSummenPdf(bloecke, daten).fuelle(new PdfPTable(3), daten.abrechnungsverlauf(),
                daten.kopfdaten().dokumentTyp());
    }

    private static PdfPTable zusammengehalten(PdfPTable summen) {
        PdfPTable huelle = new PdfPTable(1);
        huelle.setWidthPercentage(100);
        huelle.setSpacingBefore(15f);
        huelle.setSpacingAfter(10f);
        huelle.setKeepTogether(true);
        huelle.setSplitLate(true);
        huelle.setSplitRows(false);
        PdfPCell zelle = new PdfPCell(summen);
        zelle.setBorder(Rectangle.NO_BORDER);
        zelle.setPadding(0);
        huelle.addCell(zelle);
        return huelle;
    }

    /** @return gedruckter Zahlbetrag */
    private BigDecimal fuelle(PdfPTable summen, AbrechnungsverlaufPdfDto verlauf, String dokumentTyp) {
        boolean hatBasisdokument = verlauf != null && verlauf.basisdokumentBetragNetto() != null
                && verlauf.basisdokumentBetragNetto().signum() > 0;
        if (hatBasisdokument) {
            return RechnungAbrechnungsstandPdf.fuelle(summen, new RechnungAbrechnungsstandPdf.Eingabe(verlauf,
                    dokumentTyp, abschlag, netto, rabattProzent, rabattBetrag, nettoNachRabatt, abschlagInfo,
                    steuer));
        }
        return steuer.weistSteuerAus() ? mitUmsatzsteuer(summen) : ohneUmsatzsteuer(summen);
    }

    private BigDecimal mitUmsatzsteuer(PdfPTable summen) {
        obereLinie(summen);
        if (abschlag && positionenNetto.signum() > 0) {
            gesamtauftragssumme(summen, "Gesamtauftragssumme (netto)");
        }
        betragsZeile(summen, abschlag ? "Abschlagsbetrag (netto)" : "Nettosumme", nettoNachRabatt);
        abschlagHinweis(summen);
        rabatt(summen);
        BigDecimal betrag = SteuerRechnung.steuer(nettoNachRabatt, steuer.satz());
        zeile(summen, "Umsatzsteuer", steuer.prozentText() + " %", euro(betrag), normalFont, 3f);
        BigDecimal brutto = nettoNachRabatt.add(betrag);
        gesamt(summen, brutto);
        return brutto;
    }

    /** Ohne Umsatzsteuer; ohne Rabatt und Abschlag reicht die Gesamtsumme, sie stünde sonst doppelt da. */
    private BigDecimal ohneUmsatzsteuer(PdfPTable summen) {
        obereLinie(summen);
        if (abschlag && positionenNetto.signum() > 0) {
            gesamtauftragssumme(summen, "Gesamtauftragssumme");
        }
        if (abschlag) {
            betragsZeile(summen, "Abschlagsbetrag", netto);
            abschlagHinweis(summen);
        } else if (rabattProzent != null) {
            betragsZeile(summen, "Zwischensumme", netto);
        }
        rabatt(summen);
        gesamt(summen, nettoNachRabatt);
        SummenblockBausteine.steuerHinweis(summen, steuer);
        return nettoNachRabatt;
    }

    private static void obereLinie(PdfPTable summen) {
        PdfPCell linie = new PdfPCell();
        linie.setBorder(Rectangle.TOP);
        linie.setBorderColor(AKZENTFARBE);
        linie.setBorderWidth(LINIE_STAERKE);
        linie.setColspan(3);
        linie.setFixedHeight(8f);
        summen.addCell(linie);
    }

    private void gesamtauftragssumme(PdfPTable summen, String bezeichnung) {
        PdfPCell label = zelle(bezeichnung, normalFont, 6f);
        label.setColspan(2);
        summen.addCell(label);
        summen.addCell(rechts(zelle(euro(positionenNetto), normalFont, 6f)));
    }

    private void betragsZeile(PdfPTable summen, String bezeichnung, BigDecimal betrag) {
        zeile(summen, bezeichnung, "", euro(betrag), normalFont, 6f);
    }

    /**
     * Wie der Abschlag eingegeben wurde (Prozent oder Bruttobetrag). Bei 0 % ist der Zahlbetrag schon
     * der Bruttobetrag; eine Eingabe von vor dem Umstellen passte nicht mehr dazu und entfällt.
     */
    private void abschlagHinweis(PdfPTable summen) {
        if (!abschlag || abschlagInfo == null || abschlagInfo.eingabeWert() == null) {
            return;
        }
        String hinweis;
        if ("prozent".equals(abschlagInfo.modus())) {
            hinweis = "(ca. " + abschlagInfo.eingabeWert().stripTrailingZeros().toPlainString().replace('.', ',')
                    + "% der Gesamtsumme)";
        } else if ("brutto".equals(abschlagInfo.modus()) && steuer.satz().signum() != 0) {
            hinweis = "(Eingabe: " + euro(abschlagInfo.eingabeWert()) + " brutto)";
        } else {
            return;
        }
        PdfPCell zelle = zelle(hinweis, PdfSchriften.brieftext(8, Font.ITALIC, TEXT_GEDAEMPFT), 0f);
        zelle.setPaddingLeft(8f);
        zelle.setColspan(3);
        summen.addCell(zelle);
    }

    private void rabatt(PdfPTable summen) {
        if (rabattProzent != null) {
            zeile(summen, "Rabatt", nf.format(rabattProzent) + " %", "-" + euro(rabattBetrag),
                    PdfSchriften.brieftext(10, Font.ITALIC, AKZENTFARBE), 3f);
        }
    }

    private void gesamt(PdfPTable summen, BigDecimal betrag) {
        PdfPCell abstand = new PdfPCell(new Phrase("", normalFont));
        abstand.setBorder(Rectangle.NO_BORDER);
        abstand.setFixedHeight(6f);
        abstand.setColspan(3);
        summen.addCell(abstand);
        SummenblockBausteine.gesamtZeile(summen, abschlag ? "Zahlbetrag" : "Gesamtsumme", euro(betrag));
        SummenblockBausteine.abschlussLinie(summen);
    }

    private static void zeile(PdfPTable summen, String label, String mitte, String betrag, Font font, float abstandOben) {
        summen.addCell(zelle(label, font, abstandOben));
        summen.addCell(rechts(zelle(mitte, font, abstandOben)));
        summen.addCell(rechts(zelle(betrag, font, abstandOben)));
    }

    private static PdfPCell zelle(String text, Font font, float abstandOben) {
        PdfPCell zelle = new PdfPCell(new Phrase(text, font));
        zelle.setBorder(Rectangle.NO_BORDER);
        zelle.setPaddingTop(abstandOben);
        zelle.setPaddingBottom(3f);
        return zelle;
    }

    private static PdfPCell rechts(PdfPCell zelle) {
        zelle.setHorizontalAlignment(Element.ALIGN_RIGHT);
        return zelle;
    }

    private String euro(BigDecimal betrag) {
        return nf.format(betrag) + " €";
    }
}
