package org.example.kalkulationsprogramm.service;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.*;
import org.example.kalkulationsprogramm.repository.*;
import org.example.kalkulationsprogramm.service.langzeitkrankmeldung.KrankheitstagZuordnung;
import org.example.kalkulationsprogramm.service.langzeitkrankmeldung.Krankheitsstunden;
import org.example.kalkulationsprogramm.service.langzeitkrankmeldung.KrankheitstageEintragen;
import org.example.kalkulationsprogramm.service.langzeitkrankmeldung.UrlaubBeiKrankheit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

/**
 * Service für Abwesenheiten (Urlaub, Krankheit, Fortbildung).
 * Ermöglicht direkte Buchung ohne Urlaubsantrag (für PC-Frontend).
 */
@Service
@RequiredArgsConstructor
public class AbwesenheitService {

    private final AbwesenheitRepository abwesenheitRepository;
    private final MitarbeiterRepository mitarbeiterRepository;
    private final ZeitkontoService zeitkontoService;
    private final FeiertagService feiertagService;
    private final MonatsSaldoService monatsSaldoService;
    private final GesamtsaldoRechner gesamtsaldoRechner;
    private final Krankheitsstunden krankheitsstunden;
    private final TagesSollService tagesSollService;
    private final KrankheitstagZuordnung krankheitstagZuordnung;
    private final UrlaubBeiKrankheit urlaubBeiKrankheit;
    private final KrankheitstageEintragen krankheitstageEintragen;
    private final MonatsSaldoSperre sperre;

    /**
     * Bucht eine Abwesenheit für einen Mitarbeiter an einem bestimmten Tag.
     * Prüft automatisch ob der Tag ein Arbeitstag ist und berechnet die Stunden.
     * Krankheit während einer langen Krankheit zählt gleich zu deren Phase.
     *
     * @param mitarbeiterId ID des Mitarbeiters
     * @param datum         Tag der Abwesenheit
     * @param typ           Typ der Abwesenheit (URLAUB, KRANKHEIT, etc.)
     * @param halberTag     true = nur 50% der Sollstunden
     * @return Die erstellte Abwesenheit
     * @throws IllegalArgumentException wenn Mitarbeiter nicht gefunden oder kein
     *                                  Arbeitstag
     */
    @Transactional
    public Abwesenheit bucheAbwesenheit(Long mitarbeiterId, LocalDate datum, AbwesenheitsTyp typ, boolean halberTag) {
        return bucheAbwesenheit(mitarbeiterId, datum, typ, halberTag, null);
    }

