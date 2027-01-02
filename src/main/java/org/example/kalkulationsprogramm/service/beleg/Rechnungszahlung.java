package org.example.kalkulationsprogramm.service.beleg;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.service.kundenzahlung.KundenzahlungService;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Hält die Zahlung an der Kundenrechnung und ihren noch offenen Kassenbeleg beieinander (Issue #472): Wird der Beleg
 * korrigiert, zieht die Zahlung mit; wird er verworfen, ist die Rechnung wieder offen. Festgeschriebene Belege nimmt
 * nur das Storno zurück.
 */
@Component
@RequiredArgsConstructor
public class Rechnungszahlung {

    private final KundenzahlungService zahlungen;

    /** Was vom Beleg als Zahlung zählt, vor der Änderung festgehalten. */
    record Stand(boolean zahlt, LocalDate datum, BigDecimal betrag) {

        static Stand von(Beleg beleg) {
            return new Stand(beleg.getAusgangsrechnungId() != null && beleg.getStatus() != BelegStatus.VERWORFEN
                    && beleg.getBelegKategorie() == BelegKategorie.KASSE_EINNAHME,
                    beleg.getBelegDatum(), beleg.getBetragBrutto());
        }
    }

    /** @return Satz für den Verlauf des Belegs, leer ohne Änderung an der Rechnung */
    String gleicheAb(Beleg beleg, Stand vorher, Mitarbeiter bearbeiter) {
        Stand jetzt = Stand.von(beleg);
        if (vorher.zahlt() && !jetzt.zahlt()) {
            return zahlungen.nimmBarzahlungZurueck(beleg, bearbeiter, null).verlauf();
        }
        if (!jetzt.zahlt()) {
            return "";
        }
        if (!vorher.zahlt()) {
            return zahlungen.bucheBarErneut(beleg, bearbeiter)
                    ? "Kundenrechnung ID " + beleg.getAusgangsrechnungId() + ": wieder bezahlt" : "";
        }
        boolean neuesDatum = !Objects.equals(vorher.datum(), jetzt.datum());
        boolean neuerBetrag = vorher.betrag() == null || jetzt.betrag() == null
                ? vorher.betrag() != jetzt.betrag() : vorher.betrag().compareTo(jetzt.betrag()) != 0;
        return (neuesDatum || neuerBetrag) && zahlungen.zieheBarzahlungNach(beleg, neuesDatum, bearbeiter)
                ? "Kundenrechnung ID " + beleg.getAusgangsrechnungId() + ": Zahlung angepasst" : "";
    }
}
