package org.example.kalkulationsprogramm.service.zeiterfassung;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Month;
import java.time.format.TextStyle;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Abwesenheit;
import org.example.kalkulationsprogramm.domain.AbwesenheitsTyp;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MonatsSaldo;
import org.example.kalkulationsprogramm.repository.AbwesenheitRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.service.MonatsSaldoService;
import org.example.kalkulationsprogramm.service.Urlaubskonto;
import org.example.kalkulationsprogramm.service.UrlaubskontoService;
import org.example.kalkulationsprogramm.service.UrlaubsverfallService;
import org.example.kalkulationsprogramm.service.ZeitkontoService;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Saldo für die Handy-App ({@code /api/zeiterfassung/mein/saldo}) und das Büro
 * ({@code /api/zeitverwaltung/mitarbeiter/{id}/saldo}): Urlaubskonto, Monat (Soll, Ist, Plus/Minus) und Gesamtsaldo
 * ({@link HandyGesamtsaldo}), dazu die Warnung vor verfallendem Resturlaub. Die Geschäftsführung bekommt nur Ist
 * und genommenen Urlaub, kein Soll und keinen Gesamtsaldo. Unbekannte Mitarbeiter: {@code {"error": …}}.
 */
@Service
@RequiredArgsConstructor
public class ZeiterfassungSaldoService {

    private final AnmeldeCodes anmeldeCodes;
    private final MitarbeiterRepository mitarbeiterRepository;
    private final AbwesenheitRepository abwesenheitRepository;
    private final ZeitkontoService zeitkontoService;
    private final MonatsSaldoService monatsSaldoService;
    private final UrlaubskontoService urlaubskontoService;
    private final UrlaubsverfallService urlaubsverfallService;
    private final HandyGesamtsaldo gesamtsaldo;

