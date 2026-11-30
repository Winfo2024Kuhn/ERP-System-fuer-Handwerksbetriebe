package org.example.kalkulationsprogramm.service.benachrichtigung;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.KasseEinstellung;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungEintragDto;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.KasseEinstellungRepository;
import org.example.kalkulationsprogramm.service.kasse.EhegattengehaltKonfiguration;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Glocken-Quelle „Ehegattengehalt nicht gebucht“: Das Finanzamt erkennt ein Ehegattengehalt nur
 * an, wenn es jeden Monat gezahlt wird. Gemeldet wird der laufende Monat, wenn die Automatik an
 * ist, ihr Stichtag erreicht ist und im Monat noch kein Lohn aus der Kasse auf das Lohnkonto
 * (4120) gebucht wurde – egal ob die Person fehlt, kein Monatslohn hinterlegt ist oder die
 * Buchung gescheitert ist (der Text nennt den Grund). Bucht jemand von Hand, verschwindet die
 * Meldung. Keine Beträge im Text. Läuft in der Transaktion, die {@link BenachrichtigungService}
 * je Quelle öffnet.
 */
@Component
@RequiredArgsConstructor
public class EhegattengehaltBenachrichtigungen {

    static final String TYP = "EHEGATTENGEHALT_FEHLT";
    private static final DateTimeFormatter SCHLUESSEL_MONAT = DateTimeFormatter.ofPattern("yyyy-MM");
    private static final DateTimeFormatter ANZEIGE_MONAT = DateTimeFormatter.ofPattern("MM/yyyy");

    private final KasseEinstellungRepository kasseEinstellungRepository;
    private final BelegRepository belegRepository;
    private final EhegattengehaltKonfiguration konfiguration;
    private final Clock clock;

    /** Ein fehlender Monat mit dem Text, der den Grund nennt. */
    record FehlenderMonat(YearMonth monat, String text) {
    }

    BenachrichtigungService.Quelle<?> fehlendeBuchung() {
        List<FehlenderMonat> fehlend = fehlenderMonat(LocalDate.now(clock));
        return BenachrichtigungService.Quelle.von(TYP, "Ehegattengehalt nicht gebucht", "Wallet", "/buchhaltung",
                fehlend, EhegattengehaltBenachrichtigungen::schluessel, EhegattengehaltBenachrichtigungen::eintrag, 1);
    }

    private List<FehlenderMonat> fehlenderMonat(LocalDate heute) {
        KasseEinstellung einstellung = kasseEinstellungRepository.findSingleton().orElse(null);
        if (einstellung == null || !einstellung.isEhegattengehaltAktiv()) {
            return List.of();
        }
        Integer stichtag = einstellung.getEhegattengehaltTag();
        if (stichtag != null && heute.getDayOfMonth() < stichtag) {
            return List.of();
        }
        YearMonth monat = YearMonth.from(heute);
        if (belegRepository.existsByBelegKategorieAndSachkonto_NummerAndBelegDatumBetween(BelegKategorie.KASSE_AUSGABE,
                EhegattengehaltKonfiguration.LOHN_SACHKONTO_NUMMER, monat.atDay(1), monat.atEndOfMonth())) {
            return List.of();
        }
        return List.of(new FehlenderMonat(monat, text(einstellung, monat)));
    }

    private String text(KasseEinstellung einstellung, YearMonth monat) {
        EhegattengehaltKonfiguration.Pruefung pruefung = konfiguration.pruefe(einstellung, monat);
        if (!pruefung.kannBuchen()) {
            return EhegattengehaltKonfiguration.text(pruefung);
        }
        String anzeige = monat.format(ANZEIGE_MONAT);
        // Die Automatik sperrt den Monat vor dem Buchen; ist er gesperrt und trotzdem nichts
        // gebucht, ist die Buchung gescheitert.
        if (monat.format(SCHLUESSEL_MONAT).equals(einstellung.getLetzteBuchungJahrmonat())) {
            return "Die automatische Buchung für " + anzeige + " hat nicht geklappt. Bitte im Kassenbuch von Hand buchen.";
        }
        return "Das Ehegattengehalt für " + anzeige + " ist noch nicht im Kassenbuch gebucht. "
                + "Bitte prüfen und bei Bedarf von Hand buchen.";
    }

    private static String schluessel(FehlenderMonat f) {
        return TYP + ":" + f.monat().format(SCHLUESSEL_MONAT);
    }

    private static BenachrichtigungEintragDto eintrag(FehlenderMonat f) {
        return new BenachrichtigungEintragDto(schluessel(f), TYP,
                "Ehegattengehalt " + f.monat().format(ANZEIGE_MONAT) + " fehlt", f.text(),
                f.monat().atDay(1).atStartOfDay().toString(), "/buchhaltung");
    }
}
