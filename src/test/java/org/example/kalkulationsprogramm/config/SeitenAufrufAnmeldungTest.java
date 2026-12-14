package org.example.kalkulationsprogramm.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;

/**
 * Reine Regeln von {@link SeitenAufrufAnmeldung}: Was ist ein Seitenaufruf im Browser, und
 * welches Ziel darf nach dem Anmelden angesteuert werden (Schutz vor offener Weiterleitung).
 */
class SeitenAufrufAnmeldungTest {

    // ---------- Seitenaufruf erkennen ----------

    private static MockHttpServletRequest anfrage(String methode, String pfad, String accept) {
        MockHttpServletRequest request = new MockHttpServletRequest(methode, pfad);
        if (accept != null) {
            request.addHeader("Accept", accept);
        }
        return request;
    }

    private static final String BROWSER_ACCEPT =
            "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8";

    @Test
    @DisplayName("GET und HEAD auf eine Seite mit text/html sind Seitenaufrufe")
    void seitenaufrufImBrowser() {
        assertThat(SeitenAufrufAnmeldung.istSeitenaufruf(anfrage("GET", "/kalender", BROWSER_ACCEPT))).isTrue();
        assertThat(SeitenAufrufAnmeldung.istSeitenaufruf(anfrage("HEAD", "/kalender", "text/html"))).isTrue();
        assertThat(SeitenAufrufAnmeldung.istSeitenaufruf(anfrage("GET", "/projekte/5/bearbeiten", "TEXT/HTML"))).isTrue();
    }

    @Test
    @DisplayName("Andere Methoden, fehlendes oder fremdes Accept sind keine Seitenaufrufe")
    void keinSeitenaufrufOhneHtmlOderMitSchreibenderMethode() {
        assertThat(SeitenAufrufAnmeldung.istSeitenaufruf(anfrage("POST", "/kalender", BROWSER_ACCEPT))).isFalse();
        assertThat(SeitenAufrufAnmeldung.istSeitenaufruf(anfrage("DELETE", "/kalender", BROWSER_ACCEPT))).isFalse();
        assertThat(SeitenAufrufAnmeldung.istSeitenaufruf(anfrage("GET", "/kalender", "application/json"))).isFalse();
        assertThat(SeitenAufrufAnmeldung.istSeitenaufruf(anfrage("GET", "/kalender", "*/*"))).isFalse();
        assertThat(SeitenAufrufAnmeldung.istSeitenaufruf(anfrage("GET", "/kalender", null))).isFalse();
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {
            "/api", "/api/kalender", "/actuator", "/actuator/env", "/zeiterfassung", "/zeiterfassung/start",
            "/assets/index.js", "/static/bild", "/irgendwas.png", "/bericht.pdf", "/daten.json", "/projekte/5/plan.css"})
    @DisplayName("API, Handy-App, Dateien und Pfade mit Dateiendung sind keine Seitenaufrufe")
    void keinSeitenaufrufFuerApiUndDateien(String pfad) {
        assertThat(SeitenAufrufAnmeldung.istSeitenaufruf(anfrage("GET", pfad, BROWSER_ACCEPT))).isFalse();
    }

    @Test
    @DisplayName("Kontextpfad zählt nicht zum geprüften Pfad")
    void kontextpfadWirdAbgezogen() {
        MockHttpServletRequest request = anfrage("GET", "/erp/api/kalender", BROWSER_ACCEPT);
        request.setContextPath("/erp");
        assertThat(SeitenAufrufAnmeldung.istSeitenaufruf(request)).isFalse();

        MockHttpServletRequest seite = anfrage("GET", "/erp/kalender", BROWSER_ACCEPT);
        seite.setContextPath("/erp");
        assertThat(SeitenAufrufAnmeldung.istSeitenaufruf(seite)).isTrue();
    }

    // ---------- Anmelde-Adresse und sicheres Ziel ----------

    @Test
    @DisplayName("Ziel wird kodiert an die Anmeldeseite gehängt")
    void zielKodiert() {
        assertThat(SeitenAufrufAnmeldung.anmeldeAdresse("", "/kalender", null))
                .isEqualTo("/login?weiter=%2Fkalender");
        assertThat(SeitenAufrufAnmeldung.anmeldeAdresse("", "/projekte", "id=5"))
                .isEqualTo("/login?weiter=%2Fprojekte%3Fid%3D5");
        assertThat(SeitenAufrufAnmeldung.anmeldeAdresse("", "/kalender", ""))
                .isEqualTo("/login?weiter=%2Fkalender");
    }

