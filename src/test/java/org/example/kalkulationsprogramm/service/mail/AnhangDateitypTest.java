package org.example.kalkulationsprogramm.service.mail;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class AnhangDateitypTest {

    @ParameterizedTest
    @ValueSource(strings = {"application/x-pdf", "application/acrobat", "binary/octet-stream",
            "application/octet-stream", "text/html", "image/svg+xml", "application/javascript",
            "kaputt", "<script>alert(1)</script>", "'; DROP TABLE x; --"})
    @DisplayName("PDF: unbekannter, neutraler oder aktiver Client-Typ -> application/pdf")
    void pdfMitFremdemTyp(String clientTyp) {
        assertEquals("application/pdf", AnhangDateityp.fuer("Kundenzeichnung Zaun.pdf", clientTyp));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    @DisplayName("PDF ohne Client-Typ -> application/pdf")
    void pdfOhneTyp(String clientTyp) {
        assertEquals("application/pdf", AnhangDateityp.fuer("plan.pdf", clientTyp));
    }

    @ParameterizedTest
    @ValueSource(strings = {"application/pdf; name=\"a.pdf\"", " Application/PDF ", "APPLICATION/PDF;charset=binary"})
    @DisplayName("erlaubter Typ mit Parametern, Leerraum oder Großschreibung -> bereinigt übernommen")
    void bereinigtUebernommen(String clientTyp) {
        assertEquals("application/pdf", AnhangDateityp.fuer("a.pdf", clientTyp));
    }

    @Test
    @DisplayName("Endung gewinnt vor einem erlaubten, aber unpassenden Client-Typ")
    void endungZuerst() {
        assertEquals("application/pdf", AnhangDateityp.fuer("Kundenzeichnung Zaun.pdf", "image/png"));
        assertEquals("application/xml", AnhangDateityp.fuer("rechnung.xml", "text/xml"));
        assertEquals("application/zip", AnhangDateityp.fuer("fotos.zip", "application/x-zip-compressed"));
    }

    @Test
    @DisplayName("Endung ohne erlaubten Typ: bereinigter, erlaubter Client-Typ wird übernommen")
    void clientTypNurOhneTypAusEndung() {
        assertEquals("application/acad", AnhangDateityp.fuer("vorlage.dwt", "application/acad; x=1"));
        assertEquals("application/octet-stream", AnhangDateityp.fuer("vorlage.dwt", "text/html"));
    }

    @ParameterizedTest
    @CsvSource({
            "a.jpg, image/jpeg", "a.JPEG, image/jpeg", "a.png, image/png", "a.gif, image/gif",
            "a.webp, image/webp", "a.bmp, image/bmp", "a.tif, image/tiff", "a.tiff, image/tiff",
            "a.heic, image/heic", "a.heif, image/heif", "a.txt, text/plain", "a.csv, text/csv",
            "a.doc, application/msword",
            "a.docx, application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "a.xls, application/vnd.ms-excel",
            "a.xlsx, application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "a.ppt, application/vnd.ms-powerpoint",
            "a.pptx, application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "a.odt, application/vnd.oasis.opendocument.text",
            "a.ods, application/vnd.oasis.opendocument.spreadsheet",
            "a.odp, application/vnd.oasis.opendocument.presentation",
            "a.zip, application/zip", "a.rtf, application/rtf", "a.eml, message/rfc822",
            "a.msg, application/vnd.ms-outlook", "a.ics, text/calendar", "a.vcf, text/vcard",
            "a.json, application/json", "a.xml, application/xml", "a.gz, application/gzip",
            "a.7z, application/x-7z-compressed", "a.dwg, image/vnd.dwg", "a.dxf, image/vnd.dxf",
            "a.step, application/step", "a.stp, application/step", "a.igs, model/iges", "a.stl, model/stl",
            "a.obj, model/obj"
    })
    @DisplayName("ohne brauchbaren Client-Typ: Typ aus der Endung")
    void ausEndung(String name, String erwartet) {
        assertEquals(erwartet, AnhangDateityp.fuer(name, "application/octet-stream"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"a.skp", "a.3dm", "a.tcd", "a.sza", "a.dgn", "a.ifc", "a.dwt", "ohne-endung", "a."})
    @DisplayName("Endung ohne bekannten erlaubten Typ -> application/octet-stream")
    void unbekannteEndung(String name) {
        assertEquals("application/octet-stream", AnhangDateityp.fuer(name, "text/html"));
    }

    @Test
    @DisplayName("Ergebnis ist immer erlaubt oder neutral, nie ein aktiver Inhalt")
    void nieAktiverInhalt() {
        for (String name : new String[] {"a.html", "a.svg", "a.js", "a.pdf", "a.skp"}) {
            String typ = AnhangDateityp.fuer(name, "text/html");
            assertTrue(AnhangDateityp.ERLAUBTE_TYPEN.contains(typ) || typ.equals("application/octet-stream"), typ);
        }
    }
}
