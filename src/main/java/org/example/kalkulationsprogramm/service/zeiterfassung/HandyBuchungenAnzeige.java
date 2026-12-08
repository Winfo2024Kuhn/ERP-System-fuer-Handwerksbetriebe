package org.example.kalkulationsprogramm.service.zeiterfassung;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.BuchungsTyp;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Produktkategorie;
import org.example.kalkulationsprogramm.domain.Zeitbuchung;
import org.example.kalkulationsprogramm.repository.ZeitbuchungRepository;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Eigene Buchungen des angemeldeten Mitarbeiters für die Handy-App: die laufende Buchung, die heute gearbeitete
 * Zeit und die Buchungen eines Tages (Zeiten in Minuten ab Mitternacht). Nur lesend.
 */
@Service
@RequiredArgsConstructor
public class HandyBuchungenAnzeige {

    private final AnmeldeCodes anmeldeCodes;
    private final ZeitbuchungRepository zeitbuchungRepository;

    /** Laufende Buchung (falls vorhanden); bei Pausen ohne Projekt heißt das Projekt „Pause“. */
    @Transactional(readOnly = true)
    public Optional<Map<String, Object>> getAktiveBuchung(String token) {
        return anmeldeCodes.findeAktiven(token)
                .flatMap(mitarbeiter -> zeitbuchungRepository
                        .findFirstByMitarbeiterIdAndEndeZeitIsNullOrderByStartZeitDesc(mitarbeiter.getId()))
                .map(HandyBuchungenAnzeige::aktiveBuchungAlsMap);
    }

