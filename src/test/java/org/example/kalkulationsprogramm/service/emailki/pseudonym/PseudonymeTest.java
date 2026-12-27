package org.example.kalkulationsprogramm.service.emailki.pseudonym;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

/** Alle „echten“ Werte hier sind erfunden. */
class PseudonymeTest {

    private static Pseudonyme fuer(Angabensammler bekannt, String... texte) {
        return Pseudonyme.fuer(bekannt, List.of(texte), List.of());
    }

    private static Angabensammler kunde() {
        Angabensammler s = new Angabensammler();
        s.person("Karl", "Testkunde");
        s.strasse("Fantasieweg 7");
        s.ort("98765", "Erfundingen");
        s.nummer("K-4711");
        s.telefon("0999 1234567");
        s.mail("karl.testkunde@testkunde.example");
        s.firma("Testkunde Stahlbau GmbH");
        s.bauvorhaben("Balkon Haus Testkunde");
        return s;
    }

    private static final String TEXT = "Hallo Herr Testkunde, Karl kommt am 05.01.2027 um 8:30 Uhr in den Fantasieweg 7, 98765 Erfundingen. "
            + "Balkon Haus Testkunde für Testkunde Stahlbau GmbH, Kunde K-4711, 1.234,56 € für 12,5 m. "
            + "Tel. 0999 1234567 oder karl.testkunde@testkunde.example.";

    @Test
    @DisplayName("Bekannte Werte gehen als lesbare Beispielwerte hinaus und kommen zeichengenau zurück")
    void hinUndZurueck() {
        Pseudonyme p = fuer(kunde(), TEXT);
        String maskiert = p.maskiere(TEXT);
        assertThat(maskiert).doesNotContain("Testkunde", "Karl", "Fantasieweg", "98765", "Erfundingen", "4711", "1234567", "testkunde")
                .contains("Hallo Herr Mustermann, Max kommt am 05.01.2027 um 8:30 Uhr in den Musterstraße 1, 12345 Musterstadt.")
                .contains("Musterfirma GmbH", "1.234,56 € für 12,5 m", "max.mustermann@example.org");
        assertThat(p.echt(maskiert)).isEqualTo(TEXT);
    }

    @Test
    @DisplayName("Beugung bleibt in beide Richtungen erhalten")
    void beugung() {
        Pseudonyme p = fuer(kunde(), "Testkundes Balkon");
        assertThat(p.maskiere("Testkundes Balkon")).isEqualTo("Mustermanns Balkon");
        assertThat(p.echt("Mustermanns Balkon, Herrn Mustermann")).isEqualTo("Testkundes Balkon, Herrn Testkunde");
    }

    @Test
    @DisplayName("Namen auf s bekommen beim Zurücksetzen einen Apostroph statt eines zweiten s")
    void beugungAufS() {
        Angabensammler s = new Angabensammler();
        s.person("", "Testhaus");
        Pseudonyme p = fuer(s, "Testhaus’ Tor");
        assertThat(p.maskiere("Testhaus’ Tor")).isEqualTo("Mustermanns Tor");
        assertThat(p.echt("Mustermanns Tor")).isEqualTo("Testhaus’ Tor");
    }

    @Test
    @DisplayName("Nur ganze Wörter; Groß/Klein, ß/ss und Umlaute werden trotzdem getroffen")
    void wortgrenzen() {
        Angabensammler s = new Angabensammler();
        s.person("", "Großmüller");
        Pseudonyme p = fuer(s, "Herr grossmueller GROSSMÜLLER Großmüllerei");
        assertThat(p.maskiere("Herr grossmueller GROSSMÜLLER Großmüllerei")).isEqualTo("Herr Mustermann Mustermann Großmüllerei");
    }

    @Test
    @DisplayName("Mehrere Personen bekommen verschiedene Namen; steht ein Beispielwert im echten Text, wird ein anderer gewählt")
    void eindeutig() {
        Angabensammler s = new Angabensammler();
        s.person("Max", "Mustermann");
        s.person("Petra", "Testmeier");
        String text = "Max Mustermann und Petra Testmeier, Musterstraße 1 in 12345 Musterstadt";
        Pseudonyme p = fuer(s, text);
        String maskiert = p.maskiere(text);
        assertThat(maskiert).doesNotContain("Mustermann", "Testmeier", "Max", "Petra", "Musterstraße 1", "Musterstadt");
        assertThat(p.echt(maskiert)).isEqualTo(text);
    }

