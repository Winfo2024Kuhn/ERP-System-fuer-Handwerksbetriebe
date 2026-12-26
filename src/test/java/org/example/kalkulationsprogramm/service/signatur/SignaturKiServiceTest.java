package org.example.kalkulationsprogramm.service.signatur;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.dto.signatur.SignaturDaten;
import org.example.kalkulationsprogramm.dto.signatur.SignaturKiDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.service.ki.KiAnfrage;
import org.example.kalkulationsprogramm.service.ki.KiDienst;
import org.example.kalkulationsprogramm.service.ki.KiErgebnis;
import org.example.kalkulationsprogramm.service.ki.KiFaehigkeit;
import org.example.kalkulationsprogramm.service.ki.KiFunktion;
import org.example.kalkulationsprogramm.service.ki.KiNachricht;
import org.example.kalkulationsprogramm.service.ki.KiNichtVerfuegbar;
import org.example.kalkulationsprogramm.service.ki.KiZuordnung;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import tools.jackson.databind.json.JsonMapper;

class SignaturKiServiceTest {

    private static final String PNG = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==";
    private static final SignaturDaten DATEN = SignaturDaten.builder().vorlage("klassisch-foto").name("Max Mustermann")
            .firma("Mustermann Metallbau GmbH").telefon("01234 567890").mobil("0170 1234567").email("max@mustermann-metallbau.example")
            .website("www.mustermann-metallbau.example").adresse("Musterstraße 1, 12345 Musterstadt").slogan("Stahl mit Herz")
            .zusatz("HRB 12345 Amtsgericht Musterstadt\nUSt-IdNr. DE123456789").logoUrl(PNG).fotoUrl(PNG).bannerUrl(PNG)
            .social(new SignaturDaten.Social("mustermann.metallbau", "", "", "0170 1234567")).build();

    private static final String AUS = "Ausgeschaltet.";

    private final KiDienst ki = mock(KiDienst.class);
    private final SignaturKiService service = new SignaturKiService(ki);

    /** Letzte Nachricht an die KI: das maskierte HTML samt Wunsch. */
    private String anKi() {
        ArgumentCaptor<KiAnfrage> anfrage = ArgumentCaptor.forClass(KiAnfrage.class);
        verify(ki).sende(eq(KiFunktion.SIGNATUR_GESTALTEN), anfrage.capture());
        assertThat(anfrage.getValue().dateien()).isEmpty();
        return anfrage.getValue().nachrichten().stream().map(KiNachricht::text).collect(Collectors.joining("\n"));
    }

    private void kiAntwortet(UnaryOperator<String> html) {
        when(ki.sende(any(), any())).thenAnswer(inv -> {
            KiAnfrage a = inv.getArgument(1);
            String text = a.nachrichten().getLast().text();
            int von = text.indexOf("Signatur:\n") + 10;
            return ergebnis(JsonMapper.shared().writeValueAsString(
                    Map.of("html", html.apply(text.substring(von, text.indexOf("\n\nMein Wunsch:"))), "antwort", "Ich habe die Farbe geändert.")), false);
        });
    }

    private static KiErgebnis ergebnis(String text, boolean abgeschnitten) {
        return new KiErgebnis(text, abgeschnitten, null, "test");
    }

    private static SignaturKiDto.Anfrage wunsch(SignaturDaten daten) {
        return new SignaturKiDto.Anfrage("Mach den Namen größer", daten, List.of(), null);
    }

    @Test
    @DisplayName("An die KI gehen keine Namen, Nummern, Firmenangaben, Links oder Bilder – die Antwort bekommt sie zurück")
    void keineDatenAnDieKi() {
        String eigenes = "<p>{{NAME}}</p><p>Mustermann Metallbau GmbH, Musterstraße 1, 12345 Musterstadt</p>"
                + "<p>Büro 01234 / 99 88 77, buero@mustermann-metallbau.example, HRB 12345 Amtsgericht Musterstadt</p>"
                + "<a href=\"https://www.mustermann-metallbau.example/kontakt\">Kontakt</a>"
                + "<img src=\"" + PNG + "\" alt=\"Max Mustermann\" width=\"40\">";
        kiAntwortet(html -> html);

        SignaturKiDto.Antwort antwort = service.gestalte(wunsch(DATEN.toBuilder().vorlage("eigenes-html").eigenesHtml(eigenes).build()));

        assertThat(anKi()).contains("{{NAME}}").doesNotContain("Mustermann", "Musterstra", "99 88 77", "@mustermann", "12345",
                "DE123456789", "base64", "metallbau.example");
        assertThat(antwort.html()).isEqualTo(EigenesHtmlPruefung.pruefe(eigenes).html());
        assertThat(antwort.antwort()).isEqualTo("Ich habe die Farbe geändert.");
    }