    /**
     * Heute gearbeitete Stunden. Zählt nur abgeschlossene Arbeitsbuchungen; die laufende Buchung kommt nur als
     * {@code aktiveBuchungStartZeit} mit, damit die App sie selbst dazurechnet (sonst doppelt gezählt, wenn der
     * Wert ohne Netz zwischengespeichert ist und die Buchung weiterläuft).
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getHeuteGearbeitet(String token) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("stunden", 0);
        result.put("minuten", 0);
        result.put("buchungenAnzahl", 0);
        result.put("aktiveBuchungStartZeit", null);

        Optional<Mitarbeiter> mitarbeiterOpt = anmeldeCodes.findeAktiven(token);
        if (mitarbeiterOpt.isEmpty()) {
            return result;
        }
        LocalDateTime heuteMitternacht = LocalDateTime.now().toLocalDate().atStartOfDay();
        List<Zeitbuchung> heutigeBuchungen = zeitbuchungRepository
                .findByMitarbeiterIdAndStartZeitAfter(mitarbeiterOpt.get().getId(), heuteMitternacht);

        long totalMinuten = 0;
        int anzahlArbeitsBuchungen = 0;
        String aktiveBuchungStartZeit = null;
        for (Zeitbuchung buchung : heutigeBuchungen) {
            if (buchung.getTyp() == BuchungsTyp.PAUSE) {
                continue;
            }
            if (buchung.getAnzahlInStunden() != null) {
                anzahlArbeitsBuchungen++;
                totalMinuten += buchung.getAnzahlInStunden().multiply(BigDecimal.valueOf(60)).longValue();
            } else if (buchung.getEndeZeit() == null && buchung.getStartZeit() != null) {
                aktiveBuchungStartZeit = buchung.getStartZeit().toString();
            }
        }

        result.put("stunden", (int) (totalMinuten / 60));
        result.put("minuten", (int) (totalMinuten % 60));
        result.put("buchungenAnzahl", anzahlArbeitsBuchungen);
        result.put("aktiveBuchungStartZeit", aktiveBuchungStartZeit);
        return result;
    }

    /** Alle Buchungen eines Tages; unbekannter Code: leere Liste. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> getBuchungenByDatum(String token, LocalDate datum) {
        Optional<Mitarbeiter> mitarbeiterOpt = anmeldeCodes.findeAktiven(token);
        if (mitarbeiterOpt.isEmpty()) {
            return List.of();
        }
        List<Zeitbuchung> buchungen = zeitbuchungRepository.findByMitarbeiterIdAndStartZeitBetween(
                mitarbeiterOpt.get().getId(), datum.atStartOfDay(), datum.plusDays(1).atStartOfDay());
        return buchungen.stream()
                .map(HandyBuchungenAnzeige::tagesBuchungAlsMap)
                .collect(Collectors.toList());
    }

    private static Map<String, Object> aktiveBuchungAlsMap(Zeitbuchung buchung) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", buchung.getId());
        if (buchung.getProjekt() != null) {
            result.put("projektId", buchung.getProjekt().getId());
            result.put("projektName", buchung.getProjekt().getBauvorhaben());
            result.put("kundenName", buchung.getProjekt().getKunde());
            result.put("auftragsnummer", buchung.getProjekt().getAuftragsnummer());
        } else {
            result.put("projektId", null);
            result.put("projektName", buchung.getTyp() == BuchungsTyp.PAUSE ? "Pause" : null);
            result.put("kundenName", null);
            result.put("auftragsnummer", null);
        }
        result.put("arbeitsgangId", buchung.getArbeitsgang() != null ? buchung.getArbeitsgang().getId() : null);
        result.put("arbeitsgangName",
                buchung.getArbeitsgang() != null ? buchung.getArbeitsgang().getBeschreibung() : null);
        Produktkategorie pk = kategorie(buchung);
        result.put("produktkategorieId", pk != null ? pk.getId() : null);
        result.put("produktkategorieName", pk != null ? pk.getBezeichnung() : null);
        result.put("typ", buchung.getTyp() != null ? buchung.getTyp().name() : null);
        result.put("startZeit", buchung.getStartZeit().toString());
        return result;
    }

    private static Map<String, Object> tagesBuchungAlsMap(Zeitbuchung b) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("id", b.getId());
        if (b.getStartZeit() != null) {
            entry.put("startMinuten", b.getStartZeit().getHour() * 60 + b.getStartZeit().getMinute());
        }
        if (b.getEndeZeit() != null) {
            entry.put("endeMinuten", b.getEndeZeit().getHour() * 60 + b.getEndeZeit().getMinute());
        }
        BigDecimal stunden = b.getAnzahlInStunden();
        if (stunden != null) {
            entry.put("dauerMinuten", stunden.multiply(BigDecimal.valueOf(60)).intValue());
        } else if (b.getStartZeit() != null && b.getEndeZeit() != null) {
            entry.put("dauerMinuten", (int) Duration.between(b.getStartZeit(), b.getEndeZeit()).toMinutes());
        }
        if (b.getProjekt() != null) {
            entry.put("projektId", b.getProjekt().getId());
            entry.put("projektNummer", b.getProjekt().getAuftragsnummer());
            entry.put("projektName", b.getProjekt().getBauvorhaben());
            entry.put("kundenName", b.getProjekt().getKunde());
        } else {
            entry.put("projektId", null);
            entry.put("projektNummer", null);
            entry.put("projektName", b.getTyp() == BuchungsTyp.PAUSE ? "Pause" : null);
            entry.put("kundenName", null);
        }
        if (b.getArbeitsgang() != null) {
            entry.put("arbeitsgangId", b.getArbeitsgang().getId());
            entry.put("taetigkeit", b.getArbeitsgang().getBeschreibung());
        }
        Produktkategorie pk = kategorie(b);
        if (pk != null) {
            entry.put("kategorieId", pk.getId());
            entry.put("kategorieName", ZeiterfassungAuswahlService.kategoriePfad(pk));
        }
        entry.put("kommentar", b.getNotiz());
        entry.put("typ", b.getTyp() != null ? b.getTyp().name() : "ARBEIT");
        return entry;
    }

    private static Produktkategorie kategorie(Zeitbuchung b) {
        return b.getProjektProduktkategorie() != null ? b.getProjektProduktkategorie().getProduktkategorie() : null;
    }
}