    @Transactional
    public Abwesenheit bucheAbwesenheit(Long mitarbeiterId, LocalDate datum, AbwesenheitsTyp typ, boolean halberTag, BigDecimal customStunden) {
        Mitarbeiter mitarbeiter = mitarbeiterRepository.findById(mitarbeiterId)
                .orElseThrow(() -> new IllegalArgumentException("Mitarbeiter nicht gefunden: " + mitarbeiterId));
        // Der stündliche Lauf der langen Krankheit trägt sonst gleichzeitig denselben Tag ein.
        sperre.sperreMitarbeiter(mitarbeiterId);

        // Prüfe ob Monat festgeschrieben ist
        if (monatsSaldoService.isMonatFestgeschrieben(mitarbeiterId, datum.getYear(), datum.getMonthValue())) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.CONFLICT,
                    "Dieser Monat ist bereits festgeschrieben. Bitte setzen Sie zuerst den Monatsabschluss zurück.");
        }

        // Prüfe ob bereits Abwesenheit für diesen Tag existiert
        if (abwesenheitRepository.existsByMitarbeiterIdAndDatumAndTyp(mitarbeiterId, datum, typ)) {
            throw new IllegalStateException("Für diesen Tag existiert bereits eine " + typ + "-Buchung");
        }

        if (abwesenheitRepository.existsByMitarbeiterIdAndDatumAndAutomatischTrue(mitarbeiterId, datum)) {
            throw new IllegalStateException("An diesem Tag ist schon Krankheit eingetragen.");
        }

        // Prüfe ob Feiertag
        if (feiertagService.istFeiertag(datum)) {
            throw new IllegalArgumentException("An Feiertagen kann keine Abwesenheit gebucht werden: " +
                    feiertagService.getFeiertagInfo(datum).map(Feiertag::getBezeichnung).orElse(datum.toString()));
        }

        // Hole Sollstunden für diesen Tag aus dem Zeitkonto (berücksichtigt eine
        // laufende Wiedereingliederung: dann zählt deren reduziertes Stufenplan-Soll).
        ZeitkontoVersion zeitkonto = zeitkontoService.versionAm(mitarbeiterId, datum)
                .orElseThrow(() -> new IllegalStateException(
                        "Für den " + datum + " ist noch keine Arbeitszeit hinterlegt. Bitte zuerst Arbeitszeit zuweisen."));
        BigDecimal sollStunden = tagesSollService.arbeitsSoll(mitarbeiterId, datum);

        // Prüfe ob Arbeitstag (Sollstunden > 0). Zwei fachlich verschiedene Gründe für
        // 0 Stunden: entweder ist es laut Zeitkonto grundsätzlich kein Arbeitstag
        // (Wochenende), oder eine laufende Wiedereingliederung sieht an diesem
        // regulären Arbeitstag gerade 0 Stunden vor. Das Büro braucht dafür zwei
        // unterscheidbare Meldungen statt einer irreführenden "Kein Arbeitstag"
        // an einem Tag, der laut Vertrag ein Arbeitstag ist.
        if (sollStunden.compareTo(BigDecimal.ZERO) <= 0) {
            String wochentag = datum.getDayOfWeek()
                    .getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.GERMAN);
            BigDecimal rohesSoll = zeitkonto.getSollstundenFuerTag(datum.getDayOfWeek().getValue());
            if (rohesSoll.compareTo(BigDecimal.ZERO) > 0) {
                throw new IllegalArgumentException("Keine Sollstunden am " + wochentag +
                        ": Die laufende Wiedereingliederung sieht an diesem Tag 0 Stunden vor");
            }
            throw new IllegalArgumentException("Kein Arbeitstag: Am " + wochentag +
                    " hat dieser Mitarbeiter keine Sollstunden");
        }

        // Bei individuellem Stundensatz (z. B. variabler Zeitausgleich) oder halbem Tag
        BigDecimal basisStunden;
        if (customStunden != null) {
            if (customStunden.compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException("Die Stunden müssen größer als 0 sein");
            }
            basisStunden = customStunden.setScale(2, RoundingMode.HALF_UP);
        } else {
            basisStunden = halberTag
                    ? sollStunden.divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP)
                    : sollStunden;
        }

        // KRANKHEIT: Bereits an diesem Tag gearbeitete Stunden vom Soll abziehen.
        // Szenario: Mitarbeiter arbeitet morgens, merkt dass es nicht geht, geht zum
        // Arzt und meldet sich krank. Dann füllt die Krankheit nur die Lücke bis zum
        // Soll auf (gearbeitet + Krankheit = Soll), statt zusätzlich Überstunden zu
        // erzeugen.
        BigDecimal gearbeiteteStunden = typ == AbwesenheitsTyp.KRANKHEIT
                ? krankheitsstunden.gearbeitet(mitarbeiterId, datum)
                : BigDecimal.ZERO;
        BigDecimal stundenZuBuchen = typ == AbwesenheitsTyp.KRANKHEIT
                ? Krankheitsstunden.bisZumSoll(basisStunden, gearbeiteteStunden)
                : basisStunden;

        // ZEITAUSGLEICH: Prüfe ob genügend Überstunden vorhanden
        if (typ == AbwesenheitsTyp.ZEITAUSGLEICH) {
            BigDecimal aktuellerSaldo = berechneAktuellenSaldo(mitarbeiterId);
            if (aktuellerSaldo.compareTo(stundenZuBuchen) < 0) {
                throw new IllegalStateException("Nicht genügend Überstunden für Zeitausgleich. " +
                        "Aktueller Saldo: " + aktuellerSaldo.setScale(1, RoundingMode.HALF_UP) + "h, " +
                        "benötigt: " + stundenZuBuchen.setScale(1, RoundingMode.HALF_UP) + "h");
            }
        }

        // Abwesenheit erstellen
        Abwesenheit abwesenheit = new Abwesenheit();
        abwesenheit.setMitarbeiter(mitarbeiter);
        abwesenheit.setDatum(datum);
        abwesenheit.setTyp(typ);
        abwesenheit.setStunden(stundenZuBuchen);
        if (typ == AbwesenheitsTyp.KRANKHEIT && gearbeiteteStunden.compareTo(BigDecimal.ZERO) > 0) {
            // Es wurde an diesem Tag bereits gearbeitet – Krankheit füllt nur die Lücke.
            // Echten gearbeiteten Wert verwenden (nicht aus dem geclampten Saldo zurückrechnen).
            abwesenheit.setNotiz(Krankheitsstunden.notiz(gearbeiteteStunden, null));
        } else if (customStunden != null) {
            abwesenheit.setNotiz(typ == AbwesenheitsTyp.ZEITAUSGLEICH ? "Zeitausgleich (" + customStunden.stripTrailingZeros().toPlainString() + " h)" : "Manuell gebucht (" + customStunden.stripTrailingZeros().toPlainString() + " h)");
        } else {
            abwesenheit.setNotiz(halberTag ? "Halber Tag (manuell gebucht)" : "Manuell gebucht");
        }

        krankheitstagZuordnung.ordneNeueZu(List.of(abwesenheit));
        Abwesenheit gespeichert = abwesenheitRepository.save(abwesenheit);

        // MonatsSaldo-Cache invalidieren
        monatsSaldoService.invalidiereFuerDatum(mitarbeiterId, datum);

        return gespeichert;
    }

    /**
     * Berechnet den aktuellen Stundensaldo eines Mitarbeiters bis heute
     * unter Einbeziehung aller Zeitbuchungen, Abwesenheiten, Feiertage und Korrekturbuchungen.
     * Positiv = Überstunden, Negativ = Fehlstunden.
     */
    private BigDecimal berechneAktuellenSaldo(Long mitarbeiterId) {
        return gesamtsaldoRechner.berechneGesamtsaldo(mitarbeiterId, LocalDate.now());
    }

    /**
     * Löscht eine Abwesenheit. War ein Krankheitstag vorher Urlaub (Attest), ist er danach wieder Urlaub, solange der
     * Antrag noch genehmigt ist. Gibt ein anderer Eintrag (Urlaub, Fortbildung …) einen Tag in einer langen Krankheit frei,
     * wird er Krankheitstag; ein gelöschter Krankheitstag bleibt gelöscht.
     */
    @Transactional
    public void loescheAbwesenheit(Long abwesenheitId) {
        abwesenheitRepository.findMitarbeiterId(abwesenheitId).ifPresent(sperre::sperreMitarbeiter);
        Abwesenheit abwesenheit = abwesenheitRepository.findById(abwesenheitId)
                .orElseThrow(() -> new IllegalArgumentException("Abwesenheit nicht gefunden: " + abwesenheitId));

        Long mitarbeiterId = abwesenheit.getMitarbeiter().getId();
        LocalDate datum = abwesenheit.getDatum();

        if (monatsSaldoService.isMonatFestgeschrieben(mitarbeiterId, datum.getYear(), datum.getMonthValue())) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.CONFLICT,
                    "Dieser Monat ist bereits festgeschrieben. Bitte setzen Sie zuerst den Monatsabschluss zurück.");
        }

        if (!urlaubBeiKrankheit.wiederUrlaub(abwesenheit)) {
            abwesenheitRepository.delete(abwesenheit);
            if (abwesenheit.getTyp() != AbwesenheitsTyp.KRANKHEIT) {
                krankheitstageEintragen.fuelleFreie(mitarbeiterId, java.util.Set.of(datum));
            }
        }

        // MonatsSaldo-Cache invalidieren
        monatsSaldoService.invalidiereFuerDatum(mitarbeiterId, datum);
    }

    /**
     * Gibt alle Abwesenheiten eines Mitarbeiters zurück.
     */
    public List<Abwesenheit> getAbwesenheitenByMitarbeiter(Long mitarbeiterId) {
        return abwesenheitRepository.findByMitarbeiterIdOrderByDatumDesc(mitarbeiterId);
    }

    /**
     * Gibt Abwesenheiten eines Mitarbeiters für einen Zeitraum zurück.
     */
    public List<Abwesenheit> getAbwesenheitenByMitarbeiterAndZeitraum(Long mitarbeiterId, LocalDate von,
            LocalDate bis) {
        return abwesenheitRepository.findByMitarbeiterIdAndDatumBetween(mitarbeiterId, von, bis);
    }
}
