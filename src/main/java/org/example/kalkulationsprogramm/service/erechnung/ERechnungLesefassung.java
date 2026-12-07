package org.example.kalkulationsprogramm.service.erechnung;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.example.kalkulationsprogramm.util.SicheresXml;
import org.springframework.stereotype.Component;

/**
 * Macht aus einer reinen XML-E-Rechnung (XRechnung/ZUGFeRD-XML in CII- oder UBL-Schreibweise) ein
 * lesbares PDF – die „Lesefassung“ zum Ansehen und Drucken. Maßgeblich bleibt die XML; deshalb
 * steht auf jeder Seite der Vermerk {@link #VERMERK}.
 *
 * <p>Ablauf: {@link SicheresXml} liest die Datei, {@link ERechnungLeser} holt die Angaben heraus,
 * {@link ERechnungLesefassungLayout} zeichnet daraus ein kompaktes A4-Blatt (eigenes Layout mit
 * OpenPDF, ohne Netzwerk und ohne Zwischendateien). Gerechnet oder ergänzt wird nichts: Es steht
 * nur da, was in der XML steht.
 *
 * <p><b>Sicherheit:</b> {@link SicheresXml} verbietet DOCTYPE und externe Entities – weder XXE
 * noch „Billion Laughs“ sind möglich. Dateien über {@value #MAX_BYTES} Bytes werden abgelehnt.
 * Fehler nennen nur den {@link Grund}, nie Inhalte der Rechnung.
 */
@Component
public class ERechnungLesefassung {

    /** Steht auf jeder Seite der Lesefassung. */
    public static final String VERMERK = "Lesefassung, erzeugt aus der E-Rechnung. Maßgeblich ist die XML-Datei.";

    /** Größte XML-Datei, die umgewandelt wird (10 MB). */
    public static final long MAX_BYTES = 10L * 1024 * 1024;

    /** Warum aus der Datei keine Lesefassung wurde. */
    public enum Grund {
        /** Größer als {@link #MAX_BYTES}. */
        ZU_GROSS,
        /** Kein lesbares XML, DOCTYPE/ENTITY enthalten oder keine E-Rechnung (CII/UBL). */
        KEINE_E_RECHNUNG
    }

    /** Die Umwandlung ist gescheitert; die Meldung nennt nur den Grund (keine Rechnungsinhalte). */
    public static class NichtUmwandelbar extends Exception {
        private final transient Grund grund;

        NichtUmwandelbar(Grund grund, String fehlerart) {
            super("Lesefassung nicht möglich: " + grund + (fehlerart == null ? "" : " (" + fehlerart + ")"));
            this.grund = grund;
        }

        public Grund grund() {
            return grund;
        }
    }

    /** Lesefassung der XML-Datei; die Datei selbst bleibt unverändert. */
    public byte[] erzeuge(Path xmlDatei) throws NichtUmwandelbar {
        byte[] xml;
        try {
            if (xmlDatei == null || !Files.isRegularFile(xmlDatei)) {
                throw new NichtUmwandelbar(Grund.KEINE_E_RECHNUNG, "Datei fehlt");
            }
            if (Files.size(xmlDatei) > MAX_BYTES) {
                throw new NichtUmwandelbar(Grund.ZU_GROSS, null);
            }
            xml = Files.readAllBytes(xmlDatei);
        } catch (IOException e) {
            throw new NichtUmwandelbar(Grund.KEINE_E_RECHNUNG, e.getClass().getSimpleName());
        }
        return erzeuge(xml);
    }

    /** Lesefassung aus dem Inhalt einer XML-Datei. */
    public byte[] erzeuge(byte[] xml) throws NichtUmwandelbar {
        if (xml == null || xml.length == 0) {
            throw new NichtUmwandelbar(Grund.KEINE_E_RECHNUNG, "leer");
        }
        if (xml.length > MAX_BYTES) {
            throw new NichtUmwandelbar(Grund.ZU_GROSS, null);
        }
        org.w3c.dom.Document dokument;
        try {
            dokument = SicheresXml.parse(xml);
        } catch (SicheresXml.NichtLesbar e) {
            throw new NichtUmwandelbar(Grund.KEINE_E_RECHNUNG, "kein sicheres XML");
        }
        ERechnungInhalt inhalt;
        try {
            inhalt = ERechnungLeser.lies(dokument.getDocumentElement());
        } catch (RuntimeException e) {
            throw new NichtUmwandelbar(Grund.KEINE_E_RECHNUNG, e.getClass().getSimpleName());
        }
        if (inhalt == null) {
            throw new NichtUmwandelbar(Grund.KEINE_E_RECHNUNG, "kein Rechnungs-Wurzelelement");
        }
        if (inhalt.nummer() == null && inhalt.positionen().isEmpty() && inhalt.summen().brutto() == null) {
            throw new NichtUmwandelbar(Grund.KEINE_E_RECHNUNG, "ohne Rechnungsinhalt");
        }
        try {
            return ERechnungLesefassungLayout.zeichne(inhalt, VERMERK);
        } catch (RuntimeException e) {
            throw new NichtUmwandelbar(Grund.KEINE_E_RECHNUNG, e.getClass().getSimpleName());
        }
    }
}
