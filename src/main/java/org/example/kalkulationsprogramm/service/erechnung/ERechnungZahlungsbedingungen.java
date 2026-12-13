package org.example.kalkulationsprogramm.service.erechnung;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.util.SicheresXml;
import org.w3c.dom.Element;

/**
 * Rechnungsdatum, Fälligkeit, Netto-Tage und Skonto einer E-Rechnung – die einzige Stelle, die
 * diese Werte für die Geschäftsdaten aus der XML liest: für reine XML ({@code DokumentAnalyseService},
 * auch in der Import-Vorschau) und für die eingebettete XML eines ZUGFeRD-PDFs
 * ({@code ZugferdExtractorService}). Rein, ohne Spring; beide Schreibweisen (CII und UBL).
 *
 * <p>Quellen: CII {@code ExchangedDocument/IssueDateTime/DateTimeString},
 * {@code SpecifiedTradePaymentTerms/DueDateDateTime/DateTimeString} und als Text
 * {@code SpecifiedTradePaymentTerms/Description} sowie
 * {@code SpecifiedTradeSettlementPaymentMeans/Information}; UBL {@code IssueDate},
 * {@code DueDate} bzw. {@code PaymentMeans/PaymentDueDate}, als Text {@code PaymentTerms/Note} und
 * {@code PaymentMeans/InstructionNote}. Den Text liest {@link ZahlungsbedingungText}, das Skonto
 * {@link ERechnungSkonto#kuerzeste}.
 *
 * <p>Plausibilität: Nennen mehrere Zahlungsbedingungen eine Fälligkeit, zählt die späteste (die
 * frühere ist meist das Skonto-Datum). Nennt der Text Netto-Tage und fehlt die Fälligkeit oder liegt
 * sie vor Rechnungsdatum + Netto-Tage (manche Lieferanten schicken als Fälligkeit das
 * Rechnungsdatum oder das Skonto-Datum), gilt Rechnungsdatum + Netto-Tage; sonst die Fälligkeit aus
 * der XML. Netto-Tage kommen aus dem Text,
 * sonst aus Fälligkeit − Rechnungsdatum, wenn das größer als null ist.
 *
 * @param rechnungsdatum Rechnungsdatum oder {@code null}
 * @param faellig Zahlungsziel oder {@code null}
 * @param nettoTage Zahlungsziel in Tagen oder {@code null}
 * @param skonto Skonto mit der kürzesten Frist oder {@code null}
 */
public record ERechnungZahlungsbedingungen(LocalDate rechnungsdatum, LocalDate faellig, Integer nettoTage,
        ERechnungSkonto skonto) {

    /**
     * Die Zahlungsbedingungen aus dem Inhalt einer E-Rechnungs-XML – leer, wenn die Datei nicht
     * sicher lesbar ist, kein CII-/UBL-Wurzelelement hat oder größer ist als
     * {@link AnhangPaarung#MAX_XML_BYTES}.
     */
    public static Optional<ERechnungZahlungsbedingungen> ausXml(String xmlInhalt) {
        if (xmlInhalt == null || xmlInhalt.isBlank() || xmlInhalt.length() > AnhangPaarung.MAX_XML_BYTES) {
            return Optional.empty();
        }
        try {
            return ausWurzel(SicheresXml.parse(xmlInhalt).getDocumentElement());
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    static Optional<ERechnungZahlungsbedingungen> ausWurzel(Element wurzel) {
        String kennung = ERechnungLeser.wurzelKennung(wurzel);
        XmlKnoten knoten = XmlKnoten.von(wurzel);
        List<String> texte = new ArrayList<>();
        LocalDate datum;
        LocalDate faellig = null;
        if (ERechnungLeser.CII.equals(kennung)) {
            datum = ERechnungTexte.liesDatum(knoten.text("ExchangedDocument/IssueDateTime/DateTimeString"));
            XmlKnoten abrechnung = knoten.kind("SupplyChainTradeTransaction/ApplicableHeaderTradeSettlement");
            // Mehrere Bedingungen (z. B. Skonto-Block mit eigenem Datum): die späteste Fälligkeit zählt.
            for (XmlKnoten bedingung : abrechnung.alle("SpecifiedTradePaymentTerms")) {
                faellig = spaeter(faellig,
                        ERechnungTexte.liesDatum(bedingung.text("DueDateDateTime/DateTimeString")));
                texte.add(bedingung.text("Description"));
            }
            abrechnung.alle("SpecifiedTradeSettlementPaymentMeans").forEach(mittel -> texte.add(mittel.text("Information")));
        } else if (ERechnungLeser.UBL_RECHNUNG.equals(kennung) || ERechnungLeser.UBL_GUTSCHRIFT.equals(kennung)) {
            datum = ERechnungTexte.liesDatum(knoten.text("IssueDate"));
            faellig = ERechnungTexte.liesDatum(ERechnungLeser.ersterText(knoten.text("DueDate"),
                    knoten.text("PaymentMeans/PaymentDueDate")));
            knoten.alle("PaymentTerms").forEach(bedingung -> texte.add(bedingung.text("Note")));
            knoten.alle("PaymentMeans").forEach(mittel -> texte.add(mittel.text("InstructionNote")));
        } else {
            return Optional.empty();
        }
        List<ZahlungsbedingungText> gelesen = texte.stream().filter(text -> text != null)
                .map(ZahlungsbedingungText::lies).toList();
        return Optional.of(bestimme(datum, faellig, nettoTageAus(gelesen),
                ERechnungSkonto.kuerzeste(wurzel, gelesen).orElse(null)));
    }

    private static LocalDate spaeter(LocalDate bisher, LocalDate neu) {
        return bisher == null || (neu != null && neu.isAfter(bisher)) ? neu : bisher;
    }

    /** Größte Netto-Frist aller Texte; {@code null}, wenn keiner eine nennt. */
    private static Integer nettoTageAus(List<ZahlungsbedingungText> texte) {
        Integer groesste = null;
        for (ZahlungsbedingungText text : texte) {
            Integer tage = text.nettoTage();
            if (tage != null && (groesste == null || tage > groesste)) {
                groesste = tage;
            }
        }
        return groesste;
    }

    /** Die Plausibilitätsregel (siehe Klassenkommentar). */
    static ERechnungZahlungsbedingungen bestimme(LocalDate datum, LocalDate faelligXml, Integer nettoTageText,
            ERechnungSkonto skonto) {
        LocalDate faellig = faelligXml;
        if (datum != null && nettoTageText != null) {
            LocalDate nachText = datum.plusDays(nettoTageText);
            if (faelligXml == null || (nettoTageText > 0 && faelligXml.isBefore(nachText))) {
                faellig = nachText;
            }
        }
        Integer nettoTage = nettoTageText;
        if (nettoTage == null && datum != null && faelligXml != null) {
            long tage = ChronoUnit.DAYS.between(datum, faelligXml);
            nettoTage = tage > 0 ? (int) tage : null;
        }
        return new ERechnungZahlungsbedingungen(datum, faellig, nettoTage, skonto);
    }
}