    /**
     * Saldo des angemeldeten Mitarbeiters.
     *
     * @param gesamtBisHeute wenn true, wird der Gesamtsaldo immer bis heute berechnet (Handy-App)
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getSaldo(String token, Integer jahr, Integer monat, Boolean gesamtBisHeute) {
        return berechneSaldo(anmeldeCodes.findeAktiven(token), jahr, monat, gesamtBisHeute);
    }

    /**
     * Saldo für das Büro: über die Mitarbeiter-ID statt über dessen Anmelde-Code, damit das Büro keine
     * fremden Codes braucht. Wie in der App nur für aktive Mitarbeiter.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getSaldoFuerMitarbeiter(Long mitarbeiterId, Integer jahr) {
        return berechneSaldo(mitarbeiterRepository.findById(mitarbeiterId)
                .filter(m -> Boolean.TRUE.equals(m.getAktiv())), jahr, null, null);
    }

    /**
     * Warnung, falls Resturlaub bald verfällt (1. Dezember bis 31. Januar), sonst eine leere Antwort.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getUrlaubsverfallWarnung(String token) {
        return urlaubsverfallService.pruefeVerfallWarnungByToken(token).orElse(Collections.emptyMap());
    }

    private Map<String, Object> berechneSaldo(Optional<Mitarbeiter> mitarbeiterOpt, Integer jahr, Integer monat,
            Boolean gesamtBisHeute) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (mitarbeiterOpt.isEmpty()) {
            result.put("error", "Mitarbeiter nicht gefunden");
            return result;
        }

        Mitarbeiter mitarbeiter = mitarbeiterOpt.get();
        ZeitkontoStatus.fuegeHinzu(result, mitarbeiter, zeitkontoService.versionAm(mitarbeiter.getId(), LocalDate.now()));
        int currentYear = (jahr != null) ? jahr : LocalDate.now().getYear();
        int currentMonth = (monat != null) ? monat : LocalDate.now().getMonthValue();
        boolean istGf = Boolean.TRUE.equals(mitarbeiter.getIstGeschaeftsfuehrer());

        result.put("urlaub", urlaub(mitarbeiter, currentYear, istGf));
        result.put("monat", monat(mitarbeiter, currentYear, currentMonth, istGf));
        if (!istGf) {
            result.put("gesamt", gesamtsaldo.berechne(mitarbeiter, currentYear, gesamtBisHeute));
        }
        result.put("mitarbeiterName", mitarbeiter.getVorname() + " " + mitarbeiter.getNachname());
        result.put("jahr", currentYear);
        return result;
    }

    /**
     * Urlaubskonto inkl. Resturlaub aus dem Vorjahr – gleiche Rechnung wie bei der Antragsprüfung
     * ({@link UrlaubskontoService}): halbe Tage zählen 0,5, der Vorjahresrest wird zuerst verbraucht und verfällt
     * nach dem Stichtag. Dazu Krankheits- und Fortbildungstage des Jahres.
     */
    private Map<String, Object> urlaub(Mitarbeiter mitarbeiter, int jahr, boolean istGf) {
        List<Abwesenheit> abwesenheitenImJahr = abwesenheitRepository.findByMitarbeiterIdAndDatumBetween(
                mitarbeiter.getId(), LocalDate.of(jahr, 1, 1), LocalDate.of(jahr, 12, 31));
        Urlaubskonto konto = urlaubskontoService.berechne(mitarbeiter, jahr, abwesenheitenImJahr);
        long krankheitsTage = abwesenheitenImJahr.stream().filter(a -> a.getTyp() == AbwesenheitsTyp.KRANKHEIT).count();
        long fortbildungsTage = abwesenheitenImJahr.stream().filter(a -> a.getTyp() == AbwesenheitsTyp.FORTBILDUNG).count();

        Map<String, Object> urlaub = new LinkedHashMap<>();
        if (!istGf) {
            urlaub.put("jahresanspruch", konto.jahresanspruch());
            urlaub.put("genommen", konto.genommen());
            urlaub.put("geplant", konto.geplant());
            urlaub.put("korrektur", konto.korrektur());
            urlaub.put("verbleibend", konto.verbleibend());
            urlaub.put("uebertragVorjahr", konto.uebertrag());
            urlaub.put("ausVorjahrOffen", konto.ausVorjahrOffen());
            urlaub.put("verfallen", konto.verfallen());
            urlaub.put("verfallsdatum", konto.verfallsdatum() != null ? konto.verfallsdatum().toString() : null);
            // Warum der Anspruch so hoch ist (Eintrittsjahr, gesetzlicher Mindesturlaub) – für den Hinweis daneben.
            urlaub.put("anspruchArt", urlaubskontoService.anspruch(mitarbeiter, jahr).art().name());
            urlaub.put("eintrittsdatum", mitarbeiter.getEintrittsdatum() != null
                    ? mitarbeiter.getEintrittsdatum().toString() : null);
        } else {
            urlaub.put("genommen", konto.genommen());
            urlaub.put("geplant", konto.geplant());
        }
        urlaub.put("krankheitsTage", krankheitsTage);
        urlaub.put("fortbildungsTage", fortbildungsTage);
        return urlaub;
    }

    /** Ausgewählter Monat aus dem MonatsSaldo-Cache; Soll und Plus/Minus nicht für die Geschäftsführung. */
    private Map<String, Object> monat(Mitarbeiter mitarbeiter, int jahr, int monat, boolean istGf) {
        MonatsSaldo monatsSaldo = monatsSaldoService.getOrBerechne(mitarbeiter.getId(), jahr, monat);
        Map<String, Object> monatData = new LinkedHashMap<>();
        monatData.put("name", Month.of(monat).getDisplayName(TextStyle.FULL, Locale.GERMAN));
        monatData.put("monatNummer", monat);
        monatData.put("istStunden", istGf ? monatsSaldo.getIstStunden() : monatsSaldo.getGesamtIst());
        if (!istGf) {
            BigDecimal sollStundenMonat = monatsSaldo.getSollStunden();
            monatData.put("sollStunden", sollStundenMonat);
            monatData.put("differenz", monatsSaldo.getGesamtIst().subtract(sollStundenMonat));
            monatData.put("festgeschrieben", Boolean.TRUE.equals(monatsSaldo.getFestgeschrieben()));
        }
        return monatData;
    }
}