    @Test
    @DisplayName("Keine Kettenersetzung: ein Beispielwert wird nicht noch einmal ersetzt")
    void keineKette() {
        Angabensammler s = new Angabensammler();
        s.person("Anna", "Mustermann");
        s.person("Max", "Beispielmann");
        String text = "Anna Mustermann trifft Max Beispielmann.";
        Pseudonyme p = fuer(s, text);
        assertThat(p.echt(p.maskiere(text))).isEqualTo(text);
    }

    @Test
    @DisplayName("Alltagswörter werden nur im Namen ersetzt, sehr kurze Teile nie")
    void alltagswoerter() {
        Angabensammler s = new Angabensammler();
        s.person("Bo", "Klein");
        String text = "Das klein geratene Tor. Klein ist auch der Zaun. Gruß an Frau Klein.";
        assertThat(fuer(s, text).maskiere(text))
                .isEqualTo("Das klein geratene Tor. Klein ist auch der Zaun. Gruß an Frau Mustermann.");
    }

    @Test
    @DisplayName("Muster ohne Stammdaten: Mail, Telefon, IBAN, USt-IdNr, Belegnummer, Herr/Frau, Straße, PLZ und Ort, Links")
    void muster() {
        String text = "Frau Dr. Testhuber, Testallee 12a, 98765 Bad Erfundingen, info@testhuber.example, +49 999 7654321, "
                + "DE02 1203 0000 0000 2020 51, USt-IdNr. DE987654321, Rechnung RE-2026-0815, Auftragsnummer: 2026/10/00077, "
                + "https://testhuber.example/a?token=geheim";
        Pseudonyme p = fuer(new Angabensammler(), text);
        String maskiert = p.maskiere(text);
        assertThat(maskiert).doesNotContain("Testhuber", "Testallee", "98765", "Erfundingen", "testhuber", "7654321", "2020", "987654321",
                "0815", "00077", "geheim").startsWith("Frau Dr. Mustermann, Musterstraße 1, 12345 Musterstadt");
        assertThat(p.echt(maskiert)).isEqualTo(text);
    }

    @Test
    @DisplayName("Namen aus Kopfzeilen, Anrede und Unterschrift des Verlaufs")
    void verlauf() {
        String text = "Am 01.12.2026, 09:30 Uhr schrieb Silvia Testhuber an info@beispielbetrieb.example:\nHallo Torsten,\nwann passt es?\n"
                + "Liebe Grüße\nSilvia\n\nVon: \"Probst, Jana\" <jana@probst.example>\nMit freundlichen Grüßen\nJana Probst";
        Pseudonyme p = fuer(new Angabensammler(), text);
        String maskiert = p.maskiere(text);
        assertThat(maskiert).doesNotContain("Silvia", "Testhuber", "Torsten", "Jana", "Probst").contains("01.12.2026, 09:30 Uhr", "wann passt es?");
        assertThat(p.echt(maskiert)).isEqualTo(text);
    }

    @ParameterizedTest
    @ValueSource(strings = {"am 05.01.2027 um 08:00 Uhr", "12,5 x 100 cm", "1.234,56 € netto", "30x30x3 mm S235JR", "Termin: 5.1. bis 7.1.",
            "Hallo zusammen,", "Guten Tag,", "EN 1090-2", "Sehr geehrte Damen und Herren,", "DN 50, Ø 42,4 mm"})
    @DisplayName("Termine, Maße, Preise und Normen bleiben stehen")
    void bleibt(String text) {
        assertThat(fuer(new Angabensammler(), text).maskiere(text)).isEqualTo(text);
    }

    @Test
    @DisplayName("HTML: nur Text und Linkadressen ändern sich; Sonderzeichen im Wert werden nie zu HTML")
    void html() {
        Angabensammler s = new Angabensammler();
        s.firma("Test & <b>Söhne</b> GmbH");
        Document doc = Jsoup.parseBodyFragment("<p>An Test &amp; &lt;b&gt;Söhne&lt;/b&gt; GmbH <a href=\"https://firma.example/annahme/abc\">hier</a> "
                + "<a href=\"mailto:chef@firma.example\">Mail</a></p>");
        String vorher = doc.body().html();
        Pseudonyme p = Pseudonyme.fuer(s, List.of(doc.body().text()), List.of("https://firma.example/annahme/abc", "mailto:chef@firma.example"));
        p.maskiere(doc.body());
        assertThat(doc.body().html()).doesNotContain("Söhne", "annahme", "firma.example").contains("Musterfirma GmbH");
        assertThat(doc.select("a").eachAttr("href")).allMatch(h -> h.contains("example.org"));
        p.echt(doc.body());
        assertThat(doc.body().html()).isEqualTo(vorher);
    }

