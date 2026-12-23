package org.example.kalkulationsprogramm.service.leistungsdatum;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.example.kalkulationsprogramm.domain.AusgangsDokumentStand;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class LeistungszeitraumTest {

    private static final LocalDate ERSTER = LocalDate.of(2026, 12, 1);
    private static final LocalDate FUENFZEHNTER = LocalDate.of(2026, 12, 15);

    private static void assert400(ThrowingCallable aufruf, String meldung) {
        assertThatThrownBy(aufruf).isInstanceOfSatisfying(ResponseStatusException.class, e -> {
            assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(e.getReason()).isEqualTo(meldung);
        });
    }

    @Test
    @DisplayName("Nichts, ein Tag oder ein Zeitraum; Ende = Beginn wird zum einzelnen Tag")
    void gueltigeEingaben() {
        assertThat(Leistungszeitraum.geprueft(null, null)).isEqualTo(Leistungszeitraum.LEER);
        assertThat(Leistungszeitraum.geprueft(ERSTER, null)).isEqualTo(new Leistungszeitraum(ERSTER, null));
        assertThat(Leistungszeitraum.geprueft(ERSTER, FUENFZEHNTER))
                .isEqualTo(new Leistungszeitraum(ERSTER, FUENFZEHNTER));
        assertThat(Leistungszeitraum.geprueft(ERSTER, ERSTER)).isEqualTo(new Leistungszeitraum(ERSTER, null));
        LocalDate zukunft = LocalDate.now().plusYears(1);
        assertThat(Leistungszeitraum.geprueft(zukunft, null).von()).isEqualTo(zukunft);
    }

    @Test
    @DisplayName("Ende ohne Beginn und Ende vor Beginn: 400 mit verständlicher Meldung")
    void ungueltigeEingaben() {
        assert400(() -> Leistungszeitraum.geprueft(null, ERSTER), "Bitte auch den Beginn der Arbeiten eintragen.");
        assert400(() -> Leistungszeitraum.geprueft(FUENFZEHNTER, ERSTER),
                "Das Ende der Arbeiten liegt vor dem Beginn. Bitte die Daten prüfen.");
    }

    @Test
    @DisplayName("ISO-Texte aus dem Editor: leer heißt nichts eingetragen, nie das heutige Datum")
    void ausText() {
        assertThat(Leistungszeitraum.ausText(null, null)).isEqualTo(Leistungszeitraum.LEER);
        assertThat(Leistungszeitraum.ausText(" ", "")).isEqualTo(Leistungszeitraum.LEER);
        assertThat(Leistungszeitraum.ausText("2026-12-01", "2026-12-15"))
                .isEqualTo(new Leistungszeitraum(ERSTER, FUENFZEHNTER));
        assert400(() -> Leistungszeitraum.ausText("2026-12-15", "2026-12-01"),
                "Das Ende der Arbeiten liegt vor dem Beginn. Bitte die Daten prüfen.");
    }

    @ParameterizedTest
    @ValueSource(strings = { "15.12.2026", "2026-02-30", "'; DROP TABLE x; --", "<script>alert(1)</script>" })
    void unlesbaresDatumGibt400(String kaputt) {
        assert400(() -> Leistungszeitraum.ausText(kaputt, null),
                "Das Leistungsdatum ist ungültig. Bitte neu eintragen.");
    }

    @Test
    void textFuerPdfUndVerlauf() {
        assertThat(Leistungszeitraum.LEER.text()).isEmpty();
        assertThat(Leistungszeitraum.tag(FUENFZEHNTER).text()).isEqualTo("15.12.2026");
        assertThat(new Leistungszeitraum(ERSTER, FUENFZEHNTER).text()).isEqualTo("01.12.2026 bis 15.12.2026");
    }

    @Test
    void ersatztagNurWennNichtsEingetragenIst() {
        assertThat(Leistungszeitraum.LEER.oderTag(ERSTER)).isEqualTo(Leistungszeitraum.tag(ERSTER));
        assertThat(Leistungszeitraum.LEER.oderTag(null)).isEqualTo(Leistungszeitraum.LEER);
        assertThat(Leistungszeitraum.tag(FUENFZEHNTER).oderTag(ERSTER)).isEqualTo(Leistungszeitraum.tag(FUENFZEHNTER));
    }

    @Test
    @DisplayName("Dokument und Stand: lesen, setzen und löschen")
    void dokumentUndStand() {
        Leistungszeitraum zeitraum = new Leistungszeitraum(ERSTER, FUENFZEHNTER);
        AusgangsGeschaeftsDokument dokument = new AusgangsGeschaeftsDokument();
        AusgangsDokumentStand stand = new AusgangsDokumentStand();
        zeitraum.setzeAn(dokument);
        zeitraum.setzeAn(stand);
        assertThat(Leistungszeitraum.von(dokument)).isEqualTo(zeitraum);
        assertThat(Leistungszeitraum.von(stand)).isEqualTo(zeitraum);
        assertThat(zeitraum.istLeer()).isFalse();

        Leistungszeitraum.LEER.setzeAn(dokument);
        assertThat(dokument.getLeistungsdatum()).isNull();
        assertThat(dokument.getLeistungsdatumBis()).isNull();
        assertThat(Leistungszeitraum.von(dokument).istLeer()).isTrue();
    }
}
