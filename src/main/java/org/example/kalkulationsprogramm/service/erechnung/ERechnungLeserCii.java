package org.example.kalkulationsprogramm.service.erechnung;

import static org.example.kalkulationsprogramm.service.erechnung.ERechnungLeser.angabe;
import static org.example.kalkulationsprogramm.service.erechnung.ERechnungLeser.detail;
import static org.example.kalkulationsprogramm.service.erechnung.ERechnungLeser.ersterText;
import static org.example.kalkulationsprogramm.service.erechnung.ERechnungLeser.ortszeile;
import static org.example.kalkulationsprogramm.service.erechnung.ERechnungLeser.wahr;
import static org.example.kalkulationsprogramm.service.erechnung.ERechnungLeser.zeile;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.example.kalkulationsprogramm.service.erechnung.ERechnungInhalt.Angabe;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungInhalt.Partei;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungInhalt.Position;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungInhalt.Steuer;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungInhalt.Summen;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungInhalt.Zahlung;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungInhalt.ZuAbschlag;

/** Liest eine E-Rechnung in CII-Schreibweise ({@code CrossIndustryInvoice}, ZUGFeRD 2 / XRechnung). */
final class ERechnungLeserCii {

    private ERechnungLeserCii() {
    }

    static ERechnungInhalt lies(XmlKnoten wurzel) {
        XmlKnoten kopf = wurzel.kind("ExchangedDocument");
        XmlKnoten geschaeft = wurzel.kind("SupplyChainTradeTransaction");
        XmlKnoten vereinbarung = geschaeft.kind("ApplicableHeaderTradeAgreement");
        XmlKnoten lieferung = geschaeft.kind("ApplicableHeaderTradeDelivery");
        XmlKnoten abrechnung = geschaeft.kind("ApplicableHeaderTradeSettlement");
        String waehrung = abrechnung.text("InvoiceCurrencyCode");
        XmlKnoten kaeufer = vereinbarung.kind("BuyerTradeParty");

        List<Angabe> bezuege = new ArrayList<>();
        angabe(bezuege, "Kundennummer", kaeufer.text("ID"));
        angabe(bezuege, "Bestellnummer", vereinbarung.text("BuyerOrderReferencedDocument/IssuerAssignedID"));
        angabe(bezuege, "Auftragsnummer", vereinbarung.text("SellerOrderReferencedDocument/IssuerAssignedID"));
        angabe(bezuege, "Lieferschein", lieferung.text("DespatchAdviceReferencedDocument/IssuerAssignedID"));
        angabe(bezuege, "Vertrag", vereinbarung.text("ContractReferencedDocument/IssuerAssignedID"));
        angabe(bezuege, "Projekt", ersterText(vereinbarung.text("SpecifiedProcuringProject/Name"),
                vereinbarung.text("SpecifiedProcuringProject/ID")));
        angabe(bezuege, "Zu Rechnung", abrechnung.text("InvoiceReferencedDocument/IssuerAssignedID"));
        angabe(bezuege, "Ihr Zeichen", vereinbarung.text("BuyerReference"));

        LocalDate faellig = null;
        List<String> bedingungen = new ArrayList<>();
        String mandat = null;
        for (XmlKnoten bedingung : abrechnung.alle("SpecifiedTradePaymentTerms")) {
            faellig = faellig != null ? faellig
                    : ERechnungTexte.liesDatum(bedingung.text("DueDateDateTime/DateTimeString"));
            bedingungen.addAll(ERechnungTexte.zahlungsbedingungen(bedingung.text("Description"), waehrung));
            mandat = ersterText(mandat, bedingung.text("DirectDebitMandateID"));
        }
        // Skonto, das nur strukturiert angegeben ist (ohne #SKONTO#-Zeile), steht sonst nicht auf dem Blatt.
        for (ERechnungSkonto skonto : ERechnungSkonto.stufen(wurzel.element())) {
            if (!bedingungen.contains(skonto.alsSatz())) {
                bedingungen.add(skonto.alsSatz());
            }
        }
        XmlKnoten summen = abrechnung.kind("SpecifiedTradeSettlementHeaderMonetarySummation");
        return new ERechnungInhalt(
                ERechnungTexte.rechnungsart(kopf.text("TypeCode"), false),
                kopf.text("ID"),
                ERechnungTexte.liesDatum(kopf.text("IssueDateTime/DateTimeString")),
                faellig,
                ERechnungTexte.liesDatum(
                        lieferung.text("ActualDeliverySupplyChainEvent/OccurrenceDateTime/DateTimeString")),
                zeitraum(abrechnung.kind("BillingSpecifiedPeriod")),
                waehrung,
                partei(vereinbarung.kind("SellerTradeParty")),
                partei(kaeufer),
                lieferort(lieferung.kind("ShipToTradeParty")),
                bezuege,
                ERechnungLeser.bemerkungen(kopf.alle("IncludedNote"), "Content"),
                positionen(geschaeft),
                zuAbschlaege(abrechnung),
                new Summen(summen.zahl("LineTotalAmount"), summen.zahl("AllowanceTotalAmount"),
                        summen.zahl("ChargeTotalAmount"), summen.zahl("TaxBasisTotalAmount"),
                        summen.zahl("TaxTotalAmount"), summen.zahl("GrandTotalAmount"),
                        summen.zahl("TotalPrepaidAmount"), summen.zahl("RoundingAmount"),
                        summen.zahl("DuePayableAmount")),
                steuern(abrechnung),
                zahlung(abrechnung, bedingungen, mandat));
    }

