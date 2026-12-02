package org.example.kalkulationsprogramm.service.zeitbericht;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Feiertag;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.service.FeiertagService;
import org.example.kalkulationsprogramm.service.Urlaubskonto;
import org.example.kalkulationsprogramm.service.UrlaubskontoService;
import org.example.kalkulationsprogramm.service.zeitbericht.MitarbeiterBerichtDaten.Korrektur;
import org.example.kalkulationsprogramm.service.zeitbericht.MitarbeiterBerichtDaten.UrlaubVorher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Stellt den Stundenzettel je Mitarbeiter für einen Zeitraum zusammen: Tage ({@link MitarbeiterBerichtTage}),
 * Stundenkonto-Stand vorher und Korrekturen ({@link MitarbeiterBerichtStundenkonto}) und das Urlaubskonto.
 *
 * <p>Der Bericht endet spätestens gestern (laut {@link Clock}), denn für heute und spätere Tage fehlen die
 * Stunden noch und stünden sonst als Minusstunden da ({@link BerichtEingaben#berichtsEnde}). Das Urlaubskonto
 * gilt für das Jahr dieses effektiven Endes.
 */
@Service
@RequiredArgsConstructor
public class MitarbeiterBerichtService {

    private final MitarbeiterRepository mitarbeiterRepository;
    private final FeiertagService feiertagService;
    private final MitarbeiterBerichtTage berichtTage;
    private final MitarbeiterBerichtStundenkonto berichtStundenkonto;
    private final UrlaubskontoService urlaubskontoService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public MitarbeiterBerichte erstelle(List<Long> mitarbeiterIds, LocalDate von, LocalDate gewaehltesEnde) {
        List<Long> auswahl = BerichtEingaben.mitarbeiterIds(mitarbeiterIds, true);
        LocalDate bis = BerichtEingaben.berichtsEnde(von, gewaehltesEnde, LocalDate.now(clock));
        Map<LocalDate, String> feiertage = feiertagService.getFeiertageZwischen(von, bis).stream()
                .collect(Collectors.toMap(Feiertag::getDatum, Feiertag::getBezeichnung, (a, b) -> a));
        List<MitarbeiterBerichtDaten> berichte = new ArrayList<>();
        for (Long id : auswahl) {
            Mitarbeiter mitarbeiter = mitarbeiterRepository.findById(id).orElseThrow(
                    () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Diesen Mitarbeiter gibt es nicht mehr."));
            berichte.add(bericht(mitarbeiter, von, bis, feiertage));
        }
        return new MitarbeiterBerichte(von, bis, berichte);
    }

    private MitarbeiterBerichtDaten bericht(Mitarbeiter mitarbeiter, LocalDate von, LocalDate bis,
            Map<LocalDate, String> feiertage) {
        Long id = mitarbeiter.getId();
        int urlaubsjahr = bis.getYear();
        // „Monat für Monat“ braucht Urlaub und Korrekturen ab Jahresbeginn; sonst reicht der Zeitraum.
        boolean mitMonaten = !YearMonth.from(von).equals(YearMonth.from(bis));
        LocalDate jahresbeginn = LocalDate.of(urlaubsjahr, 1, 1);
        LocalDate korrekturenAb = mitMonaten && von.isAfter(jahresbeginn) ? jahresbeginn : von;
        List<Korrektur> korrekturen = berichtStundenkonto.korrekturen(id, korrekturenAb, bis);
        List<Korrektur> imZeitraum = korrekturen.stream().filter(k -> !k.datum().isBefore(von)).toList();
        UrlaubVorher urlaubVorher = mitMonaten
                ? new UrlaubVorher(berichtTage.urlaubstageVorher(mitarbeiter, urlaubsjahr, von),
                        MitarbeiterBerichtDaten.summe(korrekturen.stream()
                                .filter(k -> !k.istStunden() && k.datum().isBefore(von))
                                .map(Korrektur::wert)))
                : UrlaubVorher.KEINER;
        Urlaubskonto urlaub = urlaubskontoService.berechne(mitarbeiter, urlaubsjahr);
        // Geschäftsführer führen kein Stundenkonto – der Bericht lässt diesen Teil weg.
        boolean geschaeftsfuehrer = Boolean.TRUE.equals(mitarbeiter.getIstGeschaeftsfuehrer());
        return new MitarbeiterBerichtDaten(name(mitarbeiter), von, bis,
                berichtTage.tage(mitarbeiter, von, bis, feiertage), imZeitraum,
                geschaeftsfuehrer ? BigDecimal.ZERO : berichtStundenkonto.standVorher(id, von), urlaub,
                urlaubVorher, geschaeftsfuehrer);
    }

    private static String name(Mitarbeiter m) {
        String name = Stream.of(m.getVorname(), m.getNachname())
                .filter(t -> t != null && !t.isBlank()).map(String::trim).collect(Collectors.joining(" "));
        return name.isEmpty() ? "Mitarbeiter " + m.getId() : name;
    }
}
