package org.example.kalkulationsprogramm.service.benachrichtigung;

import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.example.kalkulationsprogramm.config.TelefonKonfiguration;
import org.example.kalkulationsprogramm.domain.Langzeitkrankmeldung;
import org.example.kalkulationsprogramm.domain.LangzeitkrankmeldungStatus;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungEintragDto;
import org.example.kalkulationsprogramm.dto.Langzeitkrankmeldung.KrankheitVorschlagDto;
import org.example.kalkulationsprogramm.dto.Langzeitkrankmeldung.UrlaubInKrankheitDto;
import org.example.kalkulationsprogramm.repository.LangzeitkrankmeldungRepository;
import org.example.kalkulationsprogramm.service.langzeitkrankmeldung.KrankheitVorschlaege;
import org.example.kalkulationsprogramm.service.langzeitkrankmeldung.PhasenVerlauf;
import org.example.kalkulationsprogramm.service.langzeitkrankmeldung.UrlaubBeiKrankheit;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Glocke der Admins: der nächste Schritt je langer Krankheit. Alles kommt aus dem Stand der Datenbank und verschwindet bei
 * allen Admins, sobald einer den Schritt erledigt hat. Gesundheitsdaten: nur hier, nie als Push oder E-Mail.
 */
@Component
@RequiredArgsConstructor
public class LangeKrankheitBenachrichtigungen {

    static final String TYP = "LANGE_KRANKHEIT";
    static final String VIER_WOCHEN = "LK_VIER_WOCHEN";
    static final String LOHNFORTZAHLUNG_ENDET = "LK_LOHNFORTZAHLUNG_ENDET";
    static final String UMSTELLEN = "LK_UMSTELLEN";
    static final String URLAUB = "LK_URLAUB";
    static final String GESPRAECH = "LK_GESPRAECH";
    private static final String SEITE = "/langzeitkrankmeldungen";
    private static final int ANZEIGE_LIMIT = 5;
    private static final int VORLAUF_TAGE = 7;
    private static final DateTimeFormatter TAG = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private final LangzeitkrankmeldungRepository meldungen;
    private final KrankheitVorschlaege vorschlaege;
    private final UrlaubBeiKrankheit urlaub;
    private final Clock clock;

    BenachrichtigungService.Quelle<BenachrichtigungEintragDto> langeKrankheiten() {
        LocalDate heute = LocalDate.now(clock.withZone(TelefonKonfiguration.ZEITZONE));
        List<Langzeitkrankmeldung> laufende = meldungen.findMitPhasen(Set.of(LangzeitkrankmeldungStatus.LAUFEND));
        Map<Long, UrlaubInKrankheitDto> wartetAufAttest = urlaub.wartetAufAttest(laufende);
        List<BenachrichtigungEintragDto> eintraege = new ArrayList<>();
        for (Langzeitkrankmeldung m : laufende) {
            lohnfortzahlung(m, heute, eintraege);
            UrlaubInKrankheitDto tage = wartetAufAttest.get(m.getId());
            if (tage != null) {
                eintraege.add(eintrag(URLAUB, m, ":" + tage.von(), "Urlaub in der Krankheit: " + name(m), (tage.tage() == 1
                        ? "1 Urlaubstag (" + TAG.format(tage.von()) + ")"
                        : tage.tage() + " Urlaubstage (" + TAG.format(tage.von()) + " bis " + TAG.format(tage.bis()) + ")")
                        + ". Liegt ein Attest vor?", tage.von()));
            }
            if (PhasenVerlauf.bemFaellig(m, heute)) {
                eintraege.add(eintrag(GESPRAECH, m, "", "Gespräch zur Rückkehr anbieten: " + name(m), "Seit über sechs Wochen krank.",
                        m.getBeginn().plusDays(42)));
            }
        }
        vorschlaege.liste().forEach(v -> eintraege.add(vierWochen(v)));
        eintraege.sort(java.util.Comparator.comparing(BenachrichtigungEintragDto::timestamp).reversed());
        return BenachrichtigungService.Quelle.von(TYP, "Lange Krankheit", "Stethoscope", SEITE, eintraege,
                BenachrichtigungEintragDto::id, e -> e, ANZEIGE_LIMIT);
    }

    private static void lohnfortzahlung(Langzeitkrankmeldung m, LocalDate heute, List<BenachrichtigungEintragDto> eintraege) {
        LocalDate bis = m.getLohnfortzahlungBis();
        if (PhasenVerlauf.umstellungFaellig(m, heute)) {
            eintraege.add(eintrag(UMSTELLEN, m, ":" + bis, "Auf Krankengeld umstellen: " + name(m),
                    "Der Betrieb hat bis " + TAG.format(bis) + " Lohn gezahlt.", bis.plusDays(1)));
        } else if (PhasenVerlauf.nurLohnfortzahlung(m) && !heute.isAfter(bis) && !heute.isBefore(bis.minusDays(VORLAUF_TAGE))) {
            eintraege.add(eintrag(LOHNFORTZAHLUNG_ENDET, m, ":" + bis, "Lohnfortzahlung endet bald: " + name(m),
                    "Der Betrieb zahlt noch bis " + TAG.format(bis) + " Lohn, danach die Krankenkasse.", bis.minusDays(VORLAUF_TAGE)));
        }
    }

    private static BenachrichtigungEintragDto vierWochen(KrankheitVorschlagDto v) {
        return new BenachrichtigungEintragDto(VIER_WOCHEN + ":" + v.mitarbeiterId() + ":" + v.beginn(), VIER_WOCHEN,
                v.mitarbeiterName() + " ist seit vier Wochen krank",
                "Krank seit " + TAG.format(v.beginn()) + ". Als lange Krankheit eintragen?", v.beginn().plusDays(27).toString(),
                SEITE + "?neu=1&mitarbeiterId=" + v.mitarbeiterId() + "&beginn=" + v.beginn());
    }

    private static BenachrichtigungEintragDto eintrag(String art, Langzeitkrankmeldung m, String zusatz, String titel, String text, LocalDate seit) {
        return new BenachrichtigungEintragDto(art + ":" + m.getId() + zusatz, art, titel, text, seit.toString(),
                SEITE + "?meldungId=" + m.getId());
    }

    private static String name(Langzeitkrankmeldung m) {
        return m.getMitarbeiter().getVorname() + " " + m.getMitarbeiter().getNachname();
    }
}
