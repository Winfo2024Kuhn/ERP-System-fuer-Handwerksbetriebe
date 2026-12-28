package org.example.kalkulationsprogramm.service.anfragezugang;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.json.JsonMapper;

/** Der Client gegen einen echten kleinen HTTP-Server auf diesem Rechner. */
@ExtendWith(OutputCaptureExtension.class)
class ZugangDienstClientTest {

    private static final String SCHLUESSEL = "test-schluessel-123";
    private static final String MAX = "max@example.com";
    private static final LocalDate BIS = LocalDate.of(2027, 1, 27);
    private static final Clock UHR = Clock.fixed(Instant.parse("2026-12-28T10:00:00Z"), ZoneId.of("Europe/Berlin"));

    private final ExecutorService faeden = Executors.newCachedThreadPool();
    private final CountDownLatch testZuEnde = new CountDownLatch(1);
    private HttpServer server;
    private int status = 200;
    private String antwort = "{}";
    private String gefragterPfad;
    private String gefragterBody;
    private String anmeldung;
    private String methode;

    @BeforeEach
    void starteServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(faeden);
        server.createContext("/", austausch -> {
            gefragterPfad = austausch.getRequestURI().toString();
            methode = austausch.getRequestMethod();
            anmeldung = austausch.getRequestHeaders().getFirst("Authorization");
            gefragterBody = new String(austausch.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            if (status == 302) {
                austausch.getResponseHeaders().add("Location", "/anderswo");
            }
            byte[] daten = antwort.getBytes(StandardCharsets.UTF_8);
            austausch.sendResponseHeaders(status, daten.length);
            austausch.getResponseBody().write(daten);
            austausch.close();
        });
        server.start();
    }

    @AfterEach
    void stoppeServer() {
        testZuEnde.countDown();
        server.stop(0);
        faeden.shutdownNow();
    }

    private ZugangDienstClient client() {
        return client("http://127.0.0.1:" + server.getAddress().getPort() + "/dienst/", SCHLUESSEL, Duration.ofSeconds(5));
    }

    private static ZugangDienstClient client(String adresse, String schluessel, Duration limit) {
        return new ZugangDienstClient(JsonMapper.builderWithJackson2Defaults().build(),
                new AnfrageZugangEinstellungen(adresse, schluessel, "Demo", "Demo"), UHR, limit, limit);
    }

    // --- Stand ---

    @Test
    void standFragtMitSchluesselUndAdressenNurImBody() {
        antwort = """
                {"zugaenge":[{"email":"MAX@example.com","frei":true,"gueltigBis":"2027-01-27"},
                             {"email":"erika@example.com","frei":false,"gueltigBis":null},
                             {"email":"fremd@example.com","frei":true,"gueltigBis":"2027-01-27"}]}""";

        ZugangStand stand = client().stand(List.of(MAX, "erika@example.com"));

        assertThat(methode).isEqualTo("POST");
        assertThat(gefragterPfad).isEqualTo("/dienst/zugang/stand");
        assertThat(anmeldung).isEqualTo("Bearer " + SCHLUESSEL);
        assertThat(gefragterBody).isEqualTo("{\"emails\":[\"max@example.com\",\"erika@example.com\"]}");
        assertThat(stand.gueltigBis(MAX)).isEqualTo(BIS);
        assertThat(stand.gueltigBis("Max@Example.com")).isEqualTo(BIS);
        assertThat(stand.gueltigBis("erika@example.com")).isNull();
        assertThat(stand.gueltigBis("unbekannt@example.com")).isNull();
    }

