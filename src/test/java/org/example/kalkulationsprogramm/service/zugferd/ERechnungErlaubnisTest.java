package org.example.kalkulationsprogramm.service.zugferd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Regel „E-Rechnung nur bei Rechnungen und nie aus einem Entwurf“. */
class ERechnungErlaubnisTest {

    private static final String NUR_RECHNUNGEN = "Eine E-Rechnung gibt es nur für Rechnungen, Gutschriften und "
            + "Stornos. Nimm bitte das normale PDF.";
    private static final String KEIN_ENTWURF = "Aus einem Entwurf lässt sich keine E-Rechnung erstellen. "
            + "Nimm bitte das normale PDF.";

    private static void assertAbgelehnt(String dokumentTyp, boolean alsEntwurf, String meldung) {
        ResponseStatusException e = catchThrowableOfType(ResponseStatusException.class,
                () -> ERechnungErlaubnis.pruefe(dokumentTyp, alsEntwurf));
        assertThat(e).as("%s", dokumentTyp).isNotNull();
        assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(e.getReason()).isEqualTo(meldung);
    }

    @ParameterizedTest
    @ValueSource(strings = { "RECHNUNG", "TEILRECHNUNG", "ABSCHLAGSRECHNUNG", "SCHLUSSRECHNUNG", "GUTSCHRIFT", "STORNO" })
    void erlaubteArten_aberNichtAlsEntwurf(String dokumentTyp) {
        assertThatCode(() -> ERechnungErlaubnis.pruefe(dokumentTyp, false)).doesNotThrowAnyException();
        assertAbgelehnt(dokumentTyp, true, KEIN_ENTWURF);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = { "ANGEBOT", "NACHTRAGSANGEBOT", "AUFTRAGSBESTAETIGUNG", "ZAHLUNGSERINNERUNG",
            "ERSTE_MAHNUNG", "ZWEITE_MAHNUNG", "rechnung", "RECHNUNG ", "UNBEKANNT", "'; DROP TABLE x; --",
            "<script>alert(1)</script>" })
    void verboteneUndUnbekannteArten(String dokumentTyp) {
        assertAbgelehnt(dokumentTyp, false, NUR_RECHNUNGEN);
    }

    @Test
    void beiEntwurfEinesAngebotsGewinntDieDokumentart() {
        assertAbgelehnt("ANGEBOT", true, NUR_RECHNUNGEN);
    }
}