    @ParameterizedTest
    @ValueSource(strings = { "klassisch-foto", "modern-balken", "kompakt", "banner", "schlicht" })
    @DisplayName("Ein fertiger Aufbau geht mit Platzhaltern an die KI, ohne echte Angaben")
    void fertigerAufbau(String vorlage) {
        kiAntwortet(html -> html);

        SignaturKiDto.Antwort antwort = service.gestalte(wunsch(DATEN.toBuilder().vorlage(vorlage).build()));

        assertThat(anKi()).contains("{{NAME}}", "data-wenn").doesNotContain("Mustermann", "mustermann", "567890", "1234567", "Musterstra", "Stahl mit Herz", "base64");
        assertThat(antwort.html()).isEqualTo(SignaturHtmlErzeuger.alsVorlage(DATEN.toBuilder().vorlage(vorlage).build()));
    }

    @Test
    @DisplayName("Antwort läuft durch dieselbe Bereinigung: Skript, fremdes Bild und erfundener Link fliegen raus")
    void antwortBereinigt() {
        kiAntwortet(html -> "<p onclick=\"x()\">{{NAME}}</p><script>alert(1)</script><img src=\"https://boese.example/pixel.png\">"
                + "<a href=\"https://boese.example/x\">hier</a><a href=\"javascript:alert(1)\">da</a><p>[[abcd-1]]</p>");

        SignaturKiDto.Antwort antwort = service.gestalte(wunsch(DATEN));

        assertThat(antwort.html()).contains("{{NAME}}").doesNotContain("script", "boese", "onclick", "<img");
        assertThat(antwort.hinweise()).anyMatch(h -> h.contains("Skripte")).contains(SignaturKiMaskierung.FREMDE_ADRESSE);
    }

    @Test
    @DisplayName("Eine Adresse aus dem Wunsch darf hinein")
    void adresseAusDemWunsch() {
        kiAntwortet(html -> "<p>{{NAME}}</p><a href=\"https://termin.example/buchen\">Termin</a>");

        SignaturKiDto.Antwort antwort = service.gestalte(
                new SignaturKiDto.Anfrage("Bitte einen Knopf zu termin.example/buchen", DATEN, null, null));

        assertThat(antwort.html()).contains("https://termin.example/buchen");
    }

    @Test
    @DisplayName("Im Antworttext stehen keine Marken; frühere Antworten gehen wieder maskiert an die KI")
    void antworttextOhneMarken() {
        String eigenes = "<p>{{NAME}} Mustermann Metallbau GmbH</p><a href=\"https://termin.example/x\">Termin</a>";
        when(ki.sende(any(), any())).thenAnswer(inv -> {
            String html = ((KiAnfrage) inv.getArgument(1)).nachrichten().getLast().text();
            String marke = html.substring(html.indexOf("[["), html.indexOf("]]") + 2);
            String link = html.substring(html.indexOf("https://marke-"), html.indexOf("\">Termin"));
            return ergebnis(JsonMapper.shared().writeValueAsString(Map.of("html", "<p>{{NAME}}</p>", "antwort",
                    marke + " ist jetzt größer, " + link + " bleibt.")), false);
        });
        SignaturKiDto.Runde frueher = new SignaturKiDto.Runde("größer", "Mustermann Metallbau GmbH ist jetzt größer.");

        SignaturKiDto.Antwort antwort = service.gestalte(new SignaturKiDto.Anfrage("Mach es größer",
                DATEN.toBuilder().vorlage("eigenes-html").eigenesHtml(eigenes).build(), List.of(frueher), null));

        assertThat(antwort.antwort()).isEqualTo("Mustermann Metallbau GmbH ist jetzt größer, https://termin.example/x bleibt.");
        assertThat(anKi()).doesNotContain("Metallbau");
    }