    private static String zeitraum(XmlKnoten zeitraum) {
        return ERechnungTexte.zeitraum(ERechnungTexte.liesDatum(zeitraum.text("StartDateTime/DateTimeString")),
                ERechnungTexte.liesDatum(zeitraum.text("EndDateTime/DateTimeString")));
    }

    private static Partei partei(XmlKnoten partei) {
        String name = partei.text("Name");
        String handelsname = partei.text("SpecifiedLegalOrganization/TradingBusinessName");
        String ustId = null;
        String steuernummer = null;
        for (XmlKnoten kennung : partei.alle("SpecifiedTaxRegistration")) {
            if ("VA".equalsIgnoreCase(kennung.kind("ID").attribut("schemeID"))) {
                ustId = kennung.text("ID");
            } else {
                steuernummer = kennung.text("ID");
            }
        }
        XmlKnoten kontakt = partei.kind("DefinedTradeContact");
        return new Partei(ersterText(name, handelsname),
                handelsname != null && !handelsname.equals(name) ? handelsname : null,
                anschrift(partei.kind("PostalTradeAddress")), ustId, steuernummer,
                partei.text("SpecifiedLegalOrganization/ID"),
                ersterText(kontakt.text("PersonName"), kontakt.text("DepartmentName")),
                kontakt.text("TelephoneUniversalCommunication/CompleteNumber"),
                kontakt.text("EmailURIUniversalCommunication/URIID"));
    }

    private static List<String> anschrift(XmlKnoten adresse) {
        List<String> zeilen = new ArrayList<>();
        zeile(zeilen, adresse.text("LineOne"));
        zeile(zeilen, adresse.text("LineTwo"));
        zeile(zeilen, adresse.text("LineThree"));
        ortszeile(zeilen, adresse.text("PostcodeCode"), adresse.text("CityName"), adresse.text("CountryID"));
        return zeilen;
    }

    private static Partei lieferort(XmlKnoten empfaenger) {
        List<String> anschrift = anschrift(empfaenger.kind("PostalTradeAddress"));
        String name = empfaenger.text("Name");
        if (anschrift.isEmpty() && name == null) {
            return null;
        }
        return new Partei(name, null, anschrift, null, null, null, null, null, null);
    }

