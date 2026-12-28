package org.example.kalkulationsprogramm.service.anfragezugang;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.AnfrageNotiz;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageZugangDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.AnfrageNotizRepository;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.service.mail.AnfrageMailVersand;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(OutputCaptureExtension.class)
class AnfrageZugangServiceTest {

    private static final String MAX = "max@example.com";
    private static final String ERIKA = "Erika@example.com";
    private static final LocalDate BIS = LocalDate.of(2027, 1, 27);
    private static final ZugangFreigabe.Mail MAIL = new ZugangFreigabe.Mail("Dein Zugang", "<p>Hallo Max</p>", 0);

    private static final String LAEUFT_SCHON =
            "Für diese Adresse läuft gerade schon eine Änderung. Bitte gleich noch einmal versuchen.";

    private final AnfrageRepository anfragen = mock(AnfrageRepository.class);
    private final AnfrageNotizRepository notizen = mock(AnfrageNotizRepository.class);
    private final ZugangDienstClient dienst = mock(ZugangDienstClient.class);
    private final AnfrageMailVersand mailVersand = mock(AnfrageMailVersand.class);
    private final WartendeZugangMails wartende = mock(WartendeZugangMails.class);
    private final Mitarbeiter verfasser = new Mitarbeiter();
    private Anfrage anfrage;
    private AnfrageZugangService service;

    @BeforeEach
    void setUp() {
        verfasser.setId(9L);
        anfrage = new Anfrage();
        anfrage.setId(42L);
        anfrage.setBauvorhaben("Demo-Zugang - Metallbau, 2 bis 5 Mitarbeiter");
        anfrage.setKundenEmails(new ArrayList<>(List.of(MAX, ERIKA)));
        Kunde kunde = new Kunde();
        kunde.setName("Max Mustermann");
        anfrage.setKunde(kunde);
        given(anfragen.findById(42L)).willReturn(Optional.of(anfrage));
        given(dienst.stand(anyList())).willReturn(new ZugangStand(Map.of()));
        given(mailVersand.versende(any(), any())).willReturn(true);
        service = mit("https://zugang.example.com");
    }

    private AnfrageZugangService mit(String adresse) {
        return new AnfrageZugangService(anfragen, new AnfrageZugangEinstellungen(adresse, "geheim", "demo-zugang", "Demo"),
                dienst, mailVersand, wartende, new ZugangNotizen(notizen), new ZugangVorgaenge());
    }

    private static AnfrageZugangDto.Zugang zugang(String email, LocalDate bis) {
        return new AnfrageZugangDto.Zugang(email, bis != null, bis, null);
    }

    private String notiz() {
        ArgumentCaptor<AnfrageNotiz> gespeichert = ArgumentCaptor.forClass(AnfrageNotiz.class);
        verify(notizen).save(gespeichert.capture());
        AnfrageNotiz notiz = gespeichert.getValue();
        assertThat(notiz.getAnfrage()).isSameAs(anfrage);
        assertThat(notiz.getMitarbeiter()).isSameAs(verfasser);
        assertThat(notiz.isNurFuerErsteller()).isFalse();
        // Die Handy-App bekommt sonst auch keine E-Mail-Adressen der Anfrage.
        assertThat(notiz.isMobileSichtbar()).isFalse();
        return notiz.getNotiz();
    }

    // --- Stand ---

    @Test
    void standJeAdresseInDerReihenfolgeDerAnfrage() {
        given(dienst.stand(List.of(MAX, ERIKA))).willReturn(new ZugangStand(Map.of("erika@example.com", BIS)));

        assertThat(service.stand(42L)).isEqualTo(new AnfrageZugangDto(true, "Demo", null,
                List.of(zugang(MAX, null), zugang(ERIKA, BIS)), null));
    }

    @Test
    void ohneEinrichtungOderStichwortUnsichtbarUndOhneAufruf() {
        AnfrageZugangDto unsichtbar = new AnfrageZugangDto(false, null, null, List.of(), null);

        assertThat(mit("").stand(42L)).isEqualTo(unsichtbar);
        anfrage.setBauvorhaben("Neubau Carport");
        assertThat(service.stand(42L)).isEqualTo(unsichtbar);
        verifyNoInteractions(dienst);
    }