    @Test
    @DisplayName("Erfundene Beispielwerte der KI fallen auf, zugeordnete und selbst geschriebene nicht")
    void erfundeneBeispielwerte() {
        Pseudonyme p = fuer(kunde(), "Karl Testkunde kommt zur Musterstraße");
        assertThat(p.hatFremdeBeispielwerte("Max Mustermann kommt zur Musterstraße")).isFalse();
        assertThat(p.hatFremdeBeispielwerte("Max Mustermann wohnt in Musterstadt")).isTrue();
        assertThat(p.hatFremdeBeispielwerte("Herr Beispielmann kommt")).isTrue();
        assertThat(p.hatFremdeBeispielwerte("Mail an x@example.org")).isTrue();
        assertThat(p.hatFremdeBeispielwerte("in 12345 Berlin")).isTrue();
        assertThat(p.hatFremdeBeispielwerte("Die Musterfläche passt")).isFalse();
    }

    @Test
    @DisplayName("Verschwindet eine Person oder Nummer aus dem Text, fällt das auf; Vor- oder Nachname reicht")
    void verlorene() {
        Pseudonyme p = fuer(kunde(), TEXT);
        String punkt = p.maskiere("Karl Testkunde kommt");
        assertThat(p.fehlt(punkt, "Herr Mustermann kommt")).isFalse();
        assertThat(p.fehlt(punkt, "Er kommt")).isTrue();
        assertThat(p.fehlt("Er kommt", "Er kommt")).isFalse();
    }

