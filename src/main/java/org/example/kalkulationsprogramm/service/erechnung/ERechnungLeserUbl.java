package org.example.kalkulationsprogramm.service.erechnung;

import static org.example.kalkulationsprogramm.service.erechnung.ERechnungLeser.angabe;
import static org.example.kalkulationsprogramm.service.erechnung.ERechnungLeser.detail;
import static org.example.kalkulationsprogramm.service.erechnung.ERechnungLeser.ersterText;
import static org.example.kalkulationsprogramm.service.erechnung.ERechnungLeser.ortszeile;
import static org.example.kalkulationsprogramm.service.erechnung.ERechnungLeser.wahr;
import static org.example.kalkulationsprogramm.service.erechnung.ERechnungLeser.zeile;

import java.util.ArrayList;
import java.util.List;

import org.example.kalkulationsprogramm.service.erechnung.ERechnungInhalt.Angabe;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungInhalt.Partei;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungInhalt.Position;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungInhalt.Steuer;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungInhalt.Summen;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungInhalt.Zahlung;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungInhalt.ZuAbschlag;

/** Liest eine E-Rechnung in UBL-Schreibweise ({@code Invoice} oder {@code CreditNote}). */
final class ERechnungLeserUbl {

    private ERechnungLeserUbl() {
    }

    static ERechnungInhalt lies(XmlKnoten wurzel, boolean gutschrift) {
        String waehrung = wurzel.text("DocumentCurrencyCode");
        XmlKnoten verkaeufer = wurzel.kind("AccountingSupplierParty/Party");
        XmlKnoten kaeufer = wurzel.kind("AccountingCustomerParty/Party");

        List<Angabe> bezuege = new ArrayList<>();
        angabe(bezuege, "Kundennummer", kaeufer.text("PartyIdentification/ID"));
        angabe(bezuege, "Bestellnummer", wurzel.text("OrderReference/ID"));
        angabe(bezuege, "Auftragsnummer", wurzel.text("OrderReference/SalesOrderID"));
        angabe(bezuege, "Lieferschein", wurzel.text("DespatchDocumentReference/ID"));
        angabe(bezuege, "Vertrag", wurzel.text("ContractDocumentReference/ID"));
        angabe(bezuege, "Projekt", wurzel.text("ProjectReference/ID"));
        angabe(bezuege, "Zu Rechnung", wurzel.text("BillingReference/InvoiceDocumentReference/ID"));
        angabe(bezuege, "Ihr Zeichen", wurzel.text("BuyerReference"));

        XmlKnoten summen = wurzel.kind("LegalMonetaryTotal");
        return new ERechnungInhalt(
                ERechnungTexte.rechnungsart(ersterText(wurzel.text("InvoiceTypeCode"),
                        wurzel.text("CreditNoteTypeCode")), gutschrift),
                wurzel.text("ID"),
                ERechnungTexte.liesDatum(wurzel.text("IssueDate")),
                ERechnungTexte.liesDatum(ersterText(wurzel.text("DueDate"),
                        wurzel.text("PaymentMeans/PaymentDueDate"))),
                ERechnungTexte.liesDatum(wurzel.text("Delivery/ActualDeliveryDate")),
                zeitraum(wurzel.kind("InvoicePeriod")),
                waehrung,
                partei(verkaeufer),
                partei(kaeufer),
                lieferort(wurzel.kind("Delivery")),
                bezuege,
                ERechnungLeser.bemerkungen(wurzel.alle("Note"), null),
                positionen(wurzel, gutschrift),
                zuAbschlaege(wurzel),
                new Summen(summen.zahl("LineExtensionAmount"), summen.zahl("AllowanceTotalAmount"),
                        summen.zahl("ChargeTotalAmount"), summen.zahl("TaxExclusiveAmount"),
                        wurzel.zahl("TaxTotal/TaxAmount"), summen.zahl("TaxInclusiveAmount"),
                        summen.zahl("PrepaidAmount"), summen.zahl("PayableRoundingAmount"),
                        summen.zahl("PayableAmount")),
                steuern(wurzel),
                zahlung(wurzel, verkaeufer, waehrung));
    }

    private static String zeitraum(XmlKnoten zeitraum) {
        return ERechnungTexte.zeitraum(ERechnungTexte.liesDatum(zeitraum.text("StartDate")),
                ERechnungTexte.liesDatum(zeitraum.text("EndDate")));
    }

    private static Partei partei(XmlKnoten partei) {
        String rechtsname = partei.text("PartyLegalEntity/RegistrationName");
        String handelsname = partei.text("PartyName/Name");
        String name = ersterText(rechtsname, handelsname);
        String ustId = null;
        String steuernummer = null;
        for (XmlKnoten steuer : partei.alle("PartyTaxScheme")) {
            if ("VAT".equalsIgnoreCase(steuer.text("TaxScheme/ID"))) {
                ustId = steuer.text("CompanyID");
            } else {
                steuernummer = steuer.text("CompanyID");
            }
        }
        XmlKnoten kontakt = partei.kind("Contact");
        return new Partei(name,
                handelsname != null && !handelsname.equals(name) ? handelsname : null,
                anschrift(partei.kind("PostalAddress")), ustId, steuernummer,
                partei.text("PartyLegalEntity/CompanyID"), kontakt.text("Name"), kontakt.text("Telephone"),
                kontakt.text("ElectronicMail"));
    }

