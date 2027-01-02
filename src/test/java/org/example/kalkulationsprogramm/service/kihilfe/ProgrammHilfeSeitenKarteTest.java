package org.example.kalkulationsprogramm.service.kihilfe;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

class ProgrammHilfeSeitenKarteTest {

    @Test
    @DisplayName("Route -> Seite: genaue Treffer, IDs und Unterseiten")
    void dateienZurRoute() {
        assertThat(ProgrammHilfeSeitenKarte.dateienZurRoute("/projekte")).containsExactly("ProjektEditor");
        assertThat(ProgrammHilfeSeitenKarte.dateienZurRoute("/projekte/42")).containsExactly("ProjektEditor");
        assertThat(ProgrammHilfeSeitenKarte.dateienZurRoute("/projekte/")).containsExactly("ProjektEditor");
        assertThat(ProgrammHilfeSeitenKarte.dateienZurRoute("/emails/inbox/17")).containsExactly("EmailCenter");
        assertThat(ProgrammHilfeSeitenKarte.dateienZurRoute("/telefon/anrufe")).containsExactly("TelefonPage");
        assertThat(ProgrammHilfeSeitenKarte.dateienZurRoute("/artikel")).containsExactly("ArtikelEditor");
        assertThat(ProgrammHilfeSeitenKarte.dateienZurRoute("/artikel/5")).containsExactly("ArtikelDetail");
        assertThat(ProgrammHilfeSeitenKarte.dateienZurRoute("/bestellungen/bedarf")).containsExactly("BestellungEditor");
        assertThat(ProgrammHilfeSeitenKarte.dateienZurRoute("/kostenstellen")).containsExactly(
                "KostenstellenControllingEditor", "KostenstellenListe", "KostenstelleKarte",
                "KostenstellenFilterLeiste", "KostenstellenKennzahlen");
        // Schlüsselwörter sind Teile des Dateipfads: "KostenstelleDetail" trifft Seite und Bausteine der Detailseite
        assertThat(ProgrammHilfeSeitenKarte.dateienZurRoute("/kostenstellen/12")).containsExactly(
                "KostenstelleDetail", "MonatsDiagramm", "GroessteLieferanten", "BuchungenBereich", "BuchungZeile",
                "BuchungenListe");
        assertThat(ProgrammHilfeSeitenKarte.dateienZurRoute("/stundensatz-rechner")).contains("StundensatzRechner");
        assertThat(ProgrammHilfeSeitenKarte.dateienZurRoute("/urlaubsantraege")).containsExactly(
                "Urlaubsantraege", "features/urlaub/");
        assertThat(ProgrammHilfeSeitenKarte.dateienZurRoute("/zeitbuchungen")).containsExactly(
                "ZeiterfassungKalender", "features/zeitkalender/");
        assertThat(ProgrammHilfeSeitenKarte.dateienZurRoute("/benachrichtigungen")).containsExactly(
                "BenachrichtigungenPage", "features/benachrichtigungen/");
        assertThat(ProgrammHilfeSeitenKarte.dateienZurRoute("/email-einstellungen")).containsExactly(
                "EmailEinstellungenPage", "AbwesenheitBereich", "PersonAbwesenheitAnsicht", "AbwesenheitFormular", "FirmenurlaubAnsicht");
        assertThat(ProgrammHilfeSeitenKarte.dateienZurRoute("/organigramm-editor")).containsExactly("OrganigrammEditor");
        assertThat(ProgrammHilfeSeitenKarte.dateienZurRoute("/unbekannt")).isEmpty();
        assertThat(ProgrammHilfeSeitenKarte.dateienZurRoute("/")).isEmpty();
        assertThat(ProgrammHilfeSeitenKarte.dateienZurRoute(" ")).isEmpty();
        assertThat(ProgrammHilfeSeitenKarte.dateienZurRoute(null)).isEmpty();
        assertThat(ProgrammHilfeSeitenKarte.dateienZurRoute("/projekte" + "/".repeat(150))).containsExactly("ProjektEditor");
    }

    @Test
    @DisplayName("Route aus dem Chat-Request: ueberlange Eingaben kosten keine Rechenzeit (ReDoS)")
    void langeRoute() {
        String angriff = "/".repeat(100_000) + "x";

        assertTimeoutPreemptively(Duration.ofMillis(500),
                () -> assertThat(ProgrammHilfeSeitenKarte.dateienZurRoute(angriff)).isEmpty());
        assertThat(ProgrammHilfeSeitenKarte.dateienZurRoute("/projekte/" + "1".repeat(300))).isEmpty();
    }
}
