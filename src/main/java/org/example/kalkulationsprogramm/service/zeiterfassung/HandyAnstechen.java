package org.example.kalkulationsprogramm.service.zeiterfassung;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.Arbeitsgang;
import org.example.kalkulationsprogramm.domain.ArbeitsgangStundensatz;
import org.example.kalkulationsprogramm.domain.BuchungsTyp;
import org.example.kalkulationsprogramm.domain.ErfassungsQuelle;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.Zeitbuchung;
import org.example.kalkulationsprogramm.domain.ZeitbuchungUeberschneidung;
import org.example.kalkulationsprogramm.repository.ArbeitsgangRepository;
import org.example.kalkulationsprogramm.repository.ArbeitsgangStundensatzRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.example.kalkulationsprogramm.repository.ZeitbuchungRepository;
import org.example.kalkulationsprogramm.service.MonatsSaldoService;
import org.example.kalkulationsprogramm.service.ZeitbuchungAuditService;
import org.example.kalkulationsprogramm.service.ZeitbuchungUeberschneidungService;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Legt am Handy eine neue Buchung an: eine Arbeitsbuchung auf Projekt und Arbeitsgang ({@code /start}) oder eine
 * Pause ohne Projekt ({@code /pause}). Vorher endet, was noch läuft ({@link PlatzFuerHandyBuchung}). Mit GoBD-Feldern
 * (erfasst von, am, über das Handy, Version 1), Audit und verworfenem MonatsSaldo. Läuft in der Transaktion von
 * {@link StempelService}, der den Mitarbeiter gesperrt und den Idempotenz-Schlüssel geprüft hat.
 */
@Component
@RequiredArgsConstructor
class HandyAnstechen {

    private final ProjektRepository projektRepository;
    private final ArbeitsgangRepository arbeitsgangRepository;
    private final ArbeitsgangStundensatzRepository arbeitsgangStundensatzRepository;
    private final ZeitbuchungRepository zeitbuchungRepository;
    private final ZeitbuchungAuditService auditService;
    private final MonatsSaldoService monatsSaldoService;
    private final ZeitbuchungUeberschneidungService ueberschneidungService;
    private final PlatzFuerHandyBuchung platz;

    /**
     * Arbeitsbuchung ab {@code startZeit}. Projekt und Arbeitsgang werden vor dem Beenden der laufenden Buchung
     * gesucht, der Stundensatz (aktuelles Jahr, sonst der neueste) danach.
     *
     * @throws RuntimeException bei unbekanntem Projekt, Arbeitsgang oder fehlendem Stundensatz (Controller: 400)
     */
    Map<String, Object> arbeit(Mitarbeiter mitarbeiter, Long projektId, Long arbeitsgangId, Long produktkategorieId,
            LocalDateTime startZeit, String idempotencyKey) {
        Projekt projekt = projektRepository.findById(projektId)
                .orElseThrow(() -> new RuntimeException("Projekt nicht gefunden"));
        Arbeitsgang arbeitsgang = arbeitsgangRepository.findById(arbeitsgangId)
                .orElseThrow(() -> new RuntimeException("Arbeitsgang nicht gefunden"));

        List<ZeitbuchungUeberschneidung> meldungen = platz.machePlatz(mitarbeiter, startZeit,
                "Beendet beim Anstechen einer neuen Buchung am Handy");

        Zeitbuchung buchung = neueBuchung(mitarbeiter, startZeit, idempotencyKey);
        buchung.setProjekt(projekt);
        buchung.setArbeitsgang(arbeitsgang);
        if (produktkategorieId != null) {
            projekt.getProjektProduktkategorien().stream()
                    .filter(pk -> pk.getProduktkategorie() != null
                            && pk.getProduktkategorie().getId().equals(produktkategorieId))
                    .findFirst()
                    .ifPresent(buchung::setProjektProduktkategorie);
        }
        buchung.setArbeitsgangStundensatz(stundensatz(arbeitsgangId, arbeitsgang));

        Zeitbuchung gespeichert = speichere(buchung, mitarbeiter, meldungen);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", gespeichert.getId());
        result.put("projektId", projektId);
        result.put("projektName", projekt.getBauvorhaben());
        result.put("arbeitsgangId", arbeitsgangId);
        result.put("arbeitsgangName", arbeitsgang.getBeschreibung());
        result.put("produktkategorieId", produktkategorieId);
        result.put("startZeit", gespeichert.getStartZeit().toString());
        result.put("status", "gestartet");
        return result;
    }

    /** Pausenbuchung ab {@code startZeit}, ohne Projekt. */
    Map<String, Object> pause(Mitarbeiter mitarbeiter, LocalDateTime startZeit, String idempotencyKey) {
        // Alle noch offenen Buchungen schließen, bevor die Pause angelegt wird – sonst scheiterte das Speichern am
        // Index „eine offene Buchung je Mitarbeiter“ (V321), obwohl der Mitarbeiter klar Pause gemacht hat.
        List<ZeitbuchungUeberschneidung> meldungen = platz.machePlatz(mitarbeiter, startZeit,
                "Beendet beim Anstechen einer Pause am Handy");

        Zeitbuchung pause = neueBuchung(mitarbeiter, startZeit, idempotencyKey);
        pause.setProjekt(null);
        pause.setTyp(BuchungsTyp.PAUSE);
        pause.setNotiz("Pausenbuchung");
        return StempelAntworten.pauseGestartet(speichere(pause, mitarbeiter, meldungen));
    }

    private static Zeitbuchung neueBuchung(Mitarbeiter mitarbeiter, LocalDateTime startZeit, String idempotencyKey) {
        Zeitbuchung buchung = new Zeitbuchung();
        buchung.setMitarbeiter(mitarbeiter);
        buchung.setStartZeit(startZeit);
        // GoBD-Felder
        buchung.setErfasstVon(mitarbeiter);
        buchung.setErfasstAm(LocalDateTime.now());
        buchung.setErfasstVia(ErfassungsQuelle.MOBILE_APP);
        buchung.setVersion(1);
        // Schlüssel gegen doppelte Buchungen aus der Offline-Warteschlange
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            buchung.setIdempotencyKey(idempotencyKey);
        }
        return buchung;
    }

    private ArbeitsgangStundensatz stundensatz(Long arbeitsgangId, Arbeitsgang arbeitsgang) {
        int aktuellesJahr = LocalDateTime.now().getYear();
        return arbeitsgangStundensatzRepository
                .findTopByArbeitsgangIdAndJahrOrderByIdDesc(arbeitsgangId, aktuellesJahr)
                .orElseGet(() -> arbeitsgangStundensatzRepository
                        .findTopByArbeitsgangIdOrderByJahrDesc(arbeitsgangId)
                        .orElseThrow(() -> new RuntimeException(
                                "Kein Stundensatz für Arbeitsgang '" + arbeitsgang.getBeschreibung() + "' gefunden")));
    }

    private Zeitbuchung speichere(Zeitbuchung buchung, Mitarbeiter mitarbeiter, List<ZeitbuchungUeberschneidung> meldungen) {
        Zeitbuchung gespeichert = zeitbuchungRepository.save(buchung);
        ueberschneidungService.handyBuchungZuordnen(meldungen, gespeichert);
        auditService.protokolliereErstellung(gespeichert, mitarbeiter, ErfassungsQuelle.MOBILE_APP);
        monatsSaldoService.invalidiereFuerDateTime(mitarbeiter.getId(), gespeichert.getStartZeit());
        return gespeichert;
    }
}