    private static List<String> anschrift(XmlKnoten adresse) {
        List<String> zeilen = new ArrayList<>();
        zeile(zeilen, adresse.text("StreetName"));
        zeile(zeilen, adresse.text("AdditionalStreetName"));
        zeile(zeilen, adresse.text("AddressLine/Line"));
        ortszeile(zeilen, adresse.text("PostalZone"), adresse.text("CityName"),
                adresse.text("Country/IdentificationCode"));
        return zeilen;
    }

    private static Partei lieferort(XmlKnoten lieferung) {
        List<String> anschrift = anschrift(lieferung.kind("DeliveryLocation/Address"));
        String name = lieferung.text("DeliveryParty/PartyName/Name");
        if (anschrift.isEmpty() && name == null) {
            return null;
        }
        return new Partei(name, null, anschrift, null, null, null, null, null, null);
    }

    private static List<Position> positionen(XmlKnoten wurzel, boolean gutschrift) {
        List<Position> positionen = new ArrayList<>();
        for (XmlKnoten zeile : wurzel.alle(gutschrift ? "CreditNoteLine" : "InvoiceLine")) {
            XmlKnoten artikel = zeile.kind("Item");
            XmlKnoten menge = zeile.kind(gutschrift ? "CreditedQuantity" : "InvoicedQuantity");
            List<String> details = new ArrayList<>();
            detail(details, "Art.-Nr.", artikel.text("SellersItemIdentification/ID"));
            detail(details, "Ihre Art.-Nr.", artikel.text("BuyersItemIdentification/ID"));
            detail(details, "EAN", artikel.text("StandardItemIdentification/ID"));
            for (XmlKnoten eigenschaft : artikel.alle("AdditionalItemProperty")) {
                detail(details, ERechnungTexte.einzeilig(eigenschaft.text("Name")), eigenschaft.text("Value"));
            }
            detail(details, "Zeitraum", zeitraum(zeile.kind("InvoicePeriod")));
            detail(details, "Bestellposition", zeile.text("OrderLineReference/LineID"));
            for (XmlKnoten nachlass : zeile.alle("AllowanceCharge")) {
                details.add(ERechnungLeser.positionsNachlass(wahr(nachlass.text("ChargeIndicator")),
                        nachlass.text("AllowanceChargeReason"), nachlass.zahl("MultiplierFactorNumeric"),
                        nachlass.zahl("Amount")));
            }
            details.addAll(ERechnungLeser.bemerkungen(zeile.alle("Note"), null));
            positionen.add(new Position(zeile.text("ID"), ERechnungTexte.bemerkung(artikel.text("Name")),
                    ERechnungTexte.bemerkung(artikel.text("Description")), details, menge.zahl(),
                    ERechnungTexte.einheit(menge.attribut("unitCode")), zeile.zahl("Price/PriceAmount"),
                    zeile.zahl("Price/BaseQuantity"), zeile.zahl("LineExtensionAmount"),
                    ERechnungTexte.glatt(artikel.zahl("ClassifiedTaxCategory/Percent"))));
        }
        return positionen;
    }

    private static List<ZuAbschlag> zuAbschlaege(XmlKnoten wurzel) {
        List<ZuAbschlag> liste = new ArrayList<>();
        for (XmlKnoten eintrag : wurzel.alle("AllowanceCharge")) {
            boolean zuschlag = wahr(eintrag.text("ChargeIndicator"));
            liste.add(new ZuAbschlag(zuschlag, ersterText(eintrag.text("AllowanceChargeReason"),
                    zuschlag ? "Zuschlag" : "Nachlass"), eintrag.zahl("Amount")));
        }
        return liste;
    }

    private static List<Steuer> steuern(XmlKnoten wurzel) {
        List<Steuer> steuern = new ArrayList<>();
        for (XmlKnoten teil : wurzel.alle("TaxTotal/TaxSubtotal")) {
            XmlKnoten kategorie = teil.kind("TaxCategory");
            steuern.add(new Steuer(kategorie.text("ID"), ERechnungTexte.glatt(kategorie.zahl("Percent")),
                    teil.zahl("TaxableAmount"), teil.zahl("TaxAmount"), kategorie.text("TaxExemptionReason")));
        }
        return steuern;
    }

    private static Zahlung zahlung(XmlKnoten wurzel, XmlKnoten verkaeufer, String waehrung) {
        XmlKnoten mittel = wurzel.kind("PaymentMeans");
        XmlKnoten konto = mittel.kind("PayeeFinancialAccount");
        XmlKnoten art = mittel.kind("PaymentMeansCode");
        List<String> bedingungen = new ArrayList<>();
        for (XmlKnoten bedingung : wurzel.alle("PaymentTerms")) {
            bedingungen.addAll(ERechnungTexte.zahlungsbedingungen(bedingung.text("Note"), waehrung));
        }
        String glaeubigerId = null;
        for (XmlKnoten kennung : verkaeufer.alle("PartyIdentification")) {
            if ("SEPA".equalsIgnoreCase(kennung.kind("ID").attribut("schemeID"))) {
                glaeubigerId = kennung.text("ID");
            }
        }
        return new Zahlung(ERechnungTexte.zahlungsart(art.text(), art.attribut("name")), bedingungen,
                konto.text("Name"), ERechnungTexte.iban(konto.text("ID")),
                konto.text("FinancialInstitutionBranch/ID"), mittel.text("PaymentID"),
                mittel.text("PaymentMandate/ID"), glaeubigerId,
                ERechnungTexte.iban(mittel.text("PaymentMandate/PayerFinancialAccount/ID")));
    }
}