    private static List<Position> positionen(XmlKnoten geschaeft) {
        List<Position> positionen = new ArrayList<>();
        for (XmlKnoten zeile : geschaeft.alle("IncludedSupplyChainTradeLineItem")) {
            XmlKnoten artikel = zeile.kind("SpecifiedTradeProduct");
            XmlKnoten preis = zeile.kind("SpecifiedLineTradeAgreement/NetPriceProductTradePrice");
            XmlKnoten menge = zeile.kind("SpecifiedLineTradeDelivery/BilledQuantity");
            XmlKnoten abrechnung = zeile.kind("SpecifiedLineTradeSettlement");
            List<String> details = new ArrayList<>();
            detail(details, "Art.-Nr.", artikel.text("SellerAssignedID"));
            detail(details, "Ihre Art.-Nr.", artikel.text("BuyerAssignedID"));
            detail(details, "EAN", artikel.text("GlobalID"));
            for (XmlKnoten eigenschaft : artikel.alle("ApplicableProductCharacteristic")) {
                detail(details, ERechnungTexte.einzeilig(eigenschaft.text("Description")),
                        eigenschaft.text("Value"));
            }
            detail(details, "Zeitraum", zeitraum(abrechnung.kind("BillingSpecifiedPeriod")));
            detail(details, "Bestellposition",
                    zeile.text("SpecifiedLineTradeAgreement/BuyerOrderReferencedDocument/LineID"));
            for (XmlKnoten nachlass : abrechnung.alle("SpecifiedTradeAllowanceCharge")) {
                details.add(ERechnungLeser.positionsNachlass(wahr(nachlass.text("ChargeIndicator/Indicator")),
                        nachlass.text("Reason"), nachlass.zahl("CalculationPercent"),
                        nachlass.zahl("ActualAmount")));
            }
            details.addAll(ERechnungLeser.bemerkungen(
                    zeile.alle("AssociatedDocumentLineDocument/IncludedNote"), "Content"));
            positionen.add(new Position(zeile.text("AssociatedDocumentLineDocument/LineID"),
                    ERechnungTexte.bemerkung(artikel.text("Name")),
                    ERechnungTexte.bemerkung(artikel.text("Description")), details, menge.zahl(),
                    ERechnungTexte.einheit(menge.attribut("unitCode")), preis.zahl("ChargeAmount"),
                    preis.zahl("BasisQuantity"),
                    abrechnung.zahl("SpecifiedTradeSettlementLineMonetarySummation/LineTotalAmount"),
                    ERechnungTexte.glatt(abrechnung.zahl("ApplicableTradeTax/RateApplicablePercent"))));
        }
        return positionen;
    }

    private static List<ZuAbschlag> zuAbschlaege(XmlKnoten abrechnung) {
        List<ZuAbschlag> liste = new ArrayList<>();
        for (XmlKnoten eintrag : abrechnung.alle("SpecifiedTradeAllowanceCharge")) {
            boolean zuschlag = wahr(eintrag.text("ChargeIndicator/Indicator"));
            liste.add(new ZuAbschlag(zuschlag, ersterText(eintrag.text("Reason"), zuschlag ? "Zuschlag" : "Nachlass"),
                    eintrag.zahl("ActualAmount")));
        }
        return liste;
    }

    private static List<Steuer> steuern(XmlKnoten abrechnung) {
        List<Steuer> steuern = new ArrayList<>();
        for (XmlKnoten steuer : abrechnung.alle("ApplicableTradeTax")) {
            steuern.add(new Steuer(steuer.text("CategoryCode"),
                    ERechnungTexte.glatt(steuer.zahl("RateApplicablePercent")), steuer.zahl("BasisAmount"),
                    steuer.zahl("CalculatedAmount"), steuer.text("ExemptionReason")));
        }
        return steuern;
    }

    private static Zahlung zahlung(XmlKnoten abrechnung, List<String> bedingungen, String mandat) {
        XmlKnoten mittel = abrechnung.kind("SpecifiedTradeSettlementPaymentMeans");
        XmlKnoten konto = mittel.kind("PayeePartyCreditorFinancialAccount");
        return new Zahlung(ERechnungTexte.zahlungsart(mittel.text("TypeCode"), mittel.text("Information")),
                bedingungen, konto.text("AccountName"),
                ERechnungTexte.iban(ersterText(konto.text("IBANID"), konto.text("ProprietaryID"))),
                mittel.text("PayeeSpecifiedCreditorFinancialInstitution/BICID"),
                abrechnung.text("PaymentReference"), mandat, abrechnung.text("CreditorReferenceID"),
                ERechnungTexte.iban(mittel.text("PayerPartyDebtorFinancialAccount/IBANID")));
    }
}