    @Test
    @DisplayName("Kontextpfad steht vor /login, nicht im Ziel")
    void kontextpfadVorLogin() {
        assertThat(SeitenAufrufAnmeldung.anmeldeAdresse("/erp", "/kalender", null))
                .isEqualTo("/erp/login?weiter=%2Fkalender");
        assertThat(SeitenAufrufAnmeldung.anmeldeAdresse("/erp", "//boese.example", null))
                .isEqualTo("/erp/login");
    }

    @ParameterizedTest(name = "[{index}] {0}")
    @ValueSource(strings = {
            "//boese.example/x", "/\\boese.example", "\\\\boese.example", "boese.example", "https://boese.example",
            "", "/", "/login", "/login/", "/login/passwort", "/login?weiter=x", "/login#oben",
            "/kalender\r\nSet-Cookie:x=1", "/kalender\u0000", "/kalender\u007f"})
    @DisplayName("Unsichere oder sinnlose Ziele führen auf /login ohne Parameter")
    void unsichereZiele(String pfad) {
        assertThat(SeitenAufrufAnmeldung.anmeldeAdresse("", pfad, null)).isEqualTo("/login");
    }

    @Test
    @DisplayName("Anmeldeseite mit Query ist kein Ziel")
    void anmeldeseiteMitQuery() {
        assertThat(SeitenAufrufAnmeldung.anmeldeAdresse("", "/login", "weiter=%2Fkalender")).isEqualTo("/login");
    }

    @Test
    @DisplayName("Seiten, die nur mit „login“ beginnen, sind gültige Ziele (Segmentprüfung)")
    void aehnlicheNamenAlsLoginErlaubt() {
        assertThat(SeitenAufrufAnmeldung.anmeldeAdresse("", "/loginprotokoll", null))
                .isEqualTo("/login?weiter=%2Floginprotokoll");
        assertThat(SeitenAufrufAnmeldung.anmeldeAdresse("", "/login-hilfe", "a=1"))
                .isEqualTo("/login?weiter=%2Flogin-hilfe%3Fa%3D1");
    }

    @Test
    @DisplayName("Steuerzeichen in der Query führen auf /login ohne Parameter")
    void steuerzeichenInQuery() {
        assertThat(SeitenAufrufAnmeldung.anmeldeAdresse("", "/kalender", "a=1\nb")).isEqualTo("/login");
    }

    @Test
    @DisplayName("Fehlender Pfad führt auf /login ohne Parameter")
    void ohnePfad() {
        assertThat(SeitenAufrufAnmeldung.anmeldeAdresse("", null, null)).isEqualTo("/login");
        assertThat(SeitenAufrufAnmeldung.anmeldeAdresse(null, "/kalender", null)).isEqualTo("/login?weiter=%2Fkalender");
    }

    @Test
    @DisplayName("Pfad + Query höchstens 2.000 Zeichen")
    void laengengrenze() {
        String genau = "/" + "a".repeat(SeitenAufrufAnmeldung.MAX_ZIEL_LAENGE - 1);
        assertThat(SeitenAufrufAnmeldung.anmeldeAdresse("", genau, null)).startsWith("/login?weiter=");

        String zuLang = "/" + "a".repeat(SeitenAufrufAnmeldung.MAX_ZIEL_LAENGE);
        assertThat(SeitenAufrufAnmeldung.anmeldeAdresse("", zuLang, null)).isEqualTo("/login");

        String queryZuLang = "q=" + "b".repeat(SeitenAufrufAnmeldung.MAX_ZIEL_LAENGE);
        assertThat(SeitenAufrufAnmeldung.anmeldeAdresse("", "/kalender", queryZuLang)).isEqualTo("/login");
    }

    @Test
    @DisplayName("Skript- und SQL-Zeichen landen nur kodiert in der Adresse")
    void sonderzeichenKodiert() {
        String adresse = SeitenAufrufAnmeldung.anmeldeAdresse("", "/kalender",
                "q=<script>alert(1)</script>&s='; DROP TABLE x; --");
        assertThat(adresse).startsWith("/login?weiter=%2Fkalender%3F")
                .doesNotContain("<", ">", "'", " ", ";", "&s=");
    }
}
