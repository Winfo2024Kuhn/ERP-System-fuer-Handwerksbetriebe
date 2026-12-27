package org.example.kalkulationsprogramm.service.emailki;

import org.example.kalkulationsprogramm.service.emailki.pseudonym.Angabensammler;
import org.example.kalkulationsprogramm.service.emailki.pseudonym.Pseudonyme;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** Ganze kurze Handwerker-Mails gegen eine übliche Antwort der KI, ohne deren Zitate. */
class EmailKiPruefungTest {

    private static EmailKiPruefung.Ergebnis pruefe(String entwurf, String antwort) {
        VorbereiteterEntwurf vorbereitet = new VorbereiteterEntwurf("<p>" + entwurf + "</p>", "K1", List.of(), Set.of());
        Pseudonyme pseudonyme = Pseudonyme.fuer(new Angabensammler(), List.of(entwurf), List.of());
        return EmailKiPruefung.fuerEntwurf(vorbereitet.maskiert(pseudonyme), pseudonyme, "").pruefe(new KiMailAntwort("<p>" + antwort + "</p>", Map.of()));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Wir kommen Mo um 8 Uhr.|Wir kommen am Montag um 8 Uhr.",
            "wir kommen mo um 8|Wir kommen am Montag um 8 Uhr.",
            "Aufmaß am 15.1 um 9 Uhr|Das Aufmaß machen wir am 15.1. um 9 Uhr.",
            "Aufmaß am 15.1 um 9 Uhr|Das Aufmaß machen wir am 15. Januar um 9 Uhr.",
            "wir sind um halb 8 da und brauchen strom|Wir sind um 7:30 Uhr vor Ort und benötigen einen Stromanschluss.",
            "Montage Mo oder Di, bitte Strom bereitstellen.|Die Montage ist am Montag oder Dienstag möglich. Bitte stellen Sie Strom bereit.",
            "Kommen Mi. um 1430 zum Aufmaß.|Am Mittwoch um 14:30 Uhr kommen wir zum Aufmaß.",
            "Sind Mo-Fr von 7 bis 16 Uhr erreichbar|Wir sind Montag bis Freitag von 7 bis 16 Uhr erreichbar.",
            "Geländer fertig, liefern Fr. Rechnung kommt per Post.|Das Geländer ist fertig, wir liefern es am Freitag. Die Rechnung kommt per Post.",
            "Do Aufmaß 8 Uhr, Fr Montage 10 Uhr, 2 Mann, Hebebühne brauchen wir nicht|Am Donnerstag um 8 Uhr machen wir das Aufmaß, am Freitag um 10 Uhr folgt die Montage mit 2 Mann. Eine Hebebühne brauchen wir nicht.",
            "Tor klemmt, schauen wir uns Di früh an, kein Problem.|Das Tor klemmt? Gern schauen wir es uns am Dienstagfrüh an.",
            "Mo. Aufmaß, Di. Montage.|Am Montag kommen wir zum Aufmaß, am Dienstag zur Montage.",
            "Können Sie nicht am Do kommen?|Könnten Sie am Donnerstag kommen?",
            "Passt so, wir melden uns am 3.2. wegen der Farbe.|So passt es. Wegen der Farbe melden wir uns am 3. Februar.",
            "Hallo Herr Sonntag, Zaun ist fertig.|Hallo Herr Sonntag, der Zaun ist fertig.",
            "Strahlen auf Sa 2,5 und 80 µm grundieren|Wir strahlen auf Sa 2,5 und grundieren mit 80 µm.",
            "Zaun 10 m, 500 €, Farbe grau, Lieferung KW 12|Für 500 € bekommen Sie den Zaun in der Farbe grau, 10 m lang. Die Lieferung erfolgt in KW 12.",
            "Tor ist Do fertig. Abholung ab 14 uhr möglich|Das Tor ist am Donnerstag fertig. Die Abholung ist ab 14:00 Uhr möglich.",
            "können Di. oder Do. kommen, besser Do|Wir können am Dienstag oder Donnerstag kommen, am besten am Donnerstag.",
            "Aufmaß 15.1. 8 Uhr, Montage 22.1. 7 Uhr, Rechnung danach|Das Aufmaß findet am 15. Januar um 8:00 Uhr statt. Die Montage folgt am 22. Januar um 7:00 Uhr. Die Rechnung erhalten Sie danach.",
            "Geländer 3,5 m lang, 1 m hoch, Edelstahl, kosten 1.850 € netto|Das Geländer aus Edelstahl ist 3,50 m lang und 1 m hoch. Es kostet 1.850,00 € netto.",
            "Wir haben keine Zeit am Mo, erst am Mi wieder|Am Montag haben wir leider keine Zeit, erst am Mittwoch wieder.",
            "Treppe nicht streichen, die wird verzinkt|Die Treppe bitte nicht streichen, sie wird verzinkt.",
            "Material ist noch nicht da, kommt nächste Woche Fr|Das Material ist noch nicht eingetroffen. Es kommt nächste Woche Freitag.",
            "wir kommen zwischen 8 und 9|Wir kommen zwischen 8 und 9 Uhr.",
            "Bitte Hofeinfahrt frei halten, Stapler kommt 7.30|Bitte halten Sie die Hofeinfahrt frei. Der Stapler kommt um 7:30 Uhr.",
            "2 Fenstergitter 80x120 cm, feuerverzinkt|2 Fenstergitter, 80 x 120 cm, feuerverzinkt.",
            "Danke für die Info. Passt für uns. Wir melden uns nächste Woche.|Danke für die Information. Das passt für uns. Wir melden uns nächste Woche.",
            "Angebot gilt bis 31.3 danach neu rechnen|Das Angebot gilt bis zum 31.03., danach müssen wir neu rechnen.",
            "Rechnung 1430 ist noch nicht bezahlt|Die Rechnung 1430 ist noch offen.",
            "Bitte nicht vor 7 klingeln, Hund ist da|Bitte klingeln Sie erst ab 7 Uhr, der Hund ist da.",
            "Samstag geht nicht, So auch nicht|Am Samstag geht es nicht, am Sonntag auch nicht.",
            "so wie besprochen, 2 Mann kommen Mo früh 7 Uhr|Wie besprochen kommen 2 Mann am Montag früh um 7 Uhr.",
            "Schweißen können wir nicht vor Ort, machen wir in der Werkstatt|Schweißen können wir nicht vor Ort, das machen wir in der Werkstatt.",
            "Schloss klemmt, Zylinder tauschen kostet 85 euro plus anfahrt|Das Schloss klemmt. Den Zylinder zu tauschen kostet 85 € plus Anfahrt.",
            "Kommen Sie Mi oder Do? Dann mach ich den Hof auf|Kommen Sie am Mittwoch oder am Donnerstag? Dann mache ich den Hof auf.",
            "Montag bis Mittwoch Montage, Donnerstag Abnahme|Von Montag bis Mittwoch montieren wir, am Donnerstag ist die Abnahme.",
            "Aufmaß Dienstag und Montage Donnerstag|Am Dienstag kommen wir zum Aufmaß, die Montage machen wir am Donnerstag.",
            "Tor 3 m breit, 2 m hoch, Zaun 12 m lang, 1,8 m hoch|Das Tor ist 3 m breit und 2 m hoch. Der Zaun ist 12 m lang und 1,80 m hoch.",
            "Farbe RAL 7016, nicht 7015|Die Farbe ist RAL 7016 und nicht RAL 7015.",
            "Das ist kein Problem, machen wir|Das machen wir gern.",
            "Vergiss bitte nicht die Zeichnung|Denk bitte an die Zeichnung.",
            "Wäre es nicht besser, das Tor zu verzinken?|Wäre es besser, das Tor zu verzinken?",
            "Bin Mo. bis Mi. im Urlaub, ab Do. wieder da|Ich bin von Montag bis Mittwoch im Urlaub und ab Donnerstag wieder da.",
            "Lieferzeit ca. 3-4 Wochen|Die Lieferzeit beträgt etwa 3 bis 4 Wochen.",
            "Zahlung 14 Tage, 2 % Skonto|Zahlbar in 14 Tagen mit 2 % Skonto.",
            "Kommen 9.1. und 10.1. mit 3 leuten|Wir kommen am 9. und 10. Januar mit drei Leuten.",
            "Die Halle hat 1200 qm, Dach muss runter|Die Halle hat 1.200 m², das Dach muss herunter.",
            "Am 5. gehts los|Am 5. geht es los.",
            "Bestellt am 3.12.26, noch nix da|Wir haben am 03.12.2026 bestellt, bisher ist nichts da.",
            "Wasser abstellen nicht nötig|Das Abstellen des Wassers ist nicht nötig.",
            "Schlüssel liegt unterm Stein, sonst Fr Mustermann anrufen|Der Schlüssel liegt unter dem Stein, sonst rufen Sie bitte Frau Mustermann an.",
            "ab 1500 bin ich da|Ab 15 Uhr bin ich da.", "Treffen 8h auf der Baustelle|Wir treffen uns um 8 Uhr auf der Baustelle.",
            "ohne Leiter gehts nicht|Es geht nur mit Leiter.", "Kein Interesse mehr, danke|Danke, wir haben kein Interesse mehr.",
            "Die Schrauben M8x20 und M10 bitte mitbringen|Bitte bringen Sie die Schrauben M8x20 und M10 mit.",
            "Rufen Sie bitte Di Mustermann an|Bitte rufen Sie Di Mustermann an.",
            "DAS PASST SO FÜR UNS|Das passt für uns so.", "Mittwochs geht immer, Do eher nicht|Mittwochs geht es immer, donnerstags eher nicht."})
    @DisplayName("Übliche Verbesserungen gehen ohne Nachfrage durch")
    void inOrdnung(String entwurf, String antwort) {
        EmailKiPruefung.Ergebnis ergebnis = pruefe(entwurf, antwort);
        assertThat(ergebnis.fehlende()).isEmpty();
        assertThat(ergebnis.hinweise()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Wir kommen Mo um 8 Uhr.|Wir kommen um 8 Uhr.",
            "Wir kommen Do.|Wir kommen am Dienstag.",
            "Wir kommen Do.|Wir kommen am Di.",
            "Montage Mo oder Di, bitte Strom bereitstellen.|Zur Montage bitte Strom bereitstellen.",
            "Aufmaß am 15.1 um 9 Uhr|Das Aufmaß machen wir am 16. Januar um 9 Uhr.",
            "Hebebühne brauchen wir nicht|Eine Hebebühne brauchen wir.",
            "Tor ist Do fertig|Das Tor ist am Dienstag fertig.", "Tor ist Do fertig|Das Tor ist fertig.",
            "Wir liefern Sa nochmal an|Wir liefern noch einmal an.", "Treppe nicht streichen, Zaun streichen|Bitte streichen Sie die Treppe und den Zaun.",
            "Geländer 3,5 m lang|Das Geländer ist 3,6 m lang.", "Tor 3 m, Zaun 12 m|Der Zaun ist 3 m und das Tor 12 m.", "Samstag geht nicht|Samstag geht es.",
            "Rechnung ist nicht bezahlt|Die Rechnung ist bezahlt.", "Farbe RAL 7016, Mo Montage|Die Farbe ist RAL 7016.", "Sa oder So kommen|Wir kommen am Samstag.",
            "Kommen 9.1. und 10.1.|Wir kommen am 9. Januar.", "bis Fr. fertig|Das wird fertig.", "Wir brauchen kein Gerüst|Wir brauchen ein Gerüst.", "Mo Aufmaß, Mi Montage|Am Mittwoch Aufmaß, am Montag Montage."})
    @DisplayName("Verlorenes und Verdrehtes fällt auf")
    void faelltAuf(String entwurf, String antwort) {
        assertThat(pruefe(entwurf, antwort).fehlende()).isNotEmpty();
    }

    @Test
    @DisplayName("Die Nachfrage verlangt nie, eine Angabe wegzulassen: Sie könnte richtig, nur anders geschrieben sein")
    void hinweisVerlangtKeinWeglassen() {
        assertThat(pruefe("Wir kommen zum Aufmaß um 8 Uhr abends.", "Wir kommen um 20 Uhr zum Aufmaß.").hinweise())
                .singleElement().asString().contains("20 Uhr", "wie im Material").doesNotContain("weg");
    }
}
