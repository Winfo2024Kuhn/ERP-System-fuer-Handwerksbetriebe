package org.example.kalkulationsprogramm.service.kasse;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.KasseEinstellung;
import org.example.kalkulationsprogramm.repository.EhegattengehaltZahlungRepository;
import org.example.kalkulationsprogramm.repository.LohnBarausgabe;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Welche Monate des Ehegattengehalts noch auszuzahlen sind. Das Finanzamt erkennt es nur an, wenn es jeden Monat
 * fließt; deshalb erinnert das Programm, bis jemand den Monat erledigt.
 *
 * <p>Fällig ist jeder Monat ab dem Einschalten, dessen Stichtag erreicht ist, höchstens {@value #MONATE_ZURUECK} Monate
 * zurück. Erledigt ist er mit einer Überweisung oder einer gültigen Lohnbuchung aus der Kasse für diesen Monat; Barlohn
 * für jemand anderen zählt nicht. Eine stornierte Buchung macht ihn wieder offen.
 */
@Component
@RequiredArgsConstructor
public class EhegattengehaltFaelligkeit {

    private static final int MONATE_ZURUECK = 12;

    private final EhegattengehaltZahlungRepository zahlungen;
    private final Clock clock;

    /** Offene fällige Monate, ältester zuerst; leer, wenn das Ehegattengehalt ausgeschaltet ist. */
    public List<YearMonth> offeneMonate(KasseEinstellung einstellung) {
        if (einstellung == null || !einstellung.isEhegattengehaltAktiv()) {
            return List.of();
        }
        LocalDate heute = LocalDate.now(clock);
        YearMonth laufend = YearMonth.from(heute);
        YearMonth ab = einstellung.getEhegattengehaltErinnerungAb() == null ? laufend
                : YearMonth.parse(einstellung.getEhegattengehaltErinnerungAb());
        YearMonth frueheste = laufend.minusMonths(MONATE_ZURUECK);
        ab = ab.isBefore(frueheste) ? frueheste : ab;
        Set<YearMonth> erledigt = erledigteAb(ab);
        List<YearMonth> offen = new ArrayList<>();
        for (YearMonth monat = ab; !faelligAm(einstellung, monat).isAfter(heute); monat = monat.plusMonths(1)) {
            if (!erledigt.contains(monat)) {
                offen.add(monat);
            }
        }
        return offen;
    }

    public boolean istErledigt(YearMonth monat) {
        return erledigteAb(monat).contains(monat);
    }

    /** Stichtag des Monats aus den Kassen-Einstellungen. */
    public static LocalDate faelligAm(KasseEinstellung einstellung, YearMonth monat) {
        Integer tag = einstellung.getEhegattengehaltTag();
        return monat.atDay(tag == null ? 1 : tag);
    }

    private Set<YearMonth> erledigteAb(YearMonth ab) {
        Set<YearMonth> erledigt = new HashSet<>();
        zahlungen.findErledigteMonate(ab.toString()).forEach(m -> erledigt.add(YearMonth.parse(m)));
        // Buchungen der alten Automatik (vor V491) haben keinen Eintrag, dort zählt der Monat des Belegdatums.
        for (LohnBarausgabe lohn : zahlungen.findLohnBarausgaben(
                EhegattengehaltKonfiguration.LOHN_SACHKONTO_NUMMER, ab.atDay(1))) {
            if (lohn.fuerMonat() == null) {
                erledigt.add(YearMonth.from(lohn.datum()));
            }
        }
        return erledigt;
    }
}
