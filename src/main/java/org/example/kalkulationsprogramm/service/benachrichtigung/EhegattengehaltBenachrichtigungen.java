package org.example.kalkulationsprogramm.service.benachrichtigung;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.KasseEinstellung;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungEintragDto;
import org.example.kalkulationsprogramm.repository.KasseEinstellungRepository;
import org.example.kalkulationsprogramm.service.kasse.EhegattengehaltFaelligkeit;
import org.example.kalkulationsprogramm.service.kasse.EhegattengehaltKonfiguration;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Glocken-Quelle „Ehegattengehalt fällig“: je offenem Monat ein Eintrag mit Name und Monat, bis er unter „Kasse“
 * übergeben oder als überwiesen abgehakt ist ({@link EhegattengehaltFaelligkeit}). Lässt sich der Monat noch nicht
 * auszahlen, steht der Grund im Text. Kein Betrag: Die Glocke prüft das Leserecht der Kasse nicht. Läuft in der
 * Transaktion, die {@link BenachrichtigungService} je Quelle öffnet.
 */
@Component
@RequiredArgsConstructor
public class EhegattengehaltBenachrichtigungen {

    static final String TYP = "EHEGATTENGEHALT_FEHLT";
    private static final String TITEL = "Ehegattengehalt fällig";
    private static final String LINK = "/kasse";
    private static final DateTimeFormatter MONAT = DateTimeFormatter.ofPattern("LLLL yyyy", Locale.GERMAN);

    private final KasseEinstellungRepository kasseEinstellungRepository;
    private final EhegattengehaltFaelligkeit faelligkeit;
    private final EhegattengehaltKonfiguration konfiguration;

    record OffenerMonat(YearMonth monat, LocalDate faelligAm, String text) {
    }

    BenachrichtigungService.Quelle<?> faelligeMonate() {
        List<OffenerMonat> offen = kasseEinstellungRepository.findSingleton().map(this::offene).orElse(List.of());
        return BenachrichtigungService.Quelle.von(TYP, TITEL, "Wallet", LINK, offen,
                EhegattengehaltBenachrichtigungen::schluessel, EhegattengehaltBenachrichtigungen::eintrag, 3);
    }

    private List<OffenerMonat> offene(KasseEinstellung einstellung) {
        return faelligkeit.offeneMonate(einstellung).stream()
                .map(monat -> new OffenerMonat(monat, EhegattengehaltFaelligkeit.faelligAm(einstellung, monat),
                        text(einstellung, monat)))
                .toList();
    }

    private String text(KasseEinstellung einstellung, YearMonth monat) {
        EhegattengehaltKonfiguration.Pruefung pruefung = konfiguration.pruefe(einstellung, monat);
        return pruefung.kannBuchen()
                ? EhegattengehaltKonfiguration.name(pruefung.person()) + ", " + monat.format(MONAT)
                : EhegattengehaltKonfiguration.text(pruefung);
    }

    private static String schluessel(OffenerMonat m) {
        return TYP + ":" + m.monat();
    }

    private static BenachrichtigungEintragDto eintrag(OffenerMonat m) {
        return new BenachrichtigungEintragDto(schluessel(m), TYP, TITEL, m.text(),
                m.faelligAm().atStartOfDay().toString(), LINK);
    }
}