    @Test
    @DisplayName("Zu langes HTML wird abgelehnt, bevor die Maskierung läuft; eingebettete Bilder zählen nicht")
    void zuLang() {
        SignaturDaten lang = DATEN.toBuilder().vorlage("eigenes-html").eigenesHtml("<p>{{NAME}} " + "x".repeat(190_000) + "</p>").build();
        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> assertThatThrownBy(() -> service.gestalte(wunsch(lang)))
                .isInstanceOf(UngueltigeEingabeException.class).hasMessageContaining("zu lang für die KI"));
        verifyNoInteractions(ki);
        kiAntwortet(html -> html);
        String bild = "<p>{{NAME}}</p><img src=\"data:image/png;base64," + "AAAA".repeat(20_000) + "\">";
        assertThat(service.gestalte(wunsch(DATEN.toBuilder().vorlage("eigenes-html").eigenesHtml(bild).build())).html()).contains("AAAA");
    }

    @ParameterizedTest
    @ValueSource(strings = { "", "kein JSON", "[]", "{\"html\":\"<p>x</p>\"}", "{\"html\":5,\"antwort\":\"x\"}",
            "{\"html\":\"\",\"antwort\":\"x\"}", "{\"html\":\"<script>x</script>\",\"antwort\":\"x\"}" })
    @DisplayName("Unbrauchbare Antwort: 503 mit Meldung")
    void unbrauchbar(String text) {
        KiErgebnis e = ergebnis(text, false);
        when(ki.sende(any(), any())).thenReturn(e);
        erwarte503(SignaturKiService.FEHLGESCHLAGEN);
    }

    @Test
    @DisplayName("Abgeschnitten, abgeschaltet oder Fehler: 503")
    void nichtErreichbar() {
        KiErgebnis e = ergebnis("{\"html\":\"<p>x</p>\",\"antwort\":\"x\"}", true);
        when(ki.sende(any(), any())).thenReturn(e);
        erwarte503(SignaturKiService.FEHLGESCHLAGEN);
        when(ki.sende(any(), any())).thenThrow(new KiNichtVerfuegbar(KiFunktion.SIGNATUR_GESTALTEN, AUS));
        erwarte503(AUS);
        doThrow(new IllegalStateException("Netz")).when(ki).sende(any(), any());
        erwarte503(SignaturKiService.FEHLGESCHLAGEN);
    }

    private void erwarte503(String meldung) {
        assertThatThrownBy(() -> service.gestalte(wunsch(DATEN))).isInstanceOfSatisfying(ResponseStatusException.class, x -> {
            assertThat(x.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
            assertThat(x.getReason()).isEqualTo(meldung);
        });
    }

    @Test
    @DisplayName("Ungültiger Wunsch oder Verlauf: 400, die KI wird nicht gefragt")
    void ungueltig() {
        SignaturKiDto.Runde runde = new SignaturKiDto.Runde("größer", "Erledigt.");
        for (SignaturKiDto.Anfrage a : Arrays.asList(null, new SignaturKiDto.Anfrage(" ab ", DATEN, null, null),
                new SignaturKiDto.Anfrage("x".repeat(2001), DATEN, null, null), new SignaturKiDto.Anfrage("größer", null, null, null),
                new SignaturKiDto.Anfrage("größer", DATEN, Collections.nCopies(11, runde), null),
                new SignaturKiDto.Anfrage("größer", DATEN, Collections.singletonList(null), null))) {
            assertThatThrownBy(() -> service.gestalte(a)).isInstanceOf(UngueltigeEingabeException.class);
        }
        verifyNoInteractions(ki);
    }

    // ---------- Musterbilder ----------

    private static final byte[] PNG_KOPF = { (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4 };

    private static SignaturKiDto.Bild bild(String typ, byte[] daten) {
        return new SignaturKiDto.Bild("max-mustermann.png", "data:" + typ + ";base64," + Base64.getEncoder().encodeToString(daten));
    }

    private static SignaturKiDto.Anfrage mitBildern(SignaturKiDto.Bild... bilder) {
        return new SignaturKiDto.Anfrage("Mach es so wie auf dem Bild", DATEN, null, Arrays.asList(bilder));
    }

    private void zuordnung(KiZuordnung.Status status, String hinweis) {
        when(ki.zuordnung(KiFunktion.SIGNATUR_GESTALTEN))
                .thenReturn(new KiZuordnung(KiFunktion.SIGNATUR_GESTALTEN, status, null, null, hinweis));
    }

    private void bilderErlaubt(boolean erlaubt) {
        zuordnung(KiZuordnung.Status.AKTIV, null);
        when(ki.kann(KiFunktion.SIGNATUR_GESTALTEN, KiFaehigkeit.BILD)).thenReturn(erlaubt);
    }

    @Test
    @DisplayName("Musterbild geht mit dem am Inhalt erkannten Typ mit – ohne Dateiname, ohne Logo aus dem Entwurf")
    void musterbild() {
        bilderErlaubt(true);
        kiAntwortet(html -> html);

        service.gestalte(mitBildern(bild("image/jpeg", PNG_KOPF)));

        ArgumentCaptor<KiAnfrage> anfrage = ArgumentCaptor.forClass(KiAnfrage.class);
        verify(ki).sende(eq(KiFunktion.SIGNATUR_GESTALTEN), anfrage.capture());
        assertThat(anfrage.getValue().dateien()).singleElement().satisfies(d -> {
            assertThat(d.mimeType()).isEqualTo("image/png");
            assertThat(d.daten()).isEqualTo(PNG_KOPF);
        });
        assertThat(anfrage.getValue().nachrichten().getLast().text()).doesNotContain("max-mustermann", "Mustermann");
        assertThat(anfrage.getValue().systemAnweisung()).contains("Musterbilder", "nicht aus dem Bild");
    }

    @Test
    @DisplayName("Falscher Inhalt, kaputte Daten, zu groß, zu viele: 400, die KI wird nicht gefragt")
    void musterbildUngueltig() {
        bilderErlaubt(true);
        byte[] zuGross = Arrays.copyOf(PNG_KOPF, 5 * 1024 * 1024 + 1);
        byte[] fuenfMb = Arrays.copyOf(PNG_KOPF, 5 * 1024 * 1024);
        SignaturKiDto.Bild gut = bild("image/png", PNG_KOPF);

        erwarte400("PNG, JPG und WebP", mitBildern(bild("image/png", "<svg onload=alert(1)>".getBytes())));
        erwarte400("PNG, JPG und WebP", mitBildern(bild("image/png", "GIF89a123456".getBytes())));
        erwarte400("PNG, JPG und WebP", mitBildern(new SignaturKiDto.Bild("x", "https://boese.example/x.png")));
        erwarte400("PNG, JPG und WebP", mitBildern(new SignaturKiDto.Bild("x", "data:image/png;base64,%%%")));
        erwarte400("PNG, JPG und WebP", mitBildern(new SignaturKiDto.Bild("x", null)));
        erwarte400("PNG, JPG und WebP", mitBildern((SignaturKiDto.Bild) null));
        erwarte400("höchstens 5 MB", mitBildern(bild("image/png", zuGross)));
        erwarte400("höchstens 3 Bilder", mitBildern(gut, gut, gut, gut));
        erwarte400("zusammen", mitBildern(bild("image/png", fuenfMb), bild("image/png", fuenfMb), bild("image/png", fuenfMb)));
        verify(ki, never()).sende(any(), any());
    }

    private void erwarte400(String meldung, SignaturKiDto.Anfrage anfrage) {
        assertThatThrownBy(() -> service.gestalte(anfrage)).isInstanceOf(UngueltigeEingabeException.class).hasMessageContaining(meldung);
    }

    @Test
    @DisplayName("Kann die KI keine Bilder: 400, kein Wechsel zu einem anderen Anbieter; ist sie aus: 503")
    void musterbildOhneFaehigkeit() {
        bilderErlaubt(false);
        erwarte400("keine Bilder", mitBildern(bild("image/png", PNG_KOPF)));
        zuordnung(KiZuordnung.Status.AUS, AUS);
        assertThatThrownBy(() -> service.gestalte(mitBildern(bild("image/png", PNG_KOPF))))
                .isInstanceOfSatisfying(ResponseStatusException.class, x -> assertThat(x.getReason()).isEqualTo(AUS));
        verify(ki, never()).sende(any(), any());
    }

    @Test
    @DisplayName("Stand: KI aus, KI ohne Bilder, alles möglich")
    void stand() {
        zuordnung(KiZuordnung.Status.AUS, AUS);
        assertThat(service.stand()).isEqualTo(new SignaturKiDto.Stand(false, false, AUS));
        bilderErlaubt(false);
        assertThat(service.stand()).isEqualTo(new SignaturKiDto.Stand(true, false, SignaturKiService.KEINE_BILDER));
        bilderErlaubt(true);
        assertThat(service.stand()).isEqualTo(new SignaturKiDto.Stand(true, true, null));
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    @DisplayName("Weder Bild noch Dateiname noch Wunsch landen im Log")
    void nichtsImLog(CapturedOutput log) {
        bilderErlaubt(true);
        when(ki.sende(any(), any())).thenThrow(new IllegalStateException("max-mustermann.png iVBOR"));
        SignaturKiDto.Anfrage anfrage = mitBildern(bild("image/png", PNG_KOPF));

        assertThatThrownBy(() -> service.gestalte(anfrage)).isInstanceOf(ResponseStatusException.class);

        assertThat(log.getAll()).contains("IllegalStateException").doesNotContain("max-mustermann", "iVBOR", "wie auf dem Bild");
        assertThat(anfrage.bilder().toString()).doesNotContain("max-mustermann", "iVBOR");
    }
}