    @Test
    void ohneAdresseSichtbarAberLeer() {
        anfrage.setKundenEmails(null);

        assertThat(service.stand(42L)).isEqualTo(new AnfrageZugangDto(true, "Demo", null, List.of(), null));
        verifyNoInteractions(dienst);
    }

    @Test
    void doppelteLeereUndUngueltigeAdressen() {
        anfrage.setKundenEmails(new ArrayList<>(Arrays.asList(" " + MAX + " ", "MAX@example.com", null, " ", "kein-at")));

        assertThat(service.stand(42L).zugaenge()).containsExactly(zugang(MAX, null), zugang("kein-at", null));
        verify(dienst).stand(List.of(MAX));
    }

    @Test
    void stoerungBeimStandIstKeinFehler() {
        given(dienst.stand(anyList())).willThrow(new ZugangDienstException("weg"));

        AnfrageZugangDto antwort = service.stand(42L);

        assertThat(antwort.sichtbar()).isTrue();
        assertThat(antwort.stoerung()).isNotBlank().doesNotContain("weg");
        assertThat(antwort.zugaenge()).containsExactly(zugang(MAX, null), zugang(ERIKA, null));
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, -1L, Long.MAX_VALUE})
    void unbekannteAnfrageGibt404(long id) {
        given(anfragen.findById(anyLong())).willReturn(Optional.empty());

        assertStatus(HttpStatus.NOT_FOUND, () -> service.stand(id));
        assertStatus(HttpStatus.NOT_FOUND, () -> service.freigeben(id, MAX, verfasser));
        assertStatus(HttpStatus.NOT_FOUND, () -> service.entziehen(id, MAX, verfasser));
        verifyNoInteractions(dienst);
    }

    // --- Freigeben ---

    @Test
    void freigebenSchaltetFreiSchicktDieMailUndSchreibtEineNotiz() {
        given(dienst.freigeben(MAX, "Max Mustermann")).willReturn(new ZugangFreigabe(BIS, MAIL));

        AnfrageZugangDto antwort = service.freigeben(42L, " MAX@Example.com ", verfasser);

        assertThat(antwort).isEqualTo(new AnfrageZugangDto(true, "Demo", null,
                List.of(zugang(MAX, BIS), zugang(ERIKA, null)), true));
        verify(mailVersand).versende(anfrage, new AnfrageMailVersand.Mail(MAX, "Dein Zugang", "<p>Hallo Max</p>")
                .mitZeitlimit(Duration.ofSeconds(20)));
        assertThat(notiz()).isEqualTo("Demo freigegeben für max@example.com bis 27.01.2027.");
    }

    @Test
    void schonFreiIstEineVerlaengerung() {
        given(dienst.stand(anyList())).willReturn(new ZugangStand(Map.of(MAX, LocalDate.of(2027, 1, 2))));
        given(dienst.freigeben(anyString(), anyString())).willReturn(new ZugangFreigabe(BIS, MAIL));

        assertThat(service.freigeben(42L, MAX, verfasser).zugaenge()).contains(zugang(MAX, BIS));

        assertThat(notiz()).isEqualTo("Demo verlängert für max@example.com bis 27.01.2027.");
    }

    @Test
    void ansprechpartnerGehtVorFirmennameUndOhneKundeBleibtDerNameLeer() {
        Kunde firma = mock(Kunde.class);
        given(firma.getName()).willReturn("Musterbau GmbH");
        given(firma.getAnsprechspartner()).willReturn("Erika Musterfrau");
        given(dienst.freigeben(anyString(), anyString())).willReturn(new ZugangFreigabe(BIS, null));
        anfrage.setKunde(firma);
        service.freigeben(42L, MAX, verfasser);
        verify(dienst).freigeben(MAX, "Erika Musterfrau");

        anfrage.setKunde(null);
        service.freigeben(42L, MAX, verfasser);
        verify(dienst).freigeben(MAX, "");
    }

    @Test
    void ohneMailInDerAntwortBleibtMailVerschicktLeer() {
        given(dienst.freigeben(anyString(), anyString())).willReturn(new ZugangFreigabe(BIS, null));

        assertThat(service.freigeben(42L, MAX, verfasser).mailVerschickt()).isNull();
        verifyNoInteractions(mailVersand);
    }

    /** Ein hängendes Postfach darf die Notiz nicht aufhalten. */
    @Test
    void notizStehtSchonVorDemMailversand() {
        given(dienst.freigeben(anyString(), anyString())).willReturn(new ZugangFreigabe(BIS, MAIL));

        service.freigeben(42L, MAX, verfasser);

        var reihenfolge = inOrder(notizen, mailVersand);
        reihenfolge.verify(notizen).save(any());
        reihenfolge.verify(mailVersand).versende(any(), any());
    }

    @Test
    void scheitertNurDieMailBleibtDerZugang() {
        given(dienst.freigeben(anyString(), anyString())).willReturn(new ZugangFreigabe(BIS, MAIL));
        given(mailVersand.versende(any(), any())).willReturn(false);

        AnfrageZugangDto antwort = service.freigeben(42L, MAX, verfasser);

        assertThat(antwort.mailVerschickt()).isFalse();
        assertThat(antwort.zugaenge()).contains(zugang(MAX, BIS));
        assertThat(notiz()).startsWith("Demo freigegeben");
    }

    @Test
    void fremdesHtmlWirdBereinigtUndDerBetreffBleibtEinzeilig() {
        given(dienst.freigeben(anyString(), anyString())).willReturn(new ZugangFreigabe(BIS, new ZugangFreigabe.Mail(
                "Zugang\r\nBcc: boese@example.com" + "x".repeat(500),
                "<p onclick=\"a()\">Hallo</p><script>alert(1)</script><a href=\"javascript:alert(1)\">x</a>", 0)));

        service.freigeben(42L, MAX, verfasser);

        ArgumentCaptor<AnfrageMailVersand.Mail> mail = ArgumentCaptor.forClass(AnfrageMailVersand.Mail.class);
        verify(mailVersand).versende(any(), mail.capture());
        assertThat(mail.getValue().betreff()).startsWith("Zugang").doesNotContain("\r", "\n").hasSizeLessThanOrEqualTo(200);
        assertThat(mail.getValue().html()).contains("<p>Hallo</p>").doesNotContain("script", "onclick", "javascript");
    }

    @Test
    void unbrauchbareMailWirdNichtVerschickt() {
        for (var mail : List.of(new ZugangFreigabe.Mail(" \n", "<p>Hallo</p>", 0), new ZugangFreigabe.Mail("Betreff", null, 5),
                new ZugangFreigabe.Mail("Betreff", "<script>alert(1)</script>", 0),
                new ZugangFreigabe.Mail("Betreff", "a".repeat(100_001), 5))) {
            given(dienst.freigeben(anyString(), anyString())).willReturn(new ZugangFreigabe(BIS, mail));

            assertThat(service.freigeben(42L, MAX, verfasser).mailVerschickt()).isFalse();
        }
        verifyNoInteractions(mailVersand);
    }

    @Test
    void lehntDerDienstAbGibtEs502OhneMailUndNotiz() {
        given(dienst.freigeben(anyString(), anyString())).willThrow(new ZugangDienstException("HTTP 500"));

        assertStatus(HttpStatus.BAD_GATEWAY, () -> service.freigeben(42L, MAX, verfasser),
                "Die Freigabe hat gerade nicht geklappt. Bitte in ein paar Minuten noch einmal versuchen.");
        verifyNoInteractions(mailVersand, notizen);
    }

    @Test
    void ohneStandWirdNichtsFreigegeben() {
        given(dienst.stand(anyList())).willThrow(new ZugangDienstException("weg"));

        assertStatus(HttpStatus.BAD_GATEWAY, () -> service.freigeben(42L, MAX, verfasser));
        verify(dienst, never()).freigeben(any(), any());
    }

    /** Die Freigabe steht schon; eine fehlende Notiz (z. B. Anfrage gerade gelöscht) macht daraus keinen Fehler. */
    @Test
    void scheiterndeNotizLaesstDieFreigabeGelten() {
        given(dienst.freigeben(anyString(), anyString())).willReturn(new ZugangFreigabe(BIS, MAIL));
        doThrow(new DataIntegrityViolationException("weg")).when(notizen).save(any());

        assertThat(service.freigeben(42L, MAX, verfasser).zugaenge()).contains(zugang(MAX, BIS));
    }

    // --- Mail erst später ---

    private static final ZugangFreigabe.Mail SPAETER = new ZugangFreigabe.Mail("Dein Zugang", "<p>Hallo Max</p><script>x</script>", 5);
    private static final Instant GEPLANT = Instant.parse("2026-12-28T10:05:00Z");

    @Test
    void mitVerzoegerungWirdDieBereinigteMailVorgemerktStattVerschickt() {
        given(dienst.freigeben(anyString(), anyString())).willReturn(new ZugangFreigabe(BIS, SPAETER));
        given(wartende.geplant(42L)).willReturn(Map.of(MAX, GEPLANT));

        AnfrageZugangDto antwort = service.freigeben(42L, MAX, verfasser);

        assertThat(antwort.mailVerschickt()).isNull();
        assertThat(antwort.zugaenge()).containsExactly(new AnfrageZugangDto.Zugang(MAX, true, BIS, GEPLANT), zugang(ERIKA, null));
        ArgumentCaptor<AnfrageMailVersand.Mail> mail = ArgumentCaptor.forClass(AnfrageMailVersand.Mail.class);
        verify(wartende).merke(eq(42L), eq(9L), mail.capture(), eq(Duration.ofMinutes(5)));
        assertThat(mail.getValue().empfaenger()).isEqualTo(MAX);
        assertThat(mail.getValue().html()).isEqualTo("<p>Hallo Max</p>");
        assertThat(notiz()).startsWith("Demo freigegeben");
        verifyNoInteractions(mailVersand);
    }

    @Test
    void laesstSichDieMailNichtVormerkenGiltSieAlsNichtVerschickt() {
        given(dienst.freigeben(anyString(), anyString())).willReturn(new ZugangFreigabe(BIS, SPAETER));
        doThrow(new DataIntegrityViolationException("weg")).when(wartende).merke(any(), any(), any(), any());

        AnfrageZugangDto antwort = service.freigeben(42L, MAX, verfasser);

        assertThat(antwort.mailVerschickt()).isFalse();
        assertThat(antwort.zugaenge()).contains(zugang(MAX, BIS));
    }

    @Test
    void sofortigeMailErsetztEineWartende() {
        given(dienst.freigeben(anyString(), anyString())).willReturn(new ZugangFreigabe(BIS, MAIL));

        service.freigeben(42L, MAX, verfasser);

        var reihenfolge = inOrder(wartende, mailVersand);
        reihenfolge.verify(wartende).loesche(42L, MAX);
        reihenfolge.verify(mailVersand).versende(any(), any());
    }

    /** Ein Dienst, der nur beim ersten Freigeben eine Mail mitgibt, soll sie beim Verlängern nicht verlieren. */
    @Test
    void ohneNeueMailBleibtDieWartendeStehen() {
        given(dienst.freigeben(anyString(), anyString())).willReturn(new ZugangFreigabe(BIS, null));

        service.freigeben(42L, MAX, verfasser);

        verify(wartende, never()).loesche(any(), any());
    }

    @Test
    void derStandNenntDieWartendeMailAuchBeiStoerung() {
        given(wartende.geplant(42L)).willReturn(Map.of("erika@example.com", GEPLANT));
        given(dienst.stand(anyList())).willThrow(new ZugangDienstException("weg"));

        assertThat(service.stand(42L).zugaenge()).containsExactly(zugang(MAX, null),
                new AnfrageZugangDto.Zugang(ERIKA, false, null, GEPLANT));
    }

    @Test
    void unlesbareWartelisteMachtAusDerFreigabeKeinenFehler(CapturedOutput log) {
        given(dienst.freigeben(anyString(), anyString())).willReturn(new ZugangFreigabe(BIS, SPAETER));
        given(wartende.geplant(42L)).willThrow(new IllegalStateException("Fehler bei max@example.com"));

        assertThat(service.freigeben(42L, MAX, verfasser).zugaenge()).containsExactly(zugang(MAX, BIS), zugang(ERIKA, null));

        assertThat(log).contains("Anfrage 42: Wartende Mails nicht lesbar (IllegalStateException)").doesNotContain(MAX);
    }

    /** Auch wenn der Dienst nicht antwortet: Er kann schon gesperrt haben. */
    @Test
    void entziehenLoeschtDieWartendeMailVorDemAufruf() {
        doThrow(new ZugangDienstException("keine Antwort")).when(dienst).entziehen(MAX);

        assertStatus(HttpStatus.BAD_GATEWAY, () -> service.entziehen(42L, MAX, verfasser));

        var reihenfolge = inOrder(wartende, dienst);
        reihenfolge.verify(wartende).loescheAlleAn(MAX);
        reihenfolge.verify(dienst).entziehen(MAX);
    }

    // --- Prüfungen für beide Knöpfe ---

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "fremd@example.com", "'; DROP TABLE anfrage; --", "<script>alert(1)</script>",
            "max@example.com,fremd@example.com"})
    void adresseAusserhalbDerAnfrageGibt400(String email) {
        assertUngueltig(email, "Diese E-Mail-Adresse steht nicht in der Anfrage.");
    }

    @Test
    void ueberlangeAdresseGibt400() {
        assertUngueltig("a".repeat(20_000) + "@example.com", "Diese E-Mail-Adresse steht nicht in der Anfrage.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"kein-at", "a b@example.com", "Max <max@example.com>", "max@example.com\nBcc: x@example.com"})
    void ungueltigeAdresseInDerAnfrageGibt400(String email) {
        anfrage.setKundenEmails(new ArrayList<>(List.of(email)));

        assertUngueltig(email, "Diese E-Mail-Adresse ist ungültig. Bitte zuerst in der Anfrage korrigieren.");
    }

    private void assertUngueltig(String email, String meldung) {
        assertThatThrownBy(() -> service.freigeben(42L, email, verfasser))
                .isInstanceOf(UngueltigeEingabeException.class).hasMessage(meldung);
        assertThatThrownBy(() -> service.entziehen(42L, email, verfasser))
                .isInstanceOf(UngueltigeEingabeException.class).hasMessage(meldung);
        verifyNoInteractions(dienst, notizen);
    }

    @Test
    void nichtEingerichtetOderOhneStichwortGibt409() {
        assertStatus(HttpStatus.CONFLICT, () -> mit(" ").freigeben(42L, MAX, verfasser));
        anfrage.setBauvorhaben(null);
        assertStatus(HttpStatus.CONFLICT, () -> service.freigeben(42L, MAX, verfasser));
        assertStatus(HttpStatus.CONFLICT, () -> service.entziehen(42L, MAX, verfasser));
        verifyNoInteractions(dienst);
    }

    // --- Entziehen ---

    @Test
    void entziehenNimmtDenZugangWegUndSchreibtEineNotiz() {
        given(dienst.stand(anyList())).willReturn(new ZugangStand(Map.of(MAX, BIS, "erika@example.com", BIS)));

        AnfrageZugangDto antwort = service.entziehen(42L, MAX, verfasser);

        verify(dienst).entziehen(MAX);
        assertThat(antwort).isEqualTo(new AnfrageZugangDto(true, "Demo", null,
                List.of(zugang(MAX, null), zugang(ERIKA, BIS)), null));
        assertThat(notiz()).isEqualTo("Demo entzogen für max@example.com.");
        verifyNoInteractions(mailVersand);
    }

    /** Zweiter Klick oder zweiter Mitarbeiter: kein Fehler, aber auch keine zweite Notiz. */
    @Test
    void entziehenOhneFreigabeSchreibtKeineNotiz() {
        assertThat(service.entziehen(42L, MAX, verfasser).zugaenge()).contains(zugang(MAX, null));

        verify(dienst).entziehen(MAX);
        verifyNoInteractions(notizen);
    }

    @Test
    void entziehenKlapptAuchOhneStand() {
        given(dienst.stand(anyList())).willThrow(new ZugangDienstException("weg"));

        AnfrageZugangDto antwort = service.entziehen(42L, MAX, verfasser);

        verify(dienst).entziehen(MAX);
        assertThat(antwort.stoerung()).isNotBlank();
        assertThat(notiz()).isEqualTo("Demo entzogen für max@example.com.");
    }

    @Test
    void entziehenMitStoerungGibt502() {
        given(dienst.stand(anyList())).willReturn(new ZugangStand(Map.of(MAX, BIS)));
        doThrow(new ZugangDienstException("HTTP 500")).when(dienst).entziehen(MAX);

        assertStatus(HttpStatus.BAD_GATEWAY, () -> service.entziehen(42L, MAX, verfasser),
                "Das Entziehen hat gerade nicht geklappt, der Zugang kann noch frei sein. "
                        + "Bitte in ein paar Minuten noch einmal versuchen.");
        verifyNoInteractions(notizen);
    }

    // --- Gleichzeitig ---

    @Test
    void entziehenWaehrendDesFreigebensGibt409() {
        given(dienst.freigeben(anyString(), anyString())).willAnswer(aufruf -> {
            assertStatus(HttpStatus.CONFLICT, () -> service.entziehen(42L, "MAX@example.com", verfasser), LAEUFT_SCHON);
            return new ZugangFreigabe(BIS, null);
        });

        assertThat(service.freigeben(42L, MAX, verfasser).zugaenge()).contains(zugang(MAX, BIS));
        verify(dienst, never()).entziehen(anyString());
    }

    @Test
    void freigebenWaehrendDesEntziehensGibt409AuchAusEinerAnderenAnfrage() {
        Anfrage zweite = new Anfrage();
        zweite.setId(43L);
        zweite.setBauvorhaben(anfrage.getBauvorhaben());
        zweite.setKundenEmails(new ArrayList<>(List.of("Max@Example.com")));
        given(anfragen.findById(43L)).willReturn(Optional.of(zweite));
        doAnswer(aufruf -> {
            assertStatus(HttpStatus.CONFLICT, () -> service.freigeben(43L, MAX, verfasser), LAEUFT_SCHON);
            return null;
        }).when(dienst).entziehen(MAX);

        service.entziehen(42L, MAX, verfasser);

        verify(dienst).entziehen(MAX);
        verify(dienst, never()).freigeben(anyString(), anyString());
    }

    @Test
    void andereAdresseLaeuftUnabhaengig() {
        given(dienst.freigeben(anyString(), anyString())).willAnswer(aufruf -> {
            service.entziehen(42L, ERIKA, verfasser);
            return new ZugangFreigabe(BIS, null);
        });

        service.freigeben(42L, MAX, verfasser);

        verify(dienst).entziehen(ERIKA);
    }

    private static void assertStatus(HttpStatus status, org.assertj.core.api.ThrowableAssert.ThrowingCallable aufruf) {
        assertStatus(status, aufruf, null);
    }

    private static void assertStatus(HttpStatus status, org.assertj.core.api.ThrowableAssert.ThrowingCallable aufruf,
            String meldung) {
        assertThatThrownBy(aufruf).isInstanceOfSatisfying(ResponseStatusException.class, fehler -> {
            assertThat(fehler.getStatusCode()).isEqualTo(status);
            assertThat(fehler.getReason()).isNotBlank();
            if (meldung != null) {
                assertThat(fehler.getReason()).isEqualTo(meldung);
            }
        });
    }
}
