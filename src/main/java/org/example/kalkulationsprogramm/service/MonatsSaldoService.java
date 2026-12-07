package org.example.kalkulationsprogramm.service;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MonatsSaldo;
import org.example.kalkulationsprogramm.repository.MonatsSaldoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.Optional;

/**
 * Service für die monatliche Saldo-Zwischenspeicherung (Cache lesen, schreiben, invalidieren).
 *
 * Caching-Strategie:
 * - Abgeschlossene Monate werden berechnet und in der DB zwischengespeichert.
 * - Bei Datenänderungen (Buchungen, Abwesenheiten, Korrekturen) wird der
 *   betroffene Monat invalidiert und bei der nächsten Abfrage neu berechnet.
 * - Der aktuelle (laufende) Monat wird IMMER live berechnet, nie gecached.
 * - Festgeschriebene Monate (Monatsabschluss, {@link MonatsabschlussService}) werden nie neu gerechnet.
 *
 * Gerechnet wird in {@link MonatsSaldoBerechnung}, der Gesamtsaldo über mehrere Monate in
 * {@link GesamtsaldoRechner}. Cache-Schreiben und Invalidierung sperren den Mitarbeiter über
 * {@link MonatsSaldoSperre} – dieselbe Sperre wie der Monatsabschluss.
 *
 * Rechtliche Sicherheit:
 * - Der Cache ist ausschließlich ein Performance-Mechanismus.
 * - Alle Quelldaten (Zeitbuchung, Abwesenheit, ZeitkontoKorrektur) bleiben
 *   unverändert mit ihrem vollständigen Audit-Trail bestehen.
 * - Bei Invalidierung wird sofort sauber aus den Quelldaten neu berechnet.
 */
@Service
@RequiredArgsConstructor
public class MonatsSaldoService {

    private static final Logger log = LoggerFactory.getLogger(MonatsSaldoService.class);

    private final MonatsSaldoRepository monatsSaldoRepository;
    private final MonatsSaldoBerechnung berechnung;
    private final MonatsSaldoSperre sperre;

    /** Separate owning transaction; never call this while holding a Mitarbeiter lock. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public MonatsSaldo getOrBerechne(Long mitarbeiterId, int jahr, int monat) {
        return ladeOderBerechne(mitarbeiterId, jahr, monat);
    }

    /**
     * Wie {@link #getOrBerechne}, aber in der Transaktion des Aufrufers: sperrt den Mitarbeiter dort,
     * statt eine zweite Verbindung für eine eigene Transaktion zu belegen. Nur für
     * {@link MonatsabschlussService#status} gedacht (läuft in dessen Transaktion und unter dessen Sperre);
     * alle anderen Aufrufer nehmen {@link #getOrBerechne}.
     */
    @Transactional
    MonatsSaldo ladeOderBerechne(Long mitarbeiterId, int jahr, int monat) {
        validiereMonat(mitarbeiterId, jahr, monat);
        sperre.sperreMitarbeiter(mitarbeiterId);
        Optional<MonatsSaldo> cached = sperre.gesperrterSaldo(mitarbeiterId, jahr, monat);
        if (cached.filter(ms -> Boolean.TRUE.equals(ms.getFestgeschrieben())).isPresent()) {
            return cached.get();
        }
        if (!YearMonth.of(jahr, monat).isBefore(YearMonth.now())) {
            return berechnung.berechne(mitarbeiterId, jahr, monat);
        }
        if (cached.filter(ms -> Boolean.TRUE.equals(ms.getGueltig())).isPresent()) {
            return cached.get();
        }
        return berechneUndSpeichere(mitarbeiterId, jahr, monat);
    }

    /** Schreibfreie Vorschau; in einer laufenden Wechseltransaktion sind neue Versionen bereits sichtbar. */
    @Transactional(readOnly = true)
    public MonatsSaldo berechneOhneSpeichern(Long id, int jahr, int monat) {
        validiereMonat(id, jahr, monat);
        Optional<MonatsSaldo> cached = monatsSaldoRepository.findByMitarbeiterIdAndJahrAndMonat(id, jahr, monat);
        if (cached.filter(ms -> Boolean.TRUE.equals(ms.getFestgeschrieben())).isPresent()) return cached.get();
        return berechnung.berechne(id, jahr, monat);
    }

    /**
     * Prüft, ob der angegebene Monat für den Mitarbeiter festgeschrieben (abgeschlossen) ist.
     */
    @Transactional(readOnly = true)
    public boolean isMonatFestgeschrieben(Long mitarbeiterId, int jahr, int monat) {
        if (mitarbeiterId == null || jahr < 1000 || monat < 1 || monat > 12) {
            return false;
        }
        return monatsSaldoRepository.findByMitarbeiterIdAndJahrAndMonat(mitarbeiterId, jahr, monat)
                .map(ms -> Boolean.TRUE.equals(ms.getFestgeschrieben()))
                .orElse(false);
    }