    @Test
    @DisplayName("Telefonnummern werden auch anders gegliedert zurückgesetzt")
    void telefonAndersGegliedert() {
        Pseudonyme p = fuer(kunde(), TEXT);
        String beispiel = p.maskiere("0999 1234567");
        assertThat(p.echt(beispiel.replace(" ", "/"))).isEqualTo("0999 1234567");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Hallo, treffen wir uns Dienstag? Viele Grüße Silvia", "Passt.\nLG Silvia", "Passt.\nViele Grüße, Silvia Testhuber",
            "Passt.\nMfG\nSilvia Testhuber\nTesthuber GmbH", "Hallo Silvia wann passt es?", "Passt. Liebe Silvia, bis dann", "hallo silvia, passt",
            "Sehr geehrte Silvia Testhuber, passt", "Ja, Silvia, treffen wir uns", "> > Gruß Silvia", "hallo frau silvia anbei der plan", "Servus Silvia!"})
    @DisplayName("Namen, die nur in der Mail stehen: Unterschrift, Anrede, häufiger Vorname mitten im Satz")
    void namenAusDerMail(String text) {
        Pseudonyme p = fuer(new Angabensammler(), text);
        String maskiert = p.maskiere(text);
        assertThat(maskiert).doesNotContainIgnoringCase("silvia").doesNotContain("Testhuber");
        assertThat(p.echt(maskiert)).isEqualToIgnoringCase(text);
    }

    @Test
    @DisplayName("Ein Fund gilt für alle Texte der Anfrage")
    void fundGiltUeberall() {
        Pseudonyme p = fuer(new Angabensammler(), "Bitte Xaveria nochmal anrufen", "Passt.\nLG Xaveria");
        assertThat(p.maskiere("Bitte Xaveria nochmal anrufen")).doesNotContain("Xaveria");
    }

    @Test
    @DisplayName("Teile der Mailadresse gelten nur als Name, wenn sie großgeschrieben im Text stehen")
    void nameAusMailadresse() {
        Angabensammler s = new Angabensammler();
        s.mail("xaveria.testhuber@example.org");
        s.mail("info.kontakt@example.org");
        String text = "Bitte mit Xaveria klären. Der Kontakt steht. Ein testhuber ist klein geschrieben.";
        assertThat(fuer(s, text).maskiere(text)).doesNotContain("Xaveria").contains("Der Kontakt steht", "Ein testhuber ist");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Passt.\nViele Grüße aus Berlin", "Rechnung folgt. Geländer ist fertig. Material kommt.", "Hallo Team,\nalles klar",
            "Hallo alle, Termin steht", "Liebe Grüße", "Sehr geehrte Damen und Herren, Angebot anbei", "Guten Morgen", "Hallo wir kommen später",
            "Viele Grüße an alle", "Zum Beispiel das Tor"})
    @DisplayName("Gewöhnliche Substantive und Grüße bleiben unberührt")
    void substantiveBleiben(String text) {
        assertThat(fuer(new Angabensammler(), text).maskiere(text)).isEqualTo(text);
    }

    @Test
    @DisplayName("Beispiel-Vorname passt zu Herr oder Frau; ohne Hinweis oder bei beidem ist er neutral")
    void geschlecht() {
        Angabensammler s = new Angabensammler();
        s.person("Karl", "Testkunde");
        assertThat(fuer(s, "Herr Testkunde, Karl").maskiere("Karl")).isEqualTo("Max");
        assertThat(fuer(s, "Frau Karl Testkunde").maskiere("Karl")).isEqualTo("Erika");
        assertThat(fuer(s, "Karl Testkunde").maskiere("Karl")).isEqualTo("Kim");
        assertThat(fuer(s, "Herr Testkunde und Frau Testkunde, Karl").maskiere("Karl")).isEqualTo("Kim");
    }

    /** Maskiert {@code html} wie der Dienst; der Rücktausch muss denselben Text ergeben. */
    private static String maskiertesHtml(Angabensammler bekannt, String html) {
        Document doc = Jsoup.parseBodyFragment(html);
        String vorher = doc.body().text();
        Pseudonyme p = Pseudonyme.fuer(bekannt, List.of(doc.body().wholeText()), doc.select("a[href]").eachAttr("href"));
        p.maskiere(doc.body());
        String maskiert = doc.body().html();
        p.echt(doc.body());
        assertThat(doc.body().text()).isEqualTo(vorher);
        return maskiert;
    }

    @Test
    @DisplayName("B1: Formatierung mitten im Wert versteckt ihn nicht vor dem Austausch")
    void formatierungImWert() {
        Angabensammler s = new Angabensammler();
        s.firma("Stahlwerk Nordheim GmbH");
        s.strasse("Hauptstr. 5");
        s.telefon("0931 123456");
        String maskiert = maskiertesHtml(s, "<p>Von Stahlwerk <b>Nordheim</b>, Hauptstr. <b>5</b>, Tel. 0931 <b>123456</b>, <i>bitte</i> <u>heute</u></p>");
        assertThat(maskiert).doesNotContain("Stahlwerk", "Nordheim", "Hauptstr", "0931", "123456").contains("<i>bitte</i> <u>heute</u>");
    }

    @Test
    @DisplayName("B1: auch über Zeilenumbruch, Absatz und fremde Trennzeichen hinweg bleibt kein Rest")
    void resteUeberGrenzen() {
        Angabensammler s = new Angabensammler();
        s.firma("Stahlwerk Nordheim GmbH");
        s.strasse("Lange Straße 15");
        s.telefon("0931 123456");
        for (String html : List.of("<p>Stahlwerk<br>Nordheim</p><p>ok</p>", "<p>Stahlwerk</p><p>Nordheim</p>", "<p>Stahlwerk-Nordheim ok</p>",
                "<p>Lange-Straße, 15</p>", "<p>Tel. 0931_123456</p>", "<p>Tel. 0931 · 12 34 56</p>")) {
            Document doc = Jsoup.parseBodyFragment(html);
            Pseudonyme.fuer(s, List.of(doc.body().wholeText()), List.of()).maskiere(doc.body());
            assertThat(doc.body().text()).as(html).doesNotContain("Stahlwerk", "Nordheim", "Lange", "0931", "123456", "12 34 56");
        }
    }

    @Test
    @DisplayName("B1: Preise, die zufällig wie eine Nummer aussehen, bleiben")
    void preisIstKeineNummer() {
        Angabensammler s = new Angabensammler();
        s.nummer("123456");
        s.telefon("1234567");
        assertThat(fuer(s, "1.234,56 € und 12.345,67 €").maskiere("1.234,56 € und 12.345,67 €")).isEqualTo("1.234,56 € und 12.345,67 €");
    }

    @Test
    @DisplayName("B2: ähnliche Adressen, Links und Nummern kommen jede für sich zeichengenau zurück")
    void aehnlicheWerte() {
        String text = "max.muster@test.example maxmuster@test.example https://test.example/AbC https://test.example/aBc "
                + "RE-2026-111 RE-2026-11-1 DE02 1203 0000 0000 2020 51";
        Angabensammler s = new Angabensammler();
        s.mail("maxmuster@test.example");
        s.nummer("RE-2026-11-1");
        Pseudonyme p = fuer(s, text);
        String maskiert = p.maskiere(text);
        assertThat(maskiert).doesNotContain("test.example", "RE-2026", "2020");
        assertThat(p.echt(maskiert)).isEqualTo(text);
    }

    @Test
    @DisplayName("B2: zurück kommt die Schreibweise aus der Mail, nicht die aus den Stammdaten")
    void schreibweiseDesNutzers() {
        String text = "Frau Mueller, Testallee 3, 0999/12 34 567, K.TEST@Test.example, k-4711, Teststahl Gmbh";
        Angabensammler s = new Angabensammler();
        s.person("", "Müller");
        s.strasse("Test-Allee 3");
        s.telefon("0999 1234567");
        s.mail("k.test@test.example");
        s.nummer("K-4711");
        s.firma("TESTSTAHL GmbH");
        Pseudonyme p = fuer(s, text);
        assertThat(p.maskiere(text)).doesNotContain("Mueller", "12 34 567", "0999", "TEST@", "4711", "stahl");
        assertThat(p.echt(p.maskiere(text))).isEqualTo(text);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Der Kunde 'Müller' kommt.", "Herr 'Hans' kommt.", "Hans' Tor und Müllers Zaun", "\"Müller\" und (Hans)"})
    @DisplayName("B3: einfache Anführungszeichen um einen Namen sind kein Genitiv")
    void anfuehrungszeichen(String text) {
        Angabensammler s = new Angabensammler();
        s.person("", "Müller");
        s.person("Hans", "");
        Pseudonyme p = fuer(s, text);
        assertThat(p.maskiere(text)).doesNotContain("Müller", "Hans");
        assertThat(p.echt(p.maskiere(text)).replace('’', '\'')).isEqualTo(text);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Das Geländer im keller ist noch frei.", "Der Keller ist feucht.", "Wie mein Mann schrieb: passt mein Vorschlag?",
            "Mein Mann schrieb: Mann kommt mit", "LG Zaun folgt", "Wir testen das"})
    @DisplayName("B4: Alltagswörter bleiben stehen, auch wenn ein Kunde so heißt")
    void alltagsworteBleiben(String text) {
        Angabensammler s = new Angabensammler();
        s.person("", "Keller");
        s.person("", "Frei");
        s.person("", "Testen");
        assertThat(fuer(s, text).maskiere(text)).isEqualTo(text);
    }

    @Test
    @DisplayName("B4: als Name erkennbar wird auch „Keller“ ersetzt")
    void alltagswortAlsName() {
        Angabensammler s = new Angabensammler();
        s.person("", "Keller");
        assertThat(fuer(s, "x").maskiere("x")).isEqualTo("x");
        String text = "hallo frau keller, der Keller ist feucht";
        assertThat(fuer(s, text).maskiere(text)).isEqualTo("hallo frau Mustermann, der Keller ist feucht");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Herr Yıldız Kaya", "Herr İnce kommt", "Frau YILDIZ", "Herr Ma\u0308rzhuber", "Frau Groẞmann", "Herr \uD835\uDC00bc",
            "Frau Ke\u017Fler \u212Aarl"})
    @DisplayName("B5: ungewöhnliche Zeichen lassen die Anfrage nie scheitern")
    void ungewoehnlicheZeichen(String text) {
        Angabensammler s = new Angabensammler();
        s.person("Kaya", "Yıldız");
        s.person("Karl", "Kesler");
        s.person("", "Ince");
        Pseudonyme p = fuer(s, text);
        String maskiert = p.maskiere(text);
        assertThat(maskiert).doesNotContainIgnoringCase("yıldız").doesNotContain("YILDIZ", "İnce", "rzhuber", "Gro", "Kaya");
        assertThat(java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFC)).isEqualTo(p.echt(maskiert));
    }

    @ParameterizedTest
    @ValueSource(strings = {"der Musterstädter Betrieb", "die Probedörfer", "das Beispielhausener Rathaus", "bei Mustermännern", "die Musterstädtische"})
    @DisplayName("B6: Ableitungen von Beispielwerten fallen auf")
    void ableitungen(String text) {
        assertThat(fuer(kunde(), TEXT).hatFremdeBeispielwerte(text)).isTrue();
    }

    @Test
    @DisplayName("B9: Straße ohne Hausnummer und Familienname aus dem Firmennamen")
    void strasseUndFirmenname() {
        Angabensammler s = new Angabensammler();
        s.strasse("Lindenstraße 12");
        s.firma("Metallbau Schmidt GmbH");
        String text = "Wir sind in der Lindenstraße, Hausnummer Lindenstr. 12. Schmidt kommt auch. Der Metallbau ist dran.";
        Pseudonyme p = fuer(s, text);
        String maskiert = p.maskiere(text);
        assertThat(maskiert).isEqualTo("Wir sind in der Musterstraße, Hausnummer Musterstraße 1. Mustermann kommt auch. Der Metallbau ist dran.");
        assertThat(p.echt(maskiert)).isEqualTo(text);
        Angabensammler platz = new Angabensammler();
        platz.strasse("Am Graben 3");
        platz.firma("Stahlwerk Service GmbH");
        assertThat(fuer(platz, "am Graben im Stahlwerk").maskiere("am Graben im Stahlwerk")).isEqualTo("am Graben im Stahlwerk");
    }

    @Test
    @DisplayName("Wochentag und Monat sind nur nach Herr oder Frau ein Name")
    void wochentagAlsName() {
        for (String name : List.of("Sonntag", "Freitag", "März")) {
            String text = "Hallo Herr " + name + ", am " + name + " passt es. " + name + " um 8 Uhr.";
            Pseudonyme p = fuer(new Angabensammler(), text);
            assertThat(p.maskiere(text)).isEqualTo("Hallo Herr Mustermann, am " + name + " passt es. " + name + " um 8 Uhr.");
            assertThat(p.echt(p.maskiere(text))).isEqualTo(text);
        }
        for (String text : List.of("Wir kommen am Fr. Montage dauert 2 Tage.", "bis Fr. Zaun streichen", "Herr, Montag passt", "Hallo Montag passt")) {
            assertThat(fuer(new Angabensammler(), text).maskiere(text)).isEqualTo(text);
        }
    }

    @Test
    @DisplayName("Was dem Namen gehört, zählt nicht zum Namen")
    void besitz() {
        String text = "Frau Testhuber's Zaun, Herr Beispiel Geländer, in der Lindenstr. und so";
        Angabensammler s = new Angabensammler();
        s.strasse("Lindenstraße 12");
        Pseudonyme p = fuer(s, text);
        assertThat(p.maskiere(text)).contains("Zaun", "Geländer").doesNotContain("Testhuber", "Linden");
        assertThat(p.echt(p.maskiere(text)).replace("Testhubers", "Testhuber's")).isEqualTo(text);
    }

    @Test
    @DisplayName("B1: Tabellenzellen bleiben, auch wenn ein Wert über zwei ging")
    void tabelle() {
        Angabensammler s = new Angabensammler();
        s.strasse("Lindenstraße 12");
        Document doc = Jsoup.parseBodyFragment("<table><tr><td>Lindenstraße</td><td><b>12</b></td></tr></table>");
        Pseudonyme p = Pseudonyme.fuer(s, List.of("Lindenstraße\n12"), List.of());
        p.maskiere(doc.body());
        assertThat(doc.body().text()).doesNotContain("Linden", "12");
        p.echt(doc.body());
        assertThat(doc.select("td").eachText()).containsExactly("Lindenstraße 12");
        assertThat(doc.select("td")).hasSize(2);
    }

    @Test
    @DisplayName("Viele Wiederholungen bremsen nicht")
    void vieleWiederholungen() {
        String text = "Silvia Lindenstraße 0931 12 ".repeat(2_000);
        org.junit.jupiter.api.Assertions.assertTimeout(java.time.Duration.ofSeconds(2), () -> {
            Pseudonyme p = fuer(kunde(), text);
            assertThat(p.echt(p.maskiere(text))).isEqualTo(text);
        });
    }

    @Test
    @DisplayName("Lange Texte laufen in linearer Zeit (ReDoS)")
    void keinReDoS() {
        for (String teil : List.of("a.", "0 ", "Aa-", "Am schrieb ", "a@", "DE00 ", "Hallo ", "1/")) {
            String lang = teil.repeat(30_000 / teil.length());
            assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
                Pseudonyme p = fuer(kunde(), lang);
                p.echt(p.maskiere(lang));
                p.hatFremdeBeispielwerte(lang);
            }, teil);
        }
    }
}
