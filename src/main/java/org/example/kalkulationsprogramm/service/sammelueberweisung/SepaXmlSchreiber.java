package org.example.kalkulationsprogramm.service.sammelueberweisung;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;

import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;

/**
 * Schreibt eine {@link SepaAuftrag Sammelüberweisung} als SEPA-Datei im Format pain.001.001.09
 * (ISO 20022, von deutschen Banken seit 11/2023 angenommen): eine Zahlung ({@code PmtInf}) mit einer
 * {@code CdtTrfTxInf} je Überweisung, Entgelt geteilt ({@code SLEV}). Über StAX geschrieben, damit
 * Texte immer maskiert werden; Namen und Verwendungszweck gehen zusätzlich durch {@link SepaText}. Rein, ohne Spring; die XSD-Prüfung macht {@link SepaSchemaPruefung}.
 */
public final class SepaXmlSchreiber {

    public static final String NAMESPACE = "urn:iso:std:iso:20022:tech:xsd:pain.001.001.09";
    private static final String NICHT_ANGEGEBEN = "NOTPROVIDED";
    private static final int MAX_NAME = 70;
    private static final int MAX_ZWECK = 140;
    private static final DateTimeFormatter ZEITPUNKT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private SepaXmlSchreiber() {
    }

    public static byte[] schreibe(SepaAuftrag auftrag) {
        ByteArrayOutputStream ziel = new ByteArrayOutputStream();
        try {
            XMLStreamWriter xml = XMLOutputFactory.newFactory().createXMLStreamWriter(ziel, "UTF-8");
            xml.writeStartDocument("UTF-8", "1.0");
            xml.writeStartElement("Document");
            xml.writeDefaultNamespace(NAMESPACE);
            xml.writeStartElement("CstmrCdtTrfInitn");
            kopf(xml, auftrag);
            zahlung(xml, auftrag);
            xml.writeEndElement();
            xml.writeEndElement();
            xml.writeEndDocument();
            xml.close();
        } catch (XMLStreamException e) {
            throw new IllegalStateException("SEPA-Datei konnte nicht geschrieben werden.", e);
        }
        return ziel.toByteArray();
    }

    private static void kopf(XMLStreamWriter xml, SepaAuftrag auftrag) throws XMLStreamException {
        xml.writeStartElement("GrpHdr");
        text(xml, "MsgId", auftrag.nachrichtId());
        text(xml, "CreDtTm", ZEITPUNKT.format(auftrag.erstelltAm()));
        text(xml, "NbOfTxs", String.valueOf(auftrag.ueberweisungen().size()));
        text(xml, "CtrlSum", betrag(summe(auftrag)));
        xml.writeStartElement("InitgPty");
        text(xml, "Nm", auftrag.auftraggeberName());
        xml.writeEndElement();
        xml.writeEndElement();
    }

    private static void zahlung(XMLStreamWriter xml, SepaAuftrag auftrag) throws XMLStreamException {
        xml.writeStartElement("PmtInf");
        text(xml, "PmtInfId", auftrag.nachrichtId() + "-1");
        text(xml, "PmtMtd", "TRF");
        text(xml, "BtchBookg", "true");
        text(xml, "NbOfTxs", String.valueOf(auftrag.ueberweisungen().size()));
        text(xml, "CtrlSum", betrag(summe(auftrag)));
        xml.writeStartElement("PmtTpInf");
        xml.writeStartElement("SvcLvl");
        text(xml, "Cd", "SEPA");
        xml.writeEndElement();
        xml.writeEndElement();
        xml.writeStartElement("ReqdExctnDt");
        text(xml, "Dt", auftrag.ausfuehrungsdatum().toString());
        xml.writeEndElement();
        partei(xml, "Dbtr", auftrag.auftraggeberName());
        konto(xml, "DbtrAcct", auftrag.auftraggeberIban());
        bank(xml, "DbtrAgt", auftrag.auftraggeberBic(), true);
        text(xml, "ChrgBr", "SLEV");
        for (SepaAuftrag.Ueberweisung ueberweisung : auftrag.ueberweisungen()) {
            ueberweisung(xml, ueberweisung);
        }
        xml.writeEndElement();
    }

    private static void ueberweisung(XMLStreamWriter xml, SepaAuftrag.Ueberweisung u) throws XMLStreamException {
        xml.writeStartElement("CdtTrfTxInf");
        xml.writeStartElement("PmtId");
        text(xml, "EndToEndId", u.endeZuEndeId() == null ? NICHT_ANGEGEBEN : u.endeZuEndeId());
        xml.writeEndElement();
        xml.writeStartElement("Amt");
        xml.writeStartElement("InstdAmt");
        xml.writeAttribute("Ccy", "EUR");
        xml.writeCharacters(betrag(u.betrag()));
        xml.writeEndElement();
        xml.writeEndElement();
        bank(xml, "CdtrAgt", u.bic(), false);
        partei(xml, "Cdtr", u.empfaengerName());
        konto(xml, "CdtrAcct", u.iban());
        String zweck = SepaText.bereinige(u.verwendungszweck(), MAX_ZWECK);
        if (zweck != null) {
            xml.writeStartElement("RmtInf");
            text(xml, "Ustrd", zweck);
            xml.writeEndElement();
        }
        xml.writeEndElement();
    }

    private static void partei(XMLStreamWriter xml, String element, String name) throws XMLStreamException {
        xml.writeStartElement(element);
        String sauber = SepaText.bereinige(name, MAX_NAME);
        text(xml, "Nm", sauber == null ? NICHT_ANGEGEBEN : sauber);
        xml.writeEndElement();
    }

    private static void konto(XMLStreamWriter xml, String element, String iban) throws XMLStreamException {
        xml.writeStartElement(element);
        xml.writeStartElement("Id");
        text(xml, "IBAN", iban);
        xml.writeEndElement();
        xml.writeEndElement();
    }

    /** Bank mit BIC; ohne BIC beim Auftraggeber „NOTPROVIDED“ (Pflichtfeld), beim Empfänger weggelassen. */
    private static void bank(XMLStreamWriter xml, String element, String bic, boolean pflicht)
            throws XMLStreamException {
        if (bic == null && !pflicht) {
            return;
        }
        xml.writeStartElement(element);
        xml.writeStartElement("FinInstnId");
        if (bic != null) {
            text(xml, "BICFI", bic);
        } else {
            xml.writeStartElement("Othr");
            text(xml, "Id", NICHT_ANGEGEBEN);
            xml.writeEndElement();
        }
        xml.writeEndElement();
        xml.writeEndElement();
    }

    private static void text(XMLStreamWriter xml, String element, String wert) throws XMLStreamException {
        xml.writeStartElement(element);
        xml.writeCharacters(wert);
        xml.writeEndElement();
    }

    private static BigDecimal summe(SepaAuftrag auftrag) {
        return auftrag.ueberweisungen().stream().map(SepaAuftrag.Ueberweisung::betrag)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static String betrag(BigDecimal wert) {
        return wert.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }
}