    /** Gemeinsame Eingabeprüfung für Cache und Monatsabschluss. */
    static void validiereMonat(Long id, int jahr, int monat) {
        if (id == null || id <= 0 || jahr < 1000 || jahr > 9999 || monat < 1 || monat > 12) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bitte einen gültigen Mitarbeiter und Monat wählen");
        }
    }

    /**
     * Rechnet den Monat aus den Quelldaten und schreibt ihn in den Cache – in der Transaktion des Aufrufers
     * (auch unter der Mitarbeiter-Sperre des Abschlusses, ohne {@code REQUIRES_NEW}). Ein festgeschriebener
     * Monat bleibt unverändert und wird zurückgegeben.
     */
    @Transactional
    public MonatsSaldo berechneUndSpeichere(Long mitarbeiterId, int jahr, int monat) {
        return saveMonatsSaldoCache(mitarbeiterId, jahr, monat, berechnung.berechne(mitarbeiterId, jahr, monat));
    }

    /** Cache writes join their owning transaction and serialize first inserts with closure. */
    @Transactional
    public MonatsSaldo saveMonatsSaldoCache(Long mitarbeiterId, int jahr, int monat,
                                            MonatsSaldo berechnet) {
        validiereMonat(mitarbeiterId, jahr, monat);
        Mitarbeiter mitarbeiter = sperre.sperreMitarbeiter(mitarbeiterId);
        Optional<MonatsSaldo> existing = sperre.gesperrterSaldo(mitarbeiterId, jahr, monat);
        if (existing.filter(ms -> Boolean.TRUE.equals(ms.getFestgeschrieben())).isPresent()) {
            return existing.get();
        }

        MonatsSaldo entity;
        if (existing.isPresent()) {
            entity = existing.get();
        } else {
            entity = new MonatsSaldo();
            entity.setMitarbeiter(mitarbeiter);
            entity.setJahr(jahr);
            entity.setMonat(monat);
        }

        entity.setIstStunden(berechnet.getIstStunden());
        entity.setSollStunden(berechnet.getSollStunden());
        entity.setAbwesenheitsStunden(berechnet.getAbwesenheitsStunden());
        entity.setFeiertagsStunden(berechnet.getFeiertagsStunden());
        entity.setKorrekturStunden(berechnet.getKorrekturStunden());
        entity.setGueltig(true);
        entity.setBerechnetAm(LocalDateTime.now());

        return monatsSaldoRepository.save(entity);
    }

    // ==================== Invalidierung ====================

    /**
     * Invalidiert den Cache für einen bestimmten Monat.
     * Wird aufgerufen bei Änderungen an Zeitbuchungen oder Abwesenheiten.
     */
    @Transactional
    public void invalidiereMonat(Long mitarbeiterId, int jahr, int monat) {
        sperre.sperreMitarbeiter(mitarbeiterId);
        monatsSaldoRepository.invalidiere(mitarbeiterId, jahr, monat);
        log.debug("MonatsSaldo invalidiert: Mitarbeiter={}, {}/{}", mitarbeiterId, jahr, monat);
    }

    /**
     * Invalidiert den Cache für ein ganzes Jahr.
     * Wird aufgerufen bei Zeitkonto-Korrekturen (die jahresbezogen sind).
     */
    @Transactional
    public void invalidiereJahr(Long mitarbeiterId, int jahr) {
        sperre.sperreMitarbeiter(mitarbeiterId);
        monatsSaldoRepository.invalidiereJahr(mitarbeiterId, jahr);
        log.debug("MonatsSaldo invalidiert (ganzes Jahr): Mitarbeiter={}, {}", mitarbeiterId, jahr);
    }

    /**
     * Invalidiert ALLE Cache-Einträge für einen Mitarbeiter.
     * Wird aufgerufen bei Änderung der Zeitkonto-Sollstunden.
     */
    @Transactional
    public void invalidiereAlle(Long mitarbeiterId) {
        sperre.sperreMitarbeiter(mitarbeiterId);
        monatsSaldoRepository.invalidiereAlle(mitarbeiterId);
        log.debug("MonatsSaldo invalidiert (alle): Mitarbeiter={}", mitarbeiterId);
    }

    /**
     * Invalidiert den Cache basierend auf einem Zeitbuchungs-Datum.
     * Ermittelt automatisch Jahr/Monat aus dem Datum.
     */
    @Transactional
    public void invalidiereFuerDatum(Long mitarbeiterId, LocalDate datum) {
        if (datum != null) {
            invalidiereMonat(mitarbeiterId, datum.getYear(), datum.getMonthValue());
        }
    }

    /**
     * Invalidiert den Cache basierend auf einem DateTime (z.B. Zeitbuchung.startZeit).
     */
    @Transactional
    public void invalidiereFuerDateTime(Long mitarbeiterId, LocalDateTime dateTime) {
        if (dateTime != null) {
            invalidiereFuerDatum(mitarbeiterId, dateTime.toLocalDate());
        }
    }
}
