package org.example.kalkulationsprogramm.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class EingebetteteBilderEntfernenTest {

    @Test
    @DisplayName("null und leeres HTML bleiben unverändert")
    void nullUndLeer() {
        assertThat(EingebetteteBilderEntfernen.entferne(null)).isNull();
        assertThat(EingebetteteBilderEntfernen.entferne("")).isEmpty();
        assertThat(EingebetteteBilderEntfernen.entferne("   ")).isEqualTo("   ");
    }

    @Test
    @DisplayName("HTML ohne cid:-Bilder kommt unverändert (dieselbe Zeichenkette) zurück")
    void ohneCidBilderUnveraendert() {
        String html = "<html><head><style>p{color:red}</style></head><body>"
                + "<p>Hallo Max Mustermann</p><img src=\"https://example.com/a.png\">"
                + "<img src=\"data:image/png;base64,AAAA\"><img alt=\"ohne Quelle\"></body></html>";
        assertThat(EingebetteteBilderEntfernen.entferne(html)).isSameAs(html);
    }

    @Test
    @DisplayName("cid:-Bilder verschwinden, Text, externe und data:-Bilder bleiben")
    void entferntNurCidBilder() {
        String html = "<p>Hallo <img src=\"cid:foto1@web.de\"> Max</p>"
                + "<img src=\"https://example.com/logo.png\">"
                + "<img src=\"data:image/png;base64,AAAA\">";

        String ergebnis = EingebetteteBilderEntfernen.entferne(html);

        assertThat(ergebnis).doesNotContain("cid:").doesNotContain("foto1");
        assertThat(ergebnis).contains("<p>Hallo  Max</p>");
        assertThat(ergebnis).contains("https://example.com/logo.png");
        assertThat(ergebnis).contains("data:image/png;base64,AAAA");
    }

    @Test
    @DisplayName("Groß-/Kleinschreibung und Leerraum vor cid: sind egal")
    void grossKleinUndLeerraum() {
        String html = "<div><img src=\"CID:a\"><img src=\"  cid:b\"><img src=\"Cid:c\"><span>Text</span></div>";

        String ergebnis = EingebetteteBilderEntfernen.entferne(html);

        assertThat(ergebnis.toLowerCase()).doesNotContain("<img");
        assertThat(ergebnis).contains("<span>Text</span>");
    }

    @Test
    @DisplayName("Styles im Kopf bleiben erhalten, wenn ein Bild entfernt wird")
    void kopfBleibtErhalten() {
        String html = "<html><head><style>p{color:red}</style></head>"
                + "<body><p>Hallo</p><img src=\"cid:x\"></body></html>";

        String ergebnis = EingebetteteBilderEntfernen.entferne(html);

        assertThat(ergebnis).contains("<style>p{color:red}</style>");
        assertThat(ergebnis).contains("<p>Hallo</p>");
        assertThat(ergebnis).doesNotContain("cid:");
    }

    @Test
    @DisplayName("Nur cid:-Bilder ergibt leeren Text (damit der Klartext-Rückfall greifen kann)")
    void nurBilderErgibtLeer() {
        assertThat(EingebetteteBilderEntfernen.entferne("<img src=\"cid:a\"><img src=\"cid:b\">")).isBlank();
    }

    @Test
    @DisplayName("Schadcode im übrigen HTML wird nicht neu eingeführt, nur durchgereicht")
    void xssStringWirdNichtVeraendertAusserBild() {
        String html = "<p>&lt;script&gt;alert(1)&lt;/script&gt;</p><img src=\"cid:a\">";

        String ergebnis = EingebetteteBilderEntfernen.entferne(html);

        assertThat(ergebnis).contains("&lt;script&gt;").doesNotContain("<script>");
    }
}
