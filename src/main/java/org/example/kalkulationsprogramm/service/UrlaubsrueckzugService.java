package org.example.kalkulationsprogramm.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

import org.example.kalkulationsprogramm.config.TelefonKonfiguration;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag.RueckzugErgebnis;
import org.example.kalkulationsprogramm.dto.RueckzugsanfrageDto;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.meinurlaub.Rueckzug;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.UrlaubsantragRepository;
import org.example.kalkulationsprogramm.util.SeitenAnfrage;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Anträge zurückziehen. Offene zieht der Mitarbeiter selbst zurück, bei genehmigten fragt er nur an ({@link Rueckzug}):
 * Der Antrag bleibt genehmigt, Kalendertage und Resturlaub ändern sich erst, wenn ein Admin zustimmt.
 */
@Service
@RequiredArgsConstructor
public class UrlaubsrueckzugService {

    private final UrlaubsantragRepository antraege;
    private final AntragSperre antragSperre;
    private final UrlaubsantragService urlaubsantraege;
    private final UrlaubsantragPush push;
    private final Clock clock;

    /**
     * Mitarbeiter, PC und Handy-App.
     *
     * @throws ResponseStatusException 404 auch bei fremden Anträgen – so verrät die ID nichts über Kollegen
     * @throws IllegalStateException   abgelehnt oder schon storniert
     */
    @Transactional
    public Urlaubsantrag zurueckziehen(Long antragId, Long mitarbeiterId) {
        Urlaubsantrag antrag = antragSperre.zumAendern(antragId)
                .filter(a -> a.getMitarbeiter().getId().equals(mitarbeiterId)).orElseThrow(UrlaubsrueckzugService::unbekannt);
        Rueckzug rueckzug = Rueckzug.fuer(antrag);
        if (rueckzug == Rueckzug.BEANTRAGT) {
            throw new UngueltigeEingabeException("Das Zurückziehen ist schon beantragt. Ein Admin entscheidet darüber.");
        }
        // Wer zurückzieht, kennt die Entscheidung über seinen Antrag; die Handy-App muss sie nicht mehr melden.
        antrag.setEntscheidungGesehen(true);
        if (rueckzug != Rueckzug.MIT_GENEHMIGUNG) {
            // Ohne Entscheidungsdatum meldet die Glocke dem Benutzer sein eigenes Storno nicht als „vom Büro storniert“.
            antrag.setEntschiedenAm(null);
            return urlaubsantraege.storniere(antrag);
        }
        antrag.setRueckzugBeantragtAm(LocalDateTime.now(clock.withZone(TelefonKonfiguration.ZEITZONE)).truncatedTo(ChronoUnit.SECONDS));
        antrag.setRueckzugErgebnis(null);
        return antraege.save(antrag);
    }

    /** Offene Anfragen für die Admins, die älteste zuerst. */
    @Transactional(readOnly = true)
    public Seite<RueckzugsanfrageDto> liste(int seite, int groesse) {
        LocalDate heute = LocalDate.now(clock.withZone(TelefonKonfiguration.ZEITZONE));
        // Sortiert schon die Abfrage.
        return Seite.aus(antraege.findRueckzuege(SeitenAnfrage.von(seite, groesse, SeitenAnfrage.MAX_GROESSE, Sort.unsorted())), a -> RueckzugsanfrageDto.von(a, heute));
    }

    /**
     * Admin stimmt zu: Storno des ganzen Zeitraums.
     *
     * @throws UngueltigeEingabeException keine Anfrage offen, auch wenn ein anderer Admin schneller war
     * @throws ResponseStatusException    409, wenn ein betroffener Monat festgeschrieben ist
     */
    @Transactional
    public void genehmigen(Long antragId) {
        Urlaubsantrag antrag = mitAnfrage(antragId);
        urlaubsantraege.storniere(antrag);
        entschieden(antrag, RueckzugErgebnis.GENEHMIGT);
        push.rueckzugGenehmigt(antrag);
    }

    /** Admin lehnt ab: Der Antrag bleibt genehmigt, der Mitarbeiter darf später erneut anfragen. */
    @Transactional
    public void ablehnen(Long antragId) {
        Urlaubsantrag antrag = mitAnfrage(antragId);
        antrag.setRueckzugBeantragtAm(null);
        entschieden(antrag, RueckzugErgebnis.ABGELEHNT);
        push.rueckzugAbgelehnt(antrag);
    }

    private void entschieden(Urlaubsantrag antrag, RueckzugErgebnis ergebnis) {
        antrag.setRueckzugErgebnis(ergebnis);
        UrlaubsantragService.markiereEntscheidung(antrag);
        antraege.save(antrag);
    }

    private Urlaubsantrag mitAnfrage(Long antragId) {
        Urlaubsantrag antrag = antragSperre.zumAendern(antragId).orElseThrow(UrlaubsrueckzugService::unbekannt);
        if (Rueckzug.fuer(antrag) != Rueckzug.BEANTRAGT) {
            throw new UngueltigeEingabeException("Für diesen Antrag ist kein Zurückziehen beantragt.");
        }
        return antrag;
    }

    private static ResponseStatusException unbekannt() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Antrag nicht gefunden.");
    }
}
