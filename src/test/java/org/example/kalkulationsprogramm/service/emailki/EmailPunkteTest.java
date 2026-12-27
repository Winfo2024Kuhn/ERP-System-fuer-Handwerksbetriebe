package org.example.kalkulationsprogramm.service.emailki;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class EmailPunkteTest {

    @Test
    @DisplayName("„Mo.“ beendet den Satz nur, wenn danach wirklich ein neuer kommt")
    void wochentagMitPunkt() {
        assertThat(EmailPunkte.saetze("Wir kommen Mo. um 8 Uhr. Strom bitte.")).containsExactly("Wir kommen Mo. um 8 Uhr.", "Strom bitte.");
        assertThat(EmailPunkte.saetze("Wir kommen Do. Bitte Strom bereitstellen.")).hasSize(2);
        assertThat(EmailPunkte.saetze("Mo. Aufmaß, Di. Montage.")).hasSize(1);
        assertThat(EmailPunkte.saetze("Wir kommen Do. Nachmittag vorbei.")).hasSize(1);
    }

    @Test
    @DisplayName("Sätze und Listeneinträge werden Punkte; Anrede, Gruß und Name nicht, ein PS schon")
    void zerlegt() {
        assertThat(EmailPunkte.ausHtml("<p>Hallo Herr Mustermann,</p><p>wir kommen Dienstag um 8 Uhr. Bitte Schlüssel hinlegen!</p>"
                + "<ul><li><b>Geländer</b> 12 m</li><li>Handlauf</li></ul><p>[[FEST_ab_1]]</p><p>Viele Grüße<br>Max<br>PS: Hund anleinen</p>",
                "[[FEST_ab_1]]"::equals))
                .containsExactly("wir kommen Dienstag um 8 Uhr.", "Bitte Schlüssel hinlegen!", "Geländer 12 m", "Handlauf", "PS: Hund anleinen");
    }

    @Test
    @DisplayName("Datum, Abkürzung und Dezimalpunkt trennen keinen Satz")
    void keinFalscherSchnitt() {
        assertThat(EmailPunkte.ausHtml("<p>Wir kommen am 5. Januar, z. B. ca. 9 Uhr. Kosten: 1.200 Euro inkl. MwSt. bei Nr. 5.</p>", t -> false))
                .containsExactly("Wir kommen am 5. Januar, z. B. ca. 9 Uhr.", "Kosten: 1.200 Euro inkl. MwSt. bei Nr. 5.");
    }

    @Test
    @DisplayName("Stichworte zerfallen auch an Kommas, aber nicht in Zahlen")
    void stichworte() {
        assertThat(EmailPunkte.ausStichworten("<p>Dienstag 8 Uhr, Schlüssel beim Nachbarn; kostet 1,5 Stunden</p>"))
                .containsExactly("Dienstag 8 Uhr", "Schlüssel beim Nachbarn", "kostet 1,5 Stunden");
    }

    @Test
    @DisplayName("Sehr viele Sätze werden zusammengefasst, keiner geht verloren")
    void vieleSaetze() {
        String html = IntStream.rangeClosed(1, 500).mapToObj(i -> "<p>Satz " + i + " hat Inhalt.</p>").collect(Collectors.joining());
        var punkte = EmailPunkte.ausHtml(html, t -> false);
        assertThat(punkte).hasSizeLessThanOrEqualTo(EmailPunkte.MAX_PUNKTE);
        assertThat(String.join(" ", punkte)).contains("Satz 1 hat", "Satz 251 hat", "Satz 500 hat");
    }

    @Test
    @DisplayName("Leeres bleibt leer")
    void leer() {
        assertThat(EmailPunkte.ausHtml("", t -> false)).isEmpty();
        assertThat(EmailPunkte.ausHtml("<p>Hallo Max,</p><p>...</p>", t -> false)).isEmpty();
    }
}
