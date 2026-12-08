package org.example.kalkulationsprogramm.service.festekosten;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;

import org.example.kalkulationsprogramm.domain.FesteKosten;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.festekosten.FesteKostenDto;
import org.example.kalkulationsprogramm.dto.festekosten.FesteKostenEingabe;
import org.example.kalkulationsprogramm.dto.festekosten.FesteKostenSummeDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.FesteKostenRepository;
import org.example.kalkulationsprogramm.util.SeitenAnfrage;
import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Pflege der festen Kosten (Kosten ohne Eingangsrechnung). Prüfen übernimmt
 * {@link FesteKostenEingabePruefung}, das Verteilen auf Monate {@link FesteKostenVerteilung}.
 * Wer das darf, entscheidet der {@code FinanzenZugriffInterceptor} vor dem Controller.
 */
@Service
public class FesteKostenService {

    /** Höchstzahl Einträge je Seite. */
    public static final int MAX_GROESSE = SeitenAnfrage.MAX_GROESSE;
    static final String MELDUNG_VERSION_FEHLT = "Bitte laden Sie die Seite neu und versuchen Sie es noch einmal.";
    private static final String MELDUNG_NICHT_GEFUNDEN = "Diese festen Kosten gibt es nicht mehr.";
    private static final DateTimeFormatter MONAT = DateTimeFormatter.ofPattern("yyyy-MM");

    private final FesteKostenRepository repository;
    private final Clock uhr;

    public FesteKostenService(FesteKostenRepository repository, Clock uhr) {
        this.repository = repository;
        this.uhr = uhr;
    }

    /** Laufende zuerst, dann nach Bezeichnung; Seitengröße höchstens {@link #MAX_GROESSE}. */
    @Transactional(readOnly = true)
    public Seite<FesteKostenDto> seite(int seite, int groesse) {
        return Seite.aus(repository.seite(aktuellerMonat().atDay(1),
                SeitenAnfrage.von(seite, groesse, MAX_GROESSE, null)), FesteKostenService::dto);
    }

    /** Summe der Monatsbeträge aller Einträge, die im aktuellen Monat zählen. */
    @Transactional(readOnly = true)
    public FesteKostenSummeDto summe() {
        YearMonth monat = aktuellerMonat();
        LocalDate erster = monat.atDay(1);
        BigDecimal summe = repository.geltendZwischen(erster, erster).stream()
                .filter(f -> FesteKostenVerteilung.giltIm(monat, f.getAbMonat(), f.getBisMonat()))
                .map(f -> FesteKostenVerteilung.betragJeMonat(f.getBetrag(), f.getRhythmus()))
                .reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
        return new FesteKostenSummeDto(summe);
    }

    @Transactional
    public FesteKostenDto anlegen(FesteKostenEingabe eingabe) {
        FesteKostenEingabePruefung.Geprueft geprueft = FesteKostenEingabePruefung.pruefe(eingabe);
        FesteKosten neu = new FesteKosten();
        uebernimm(neu, geprueft);
        return dto(repository.save(neu));
    }

    /**
     * @throws ResponseStatusException                 404, wenn es den Eintrag nicht gibt
     * @throws UngueltigeEingabeException              400 bei ungültiger Eingabe oder fehlender Version
     * @throws ObjectOptimisticLockingFailureException 409, wenn jemand anderes inzwischen gespeichert hat
     */
    @Transactional
    public FesteKostenDto aendern(Long id, FesteKostenEingabe eingabe) {
        FesteKosten vorhanden = finde(id);
        if (eingabe == null || eingabe.version() == null) {
            throw new UngueltigeEingabeException(MELDUNG_VERSION_FEHLT);
        }
        FesteKostenEingabePruefung.Geprueft geprueft = FesteKostenEingabePruefung.pruefe(eingabe);
        if (!eingabe.version().equals(vorhanden.getVersion())) {
            throw new ObjectOptimisticLockingFailureException(FesteKosten.class, id);
        }
        uebernimm(vorhanden, geprueft);
        return dto(repository.saveAndFlush(vorhanden));
    }

    @Transactional
    public void loeschen(Long id) {
        repository.delete(finde(id));
    }

    /** Antwort-DTO; Monate als „YYYY-MM“, Monatsbetrag gleichmäßig verteilt. */
    public static FesteKostenDto dto(FesteKosten f) {
        return new FesteKostenDto(f.getId(), f.getBezeichnung(), f.getBetrag(),
                f.getRhythmus() == null ? null : f.getRhythmus().name(),
                f.getKostengruppe() == null ? null : f.getKostengruppe().name(),
                f.getKostengruppe() == null ? null : f.getKostengruppe().anzeigename(),
                monat(f.getAbMonat()), monat(f.getBisMonat()), f.getBwaKontonummer(),
                FesteKostenVerteilung.betragJeMonat(f.getBetrag(), f.getRhythmus()), f.getVersion());
    }

    private FesteKosten finde(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, MELDUNG_NICHT_GEFUNDEN));
    }

    private static void uebernimm(FesteKosten ziel, FesteKostenEingabePruefung.Geprueft g) {
        ziel.setBezeichnung(g.bezeichnung());
        ziel.setBetrag(g.betrag());
        ziel.setRhythmus(g.rhythmus());
        ziel.setKostengruppe(g.kostengruppe());
        ziel.setAbMonat(g.abMonat());
        ziel.setBisMonat(g.bisMonat());
        ziel.setBwaKontonummer(g.bwaKontonummer());
    }

    private YearMonth aktuellerMonat() {
        return YearMonth.now(uhr);
    }

    private static String monat(LocalDate datum) {
        return datum == null ? null : datum.format(MONAT);
    }
}
