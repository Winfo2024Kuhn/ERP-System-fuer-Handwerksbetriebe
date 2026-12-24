package org.example.kalkulationsprogramm.service.zugferd;

import java.util.Arrays;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Wann es eine E-Rechnung gibt (rein, ohne Spring): nur für Rechnungen, Gutschriften und Stornos
 * ({@link AusgangsGeschaeftsDokumentTyp#erlaubtERechnung()}) und nie aus einem Entwurf. Der
 * eingebettete Datensatz sieht immer echt aus, auch wenn auf dem PDF „Angebot“ oder „ENTWURF“ steht.
 */
public final class ERechnungErlaubnis {

    static final String NUR_FUER_RECHNUNGEN = "Eine E-Rechnung gibt es nur für Rechnungen, Gutschriften und Stornos. "
            + "Nimm bitte das normale PDF.";
    static final String NICHT_AUS_ENTWURF = "Aus einem Entwurf lässt sich keine E-Rechnung erstellen. "
            + "Nimm bitte das normale PDF.";

    private ERechnungErlaubnis() {
    }

    /**
     * @param dokumentTyp Dokumentart aus dem Editor; {@code null} oder unbekannt = nicht erlaubt
     * @param alsEntwurf  das PDF trägt ein Wasserzeichen (Entwurf oder Vorschau)
     * @throws ResponseStatusException 400 mit Meldung; die Dokumentart geht vor dem Entwurf
     */
    public static void pruefe(String dokumentTyp, boolean alsEntwurf) {
        if (!istErlaubt(dokumentTyp)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, NUR_FUER_RECHNUNGEN);
        }
        if (alsEntwurf) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, NICHT_AUS_ENTWURF);
        }
    }

    private static boolean istErlaubt(String dokumentTyp) {
        return Arrays.stream(AusgangsGeschaeftsDokumentTyp.values())
                .anyMatch(typ -> typ.erlaubtERechnung() && typ.name().equals(dokumentTyp));
    }
}
