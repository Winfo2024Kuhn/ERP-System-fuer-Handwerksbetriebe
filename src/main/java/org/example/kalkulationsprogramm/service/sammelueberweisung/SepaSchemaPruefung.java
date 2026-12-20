package org.example.kalkulationsprogramm.service.sammelueberweisung;

import java.io.IOException;
import java.net.URL;

import javax.xml.XMLConstants;
import javax.xml.transform.dom.DOMSource;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;
import javax.xml.validation.Validator;

import org.example.kalkulationsprogramm.util.SicheresXml;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.xml.sax.SAXException;

/**
 * Prüft eine erzeugte SEPA-Datei gegen die offizielle XSD pain.001.001.09 (ISO 20022, liegt unter
 * {@code resources/sepa/}), bevor sie herausgegeben wird. XXE-sicher: weder Schema noch Datei dürfen
 * externe DTDs oder Schemata nachladen, DOCTYPE ist verboten.
 */
@Component
public class SepaSchemaPruefung {

    static final String XSD = "sepa/pain.001.001.09.xsd";

    private final Schema schema;

    public SepaSchemaPruefung() {
        try {
            SchemaFactory fabrik = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);
            fabrik.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            fabrik.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            fabrik.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            URL quelle = SepaSchemaPruefung.class.getClassLoader().getResource(XSD);
            if (quelle == null) {
                throw new IllegalStateException("SEPA-Schema fehlt: " + XSD);
            }
            this.schema = fabrik.newSchema(quelle);
        } catch (SAXException e) {
            throw new IllegalStateException("SEPA-Schema nicht lesbar.", e);
        }
    }

    /** @throws IllegalStateException wenn die Datei nicht dem Schema entspricht */
    public void pruefe(byte[] xml) {
        try {
            // Erst XXE-sicher parsen (DOCTYPE verboten), dann den Baum prüfen.
            Document dokument = SicheresXml.parse(xml);
            Validator pruefer = schema.newValidator();
            pruefer.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            pruefer.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            pruefer.validate(new DOMSource(dokument));
        } catch (SAXException | IOException | IllegalArgumentException e) {
            throw new IllegalStateException("Die SEPA-Datei entspricht nicht dem Schema pain.001.001.09.", e);
        }
    }
}
