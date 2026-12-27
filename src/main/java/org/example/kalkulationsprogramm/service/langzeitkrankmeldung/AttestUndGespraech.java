package org.example.kalkulationsprogramm.service.langzeitkrankmeldung;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

import org.example.kalkulationsprogramm.domain.Abwesenheit;
import org.example.kalkulationsprogramm.domain.Langzeitkrankmeldung;
import org.example.kalkulationsprogramm.domain.LangzeitkrankmeldungStatus;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.LangzeitkrankmeldungRepository;
import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Zwei Klicks des Büros an einer laufenden langen Krankheit: „Attest liegt vor, Urlaub zurückgeben“ und „Gespräch
 * angeboten“. Beide merken sich das heutige Datum, es geht keine Nachricht raus.
 */
@Service
@RequiredArgsConstructor
public class AttestUndGespraech {

    private final LangzeitkrankmeldungRepository meldungen;
    private final KrankheitstageEintragen eintragen;
    private final UrlaubBeiKrankheit urlaub;
    private final FestgeschriebeneMonate monate;

    /**
     * Alle Urlaubstage dieser Krankheit bis heute werden Krankheitstage; spätere gibt der stündliche Lauf zurück.
     *
     * @throws UngueltigeEingabeException kein Urlaub in der Krankheit oder Meldung läuft nicht mehr
     * @throws ResponseStatusException    404 unbekannt; 409, wenn einer der Tage in einem abgeschlossenen Monat liegt
     */
    @Transactional
    public void urlaubZurueckgeben(Long id, Long version) {
        Langzeitkrankmeldung meldung = laufende(id, version);
        LocalDate heute = eintragen.heute();
        List<Abwesenheit> tage = urlaub.urlaubIn(meldung, meldung.getBeginn(), heute);
        if (tage.isEmpty()) {
            throw new UngueltigeEingabeException("In dieser Krankheit liegen keine Urlaubstage.");
        }
        Long mitarbeiterId = meldung.getMitarbeiter().getId();
        monate.pruefeOffen(mitarbeiterId, tage.stream().map(Abwesenheit::getDatum).toList());
        meldung.setAttestBestaetigtAm(heute);
        urlaub.macheZuKrankheit(mitarbeiterId, tage, null);
    }

    @Transactional
    public void gespraechAngeboten(Long id, Long version) {
        laufende(id, version).setBemAngebotenAm(eintragen.heute());
    }

    private Langzeitkrankmeldung laufende(Long id, Long version) {
        Long mitarbeiterId = meldungen.findMitarbeiterId(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Lange Krankheit nicht gefunden."));
        eintragen.sperre(mitarbeiterId);
        Langzeitkrankmeldung meldung = meldungen.findMitPhasenById(id).orElseThrow();
        if (!Objects.equals(meldung.getVersion(), version)) {
            throw new ObjectOptimisticLockingFailureException(Langzeitkrankmeldung.class, id);
        }
        if (meldung.getStatus() != LangzeitkrankmeldungStatus.LAUFEND) {
            throw new UngueltigeEingabeException("Das geht nur, solange die lange Krankheit läuft.");
        }
        return meldung;
    }
}
