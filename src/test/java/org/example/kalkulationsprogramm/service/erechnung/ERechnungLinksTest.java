package org.example.kalkulationsprogramm.service.erechnung;

import static org.assertj.core.api.Assertions.assertThat;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ERechnungLinksTest {

    private static LieferantDokument dokument(String xmlName) {
        Lieferanten lieferant = new Lieferanten();
        lieferant.setId(7L);
        LieferantDokument dokument = new LieferantDokument();
        dokument.setId(42L);
        dokument.setLieferant(lieferant);
        dokument.setOriginalXmlDateiname(xmlName);
        return dokument;
    }

    @Test
    @DisplayName("Mit Original-XML: Adresse des Download-Endpunkts")
    void urlMitXml() {
        assertThat(ERechnungLinks.originalXmlUrl(dokument("uuid_x.xml")))
                .isEqualTo("/api/lieferanten/7/dokumente/42/original-xml");
    }

    @Test
    @DisplayName("Ohne XML, ohne Lieferant, ohne Dokument: keine Adresse")
    void urlOhneXml() {
        assertThat(ERechnungLinks.originalXmlUrl(dokument(null))).isNull();
        assertThat(ERechnungLinks.originalXmlUrl(dokument(" "))).isNull();
        assertThat(ERechnungLinks.originalXmlUrl(null)).isNull();
        LieferantDokument ohneLieferant = dokument("uuid_x.xml");
        ohneLieferant.setLieferant(null);
        assertThat(ERechnungLinks.originalXmlUrl(ohneLieferant)).isNull();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "0b6f2c1e-1111-2222-3333-444455556666_XRechnung Müller.xml | XRechnung Müller.xml",
            "0B6F2C1E-1111-2222-3333-444455556666_rechnung.XML | rechnung.XML",
            "ohne-uuid.xml | ohne-uuid.xml",
            "0b6f2c1e-1111-2222-3333-444455556666_ohne-endung | ohne-endung.xml",
            "../../etc/passwd | passwd.xml",
            "0b6f2c1e-1111-2222-3333-444455556666_a\"b<c>.xml | a_b_c_.xml" })
    @DisplayName("Dateiname für den Download: ohne UUID-Vorsatz, bereinigt, immer .xml")
    void dateiname(String gespeichert, String erwartet) {
        assertThat(ERechnungLinks.originalXmlDateiname(dokument(gespeichert))).isEqualTo(erwartet);
    }

    @Test
    @DisplayName("Dateiname: bleibt nichts Brauchbares, gilt der Ersatzname")
    void dateinameErsatz() {
        assertThat(ERechnungLinks.originalXmlDateiname(dokument("0b6f2c1e-1111-2222-3333-444455556666_")))
                .isEqualTo("e-rechnung.xml");
        assertThat(ERechnungLinks.originalXmlDateiname(dokument(null))).isEqualTo("e-rechnung.xml");
    }
}
