package org.example.kalkulationsprogramm.service.emailki;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class VerneinungTest {

    @ParameterizedTest
    @ValueSource(strings = {"Kein Problem.", "Dienstag passt, kein Thema", "Bitte den Schlüssel nicht vergessen", "Können Sie nicht am Dienstag kommen?",
            "könnt ihr nicht am dienstag kommen", "Haben Sie keinen anderen Termin?", "Nicht nur den Zaun, auch das Tor", "Das geht ohne Probleme",
            "Nichts zu danken", "Vergessen Sie den Schlüssel bitte nicht", "Ist das nicht zu teuer?", "Der Zaun ist fertig", "Unterlagen anbei"})
    @DisplayName("Floskeln, Bitten und Fragen verlangen keine Verneinung")
    void keineVerneinung(String punkt) {
        assertThat(Verneinung.verlangt(punkt)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Dienstag können wir nicht kommen", "Der Zaun wird nicht gestrichen, kein Problem", "Angebot ohne Montage", "Wir haben keine Zeit",
            "Können Sie Dienstag nicht kommen, geben Sie Bescheid.", "Können Sie nicht kommen, melden Sie sich", "das geht nich", "Das ist nicht gut", "Den Termin vergessen wir nicht", "Bitte nicht vor 9 Uhr kommen",
            "Können Sie nicht am Dienstag? Mittwoch haben wir keine Zeit"})
    @DisplayName("Echte Verneinungen zählen")
    void verneinung(String punkt) {
        assertThat(Verneinung.verlangt(punkt)).isTrue();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Die Rechnung ist noch nicht bezahlt|Die Rechnung ist noch offen.", "Dienstag können wir nicht kommen|Den Termin am Dienstag müssen wir verschieben.",
            "Bitte nicht vor 9 Uhr kommen|Bitte kommen Sie ab 9 Uhr.", "Bitte nicht vor 9 Uhr kommen|Bitte kommen Sie frühestens um 9 Uhr.",
            "Bitte nicht nach 17 Uhr anrufen|Bitte rufen Sie bis 17 Uhr an.", "Das Material ist noch nicht da|Sobald das Material da ist, melden wir uns.",
            "Das Profil haben wir nicht mehr|Das Profil ist ausverkauft.", "Die Maße sind nicht vollständig|Die Maße sind unvollständig.",
            "Das ist nicht möglich|Das ist unmöglich.", "Es entstehen keine Kosten|Das ist für Sie kostenlos.", "Dienstag geht nicht|Am Dienstag sind wir verhindert.",
            "Angebot ohne Montage|Das Angebot enthält die Montage nicht.", "Preis ohne MwSt|Der Preis versteht sich zuzüglich MwSt."})
    @DisplayName("Umschreibungen erhalten den Sinn")
    void umschrieben(String punkt, String text) {
        assertThat(Verneinung.erhalten(punkt, text)).isTrue();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Dienstag können wir nicht kommen|Am Dienstag können wir kommen.", "Dienstag können wir nicht kommen|Am Dienstag kommen wir, kein Problem.",
            "Das schaffen wir nicht|Das schaffen wir.", "Das geht leider nicht|Das geht leider.", "Bitte nicht vor 9 Uhr kommen|Bitte kommen Sie vor 9 Uhr.",
            "Der Zaun wird nicht gestrichen|Der Zaun wird unten gestrichen.", "Dienstag nicht kommen|Ab Dienstag kommen wir."})
    @DisplayName("Ein verlorenes „nicht“ fällt auf")
    void verloren(String punkt, String text) {
        assertThat(Verneinung.erhalten(punkt, text)).isFalse();
    }
}