    @Test
    void abgelaufenerZugangGiltAlsNichtFrei() {
        antwort = "{\"zugaenge\":[{\"email\":\"max@example.com\",\"frei\":true,\"gueltigBis\":\"2026-12-27\"}]}";

        assertThat(client().stand(List.of(MAX)).gueltigBis(MAX)).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "kein json", "[]", "{}", "{\"zugaenge\":{}}", "{\"zugaenge\":[1]}",
            "{\"zugaenge\":[{\"email\":\"max@example.com\",\"frei\":true}]}",
            "{\"zugaenge\":[{\"email\":\"max@example.com\",\"frei\":true,\"gueltigBis\":\"<script>alert(1)</script>\"}]}",
            "{\"zugaenge\":[{\"email\":\"max@example.com\",\"frei\":true,\"gueltigBis\":\"+999999999-12-31\"}]}",
            "{\"zugaenge\":[{\"email\":\"max@example.com\",\"frei\":true,\"gueltigBis\":20270127}]}"})
    void unlesbarerStandIstEinFehler(String unsinn) {
        antwort = unsinn;

        assertThatThrownBy(() -> client().stand(List.of(MAX))).isInstanceOf(ZugangDienstException.class);
    }

    // --- Freigeben ---

    @Test
    void freigebenLiefertDatumUndMail() {
        antwort = """
                {"email":"max@example.com","frei":true,"gueltigBis":"2027-01-27",
                 "mail":{"betreff":"Dein Zugang","html":"<p>Hallo</p>"}}""";

        ZugangFreigabe freigabe = client().freigeben(MAX, "Max \"Müller\"");

        assertThat(gefragterPfad).isEqualTo("/dienst/zugang/freigeben");
        assertThat(gefragterBody).isEqualTo("{\"email\":\"max@example.com\",\"name\":\"Max \\\"Müller\\\"\"}");
        assertThat(freigabe).isEqualTo(new ZugangFreigabe(BIS, new ZugangFreigabe.Mail("Dein Zugang", "<p>Hallo</p>", 0)));
    }

    private int verzoegerung(String wert) {
        antwort = "{\"email\":\"max@example.com\",\"frei\":true,\"gueltigBis\":\"2027-01-27\","
                + "\"mail\":{\"betreff\":\"Geheimer Betreff\",\"html\":\"x\",\"verzoegerungMinuten\":" + wert + "}}";
        return client().freigeben(MAX, "").mail().verzoegerungMinuten();
    }

    @Test
    void verzoegerungVonNullBisSechzigMinuten(CapturedOutput log) {
        assertThat(verzoegerung("0")).isZero();
        assertThat(verzoegerung("5")).isEqualTo(5);
        assertThat(verzoegerung("60")).isEqualTo(60);
        assertThat(verzoegerung("null")).isZero();
        assertThat(log).doesNotContain("verzoegerungMinuten");
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "61", "2.5", "\"5\"", "true", "99999999999999999999", "[5]", "{}"})
    void unbrauchbareVerzoegerungHeisstSofortUndWarntEinmal(String wert, CapturedOutput log) {
        assertThat(verzoegerung(wert)).isZero();

        assertThat(log.getAll()).containsOnlyOnce("verzoegerungMinuten").doesNotContain(MAX, "Geheimer Betreff");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", ",\"mail\":null"})
    void freigebenOhneMail(String mail) {
        antwort = "{\"email\":\"max@example.com\",\"frei\":true,\"gueltigBis\":\"2027-01-27\"" + mail + "}";

        assertThat(client().freigeben(MAX, "").mail()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"email\":\"fremd@example.com\",\"frei\":true,\"gueltigBis\":\"2027-01-27\"}",
            "{\"frei\":true,\"gueltigBis\":\"2027-01-27\"}",
            "{\"email\":\"max@example.com\",\"frei\":false,\"gueltigBis\":null}",
            "{\"email\":\"max@example.com\",\"frei\":true,\"gueltigBis\":null}",
            "{\"email\":\"max@example.com\",\"frei\":true,\"gueltigBis\":\"2026-12-27\"}",
            "{\"email\":\"max@example.com\",\"frei\":true,\"gueltigBis\":\"27.01.2027\"}"})
    void freigebenMitFalscherAdresseOderFalschemDatumIstEinFehler(String unsinn) {
        antwort = unsinn;

        assertThatThrownBy(() -> client().freigeben(MAX, "Max Mustermann")).isInstanceOf(ZugangDienstException.class);
    }

    // --- Entziehen ---

    @Test
    void entziehen() {
        antwort = "{\"email\":\"max@example.com\",\"frei\":false,\"gueltigBis\":null}";

        client().entziehen(MAX);

        assertThat(gefragterPfad).isEqualTo("/dienst/zugang/entziehen");
        assertThat(gefragterBody).isEqualTo("{\"email\":\"max@example.com\"}");
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"email\":\"max@example.com\",\"frei\":true}", "{\"email\":\"fremd@example.com\",\"frei\":false}"})
    void entziehenOhneBestaetigungIstEinFehler(String unsinn) {
        antwort = unsinn;

        assertThatThrownBy(() -> client().entziehen(MAX)).isInstanceOf(ZugangDienstException.class);
    }

    // --- Störungen ---

    @ParameterizedTest
    @ValueSource(ints = {302, 400, 401, 404, 500, 503})
    void andererStatusIstEinFehlerUndWeiterleitungenWerdenNichtGefolgt(int code) {
        status = code;
        antwort = "{\"zugaenge\":[],\"message\":\"nein\"}";

        assertThatThrownBy(() -> client().stand(List.of(MAX))).isInstanceOf(ZugangDienstException.class);
        assertThat(gefragterPfad).isEqualTo("/dienst/zugang/stand");
    }

    @Test
    void ablehnungStehtNurMitVorgangUndStatusImLog(CapturedOutput log) {
        status = 500;
        antwort = "{\"message\":\"Kein Platz\\nfuer max@example.com mit " + SCHLUESSEL + "\"}";

        assertThatThrownBy(() -> client().freigeben(MAX, "Max Mustermann")).isInstanceOf(ZugangDienstException.class)
                .hasMessageNotContaining(MAX);

        assertThat(log).contains("freigeben", "HTTP 500").doesNotContain("Kein Platz", MAX, SCHLUESSEL, "Mustermann");
    }

    @Test
    void unbrauchbareAntwortStehtMitGrundImLog(CapturedOutput log) {
        antwort = "{\"email\":\"fremd@example.com\",\"frei\":false}";

        assertThatThrownBy(() -> client().entziehen(MAX)).isInstanceOf(ZugangDienstException.class);

        assertThat(log).contains("Freigabe-Dienst: Antwort unbrauchbar").doesNotContain(MAX, "fremd@example.com");
    }

    @Test
    void zuGrosseAntwortWirdAbgebrochen() {
        antwort = "{\"zugaenge\":[],\"x\":\"" + "a".repeat(600_000) + "\"}";

        assertThatThrownBy(() -> client().stand(List.of(MAX))).isInstanceOf(ZugangDienstException.class);
    }

    @Test
    void dienstNichtErreichbar() {
        ZugangDienstClient client = client();
        server.stop(0);

        assertThatThrownBy(() -> client.stand(List.of(MAX))).isInstanceOf(ZugangDienstException.class);
    }

    /** Das Zeitlimit gilt bis zum Ende der Antwort, nicht nur bis zu den Kopfzeilen. */
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void dienstAntwortetNichtRechtzeitig(boolean kopfzeilenKommen) {
        server.createContext("/haengt", austausch -> {
            if (kopfzeilenKommen) {
                austausch.sendResponseHeaders(200, 0);
                austausch.getResponseBody().write('{');
                austausch.getResponseBody().flush();
            }
            try {
                testZuEnde.await(20, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        var client = client("http://127.0.0.1:" + server.getAddress().getPort() + "/haengt", SCHLUESSEL, Duration.ofMillis(300));

        long start = System.nanoTime();
        assertThatThrownBy(() -> client.stand(List.of(MAX))).isInstanceOf(ZugangDienstException.class);
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(5));
    }

    @ParameterizedTest
    @ValueSource(strings = {"zugang.example.com", "ftp://zugang.example.com", "https://", "http://ein leerzeichen",
            "https://name:passwort@zugang.example.com", "https://zugang.example.com?x=1"})
    void falschEingetrageneAdresseIstEinFehler(String adresse, CapturedOutput log) {
        var client = client(adresse, SCHLUESSEL, Duration.ofSeconds(1));

        assertThatThrownBy(() -> client.stand(List.of(MAX))).isInstanceOf(ZugangDienstException.class);
        assertThat(log).doesNotContain("passwort@");
    }

    @Test
    void schluesselMitVerbotenenZeichenStehtAlsHinweisOhneSchluesselImLog(CapturedOutput log) {
        var client = client("http://127.0.0.1:" + server.getAddress().getPort(), "ge\nheim", Duration.ofSeconds(1));

        assertThatThrownBy(() -> client.stand(List.of(MAX))).isInstanceOf(ZugangDienstException.class)
                .hasMessageNotContaining("heim").hasNoCause();
        assertThat(log).contains("Freigabe-Dienst: anfrage.zugang.api-key enthält unerlaubte Zeichen.")
                .doesNotContain("heim");
    }

    @Test
    void unterbrochenerAufrufBehaeltDieUnterbrechung() {
        Thread.currentThread().interrupt();
        try {
            assertThatThrownBy(() -> client().stand(List.of(MAX))).isInstanceOf(ZugangDienstException.class);
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
        } finally {
            Thread.interrupted();
        }
    }
}
