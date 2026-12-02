package org.example.kalkulationsprogramm.service.zeitbericht;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.service.pdf.PdfBerichtBausteine;
import org.example.kalkulationsprogramm.service.pdf.PdfDesign;
import org.example.kalkulationsprogramm.service.pdf.PdfFirmenDesign;
import org.example.kalkulationsprogramm.service.zeitbericht.MitarbeiterBerichtDaten.Tag;
import org.example.kalkulationsprogramm.util.PdfWriterFabrik;
import org.openpdf.text.Document;
import org.openpdf.text.DocumentException;
import org.openpdf.text.PageSize;
import org.openpdf.text.pdf.PdfWriter;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import static org.example.kalkulationsprogramm.service.pdf.PdfBerichtBausteine.kopf;
import static org.example.kalkulationsprogramm.service.pdf.PdfBerichtBausteine.zwischenueberschrift;
import static org.example.kalkulationsprogramm.service.zeitbericht.MitarbeiterBerichtTageslistePdf.DATUM;

/**
 * Baut den Zeitbericht für einen oder mehrere Mitarbeiter als ein PDF; jeder Mitarbeiter beginnt auf einer neuen
 * Seite.
 *
 * <p>Seitenaufbau: Seite 1 ist die „Gesamtübersicht“ (Kacheln, Erklärzeile, Stundenkonto, Urlaub, „Monat für Monat“,
 * Korrekturen, „So wird gerechnet“, Unterschriften). Bei mehr als {@value MitarbeiterBerichtKorrekturenPdf#MAX_AUF_UEBERSICHT}
 * Korrekturen stehen diese auf einer eigenen Seite. Danach (wählbar) je Monat genau eine Seite: Überschrift,
 * Monatszeile und Tagesliste mit Wochenzeilen. Ein Bericht über nur einen Monat setzt die Tagesliste direkt unter
 * die Übersicht.
 */
@Service
@RequiredArgsConstructor
public class MitarbeiterBerichtPdfService {

    private final PdfFirmenDesign pdfFirmenDesign;
    private final Clock clock;

    public byte[] erzeuge(List<MitarbeiterBerichtDaten> berichte, boolean mitTagesliste, boolean mitUnterschrift) {
        PdfDesign design = pdfFirmenDesign.laden();
        Document document = new Document(PageSize.A4, 36, 36, 30, 44);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        PdfWriter writer = PdfWriterFabrik.writer(document, out);
        writer.setPageEvent(PdfBerichtBausteine.fusszeile(design, LocalDate.now(clock)));
        document.open();
        try {
            for (int i = 0; i < berichte.size(); i++) {
                if (i > 0) {
                    document.newPage();
                }
                bericht(document, berichte.get(i), design, mitTagesliste, mitUnterschrift);
            }
        } catch (DocumentException e) {
            throw new IllegalStateException("Zeitbericht konnte nicht als PDF erstellt werden.", e);
        } finally {
            document.close();
        }
        return out.toByteArray();
    }

    private static void bericht(Document document, MitarbeiterBerichtDaten b, PdfDesign design,
            boolean mitTagesliste, boolean mitUnterschrift) throws DocumentException {
        boolean mehrereMonate = BerichtMonate.anzeigen(b);
        boolean korrekturenExtra = b.korrekturen().size() > MitarbeiterBerichtKorrekturenPdf.MAX_AUF_UEBERSICHT;
        uebersicht(document, b, design, mitUnterschrift, korrekturenExtra);
        if (korrekturenExtra) {
            document.newPage();
            korrekturen(document, b, design);
        }
        if (!mitTagesliste) {
            return;
        }
        if (!mehrereMonate) {
            document.add(zwischenueberschrift("Tag für Tag", design));
            document.add(MitarbeiterBerichtTageslistePdf.tabelle(b.tage(), b.korrekturen(), design));
            return;
        }
        for (BerichtMonate.Monat monat : b.monate()) {
            document.newPage();
            document.add(zwischenueberschrift(MitarbeiterBerichtMonatePdf.ueberschrift(monat, b.name()), design));
            document.add(MitarbeiterBerichtMonatePdf.monatszeile(monat, !b.ohneStundenkonto(), design));
            List<Tag> tage = b.tage().stream()
                    .filter(t -> !t.datum().isBefore(monat.von()) && !t.datum().isAfter(monat.bis())).toList();
            document.add(MitarbeiterBerichtTageslistePdf.tabelle(tage, b.korrekturen(), design));
        }
    }

    private static void uebersicht(Document document, MitarbeiterBerichtDaten b, PdfDesign design,
            boolean mitUnterschrift, boolean korrekturenExtra) throws DocumentException {
        kopf(document, design, "Zeitbericht " + b.name(), b.von().format(DATUM) + " bis " + b.bis().format(DATUM));
        document.add(zwischenueberschrift("Gesamtübersicht", design));
        document.add(MitarbeiterBerichtUebersichtPdf.kacheln(b, design));
        document.add(MitarbeiterBerichtUebersichtPdf.erklaerung(b));
        if (b.ohneStundenkonto()) {
            document.add(MitarbeiterBerichtUebersichtPdf.keinStundenkonto());
        } else {
            document.add(zwischenueberschrift("Stundenkonto", design));
            document.add(MitarbeiterBerichtUebersichtPdf.stundenkonto(b.stundenkonto(), design));
        }
        document.add(zwischenueberschrift("Urlaub " + b.urlaub().jahr() + " (Tage)", design));
        document.add(MitarbeiterBerichtUrlaubPdf.tabelle(b.urlaub(), design));
        if (BerichtMonate.anzeigen(b)) {
            document.add(zwischenueberschrift("Monat für Monat", design));
            document.add(MitarbeiterBerichtMonatePdf.tabelle(b, design));
        }
        if (!b.korrekturen().isEmpty() && !korrekturenExtra) {
            korrekturen(document, b, design);
        }
        document.add(MitarbeiterBerichtUebersichtPdf.soWirdGerechnet(b.ohneStundenkonto()));
        if (mitUnterschrift) {
            document.add(MitarbeiterBerichtUebersichtPdf.unterschrift());
        }
    }

    private static void korrekturen(Document document, MitarbeiterBerichtDaten b, PdfDesign design)
            throws DocumentException {
        document.add(zwischenueberschrift("Korrekturen im Zeitraum", design));
        document.add(MitarbeiterBerichtKorrekturenPdf.tabelle(b.korrekturen(), design));
    }
}
