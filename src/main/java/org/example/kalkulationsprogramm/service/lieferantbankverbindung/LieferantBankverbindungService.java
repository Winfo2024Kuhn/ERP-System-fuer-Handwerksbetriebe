package org.example.kalkulationsprogramm.service.lieferantbankverbindung;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Objects;

import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.domain.BankverbindungQuelle;
import org.example.kalkulationsprogramm.domain.LieferantBankverbindung;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.dto.Lieferant.LieferantBankverbindungDto;
import org.example.kalkulationsprogramm.dto.Lieferant.LieferantBankverbindungListeDto;
import org.example.kalkulationsprogramm.dto.Lieferant.LieferantBankverbindungRequestDto;
import org.example.kalkulationsprogramm.mapper.LieferantBankverbindungMapper;
import org.example.kalkulationsprogramm.repository.LieferantBankverbindungRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.service.offeneposten.RechnungsGenehmigungRecht;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Pflege der Bankverbindungen eines Lieferanten (Reiter „Bankverbindungen“, Issue #546).
 *
 * <p>Bestätigt wird nur mit dem Recht „Rechnungen genehmigen“ ({@link RechnungsGenehmigungRecht}):
 * Von Hand angelegte Verbindungen sind nur dann sofort bestätigt; ändert jemand die IBAN, gilt dieselbe
 * Regel neu. Ändert jemand ohne das Recht Kontoinhaber oder BIC einer bestätigten Verbindung oder
 * aktiviert eine deaktivierte wieder, ist sie danach unbestätigt; mit dem Recht bleibt sie bestätigt.
 * Die Standard-Verbindung festlegen oder ändern darf nur, wer das Recht hat (403). Deaktivieren darf jeder.
 * Höchstens eine Standard-Verbindung je Lieferant, höchstens {@value #MAX_JE_LIEFERANT} Verbindungen.
 * Kein Löschen – nur deaktivieren (eine deaktivierte Verbindung ist nie Standard).
 */
@Service
@RequiredArgsConstructor
public class LieferantBankverbindungService {

    public static final int MAX_JE_LIEFERANT = 50;

    static final String SCHON_VORHANDEN = "Diese IBAN ist bei dem Lieferanten schon eingetragen.";
    static final String ZU_VIELE = "Mehr als 50 Bankverbindungen je Lieferant sind nicht möglich.";
    static final String STANDARD_OHNE_RECHT =
            "Die Standard-Bankverbindung dürfen nur Mitarbeiter festlegen, die Rechnungen genehmigen dürfen.";

    private final LieferantBankverbindungRepository repository;
    private final LieferantenRepository lieferantenRepository;
    private final RechnungsGenehmigungRecht recht;
    private final Clock clock;

    @Transactional(readOnly = true)
    public LieferantBankverbindungListeDto liste(Long lieferantId, Authentication auth) {
        if (!lieferantenRepository.existsById(lieferantId)) {
            throw lieferantFehlt();
        }
        var eintraege = repository.findeFuerLieferant(lieferantId, PageRequest.of(0, MAX_JE_LIEFERANT)).stream()
                .map(LieferantBankverbindungMapper::toDto).toList();
        return new LieferantBankverbindungListeDto(eintraege, recht.darfGenehmigen(null, auth));
    }

    @Transactional
    public LieferantBankverbindungDto anlegen(Long lieferantId, LieferantBankverbindungRequestDto eingabe,
            Authentication auth) {
        var werte = LieferantBankverbindungEingabe.pruefe(eingabe);
        Lieferanten lieferant = lieferantenRepository.findById(lieferantId).orElseThrow(this::lieferantFehlt);
        boolean darf = recht.darfGenehmigen(null, auth);
        if (Boolean.TRUE.equals(werte.standard()) && !darf) {
            throw standardOhneRecht();
        }
        if (repository.findByLieferantIdAndIban(lieferantId, werte.iban()).isPresent()) {
            throw fehler(SCHON_VORHANDEN);
        }
        if (repository.countByLieferantId(lieferantId) >= MAX_JE_LIEFERANT) {
            throw fehler(ZU_VIELE);
        }
        var neu = new LieferantBankverbindung();
        neu.setLieferant(lieferant);
        neu.setQuelle(BankverbindungQuelle.HAND);
        neu.setErstelltAm(LocalDateTime.now(clock));
        uebernimm(werte, neu);
        neu.setStandard(Boolean.TRUE.equals(werte.standard()));
        if (darf) {
            bestaetige(neu, auth);
        }
        return LieferantBankverbindungMapper.toDto(speichere(neu));
    }

    @Transactional
    public LieferantBankverbindungDto aendern(Long lieferantId, Long id, LieferantBankverbindungRequestDto eingabe,
            Authentication auth) {
        var werte = LieferantBankverbindungEingabe.pruefe(eingabe);
        LieferantBankverbindung vorhanden = lade(lieferantId, id);
        boolean darf = recht.darfGenehmigen(null, auth);
        boolean neueIban = !werte.iban().equals(vorhanden.getIban());
        if (neueIban && repository.findByLieferantIdAndIban(lieferantId, werte.iban()).isPresent()) {
            throw fehler(SCHON_VORHANDEN);
        }
        boolean standardNeu = werte.standard() != null && werte.standard() && vorhanden.isAktiv();
        if (werte.standard() != null && standardNeu != vorhanden.isStandard() && !darf) {
            throw standardOhneRecht();
        }
        boolean kontoGeaendert = !Objects.equals(werte.bic(), vorhanden.getBic())
                || !Objects.equals(werte.kontoinhaber(), vorhanden.getKontoinhaber());
        uebernimm(werte, vorhanden);
        if (werte.standard() != null) {
            vorhanden.setStandard(standardNeu);
        }
        if (neueIban) {
            vorhanden.hebeBestaetigungAuf();
            if (darf) {
                bestaetige(vorhanden, auth);
            }
        } else if (kontoGeaendert && !darf) {
            vorhanden.hebeBestaetigungAuf();
        }
        return LieferantBankverbindungMapper.toDto(speichere(vorhanden));
    }

    @Transactional
    public LieferantBankverbindungDto bestaetigen(Long lieferantId, Long id, Authentication auth) {
        recht.pruefeGenehmigen(null, auth);
        LieferantBankverbindung vorhanden = lade(lieferantId, id);
        bestaetige(vorhanden, auth);
        return LieferantBankverbindungMapper.toDto(vorhanden);
    }

    @Transactional
    public LieferantBankverbindungDto setzeAktiv(Long lieferantId, Long id, Boolean aktiv, Authentication auth) {
        if (aktiv == null) {
            throw fehler("Bitte gib an, ob die Bankverbindung aktiv sein soll.");
        }
        LieferantBankverbindung vorhanden = lade(lieferantId, id);
        if (aktiv && !vorhanden.isAktiv() && !recht.darfGenehmigen(null, auth)) {
            vorhanden.hebeBestaetigungAuf();
        }
        vorhanden.setAktiv(aktiv);
        if (!aktiv) {
            vorhanden.setStandard(false);
        }
        return LieferantBankverbindungMapper.toDto(vorhanden);
    }

    private static void uebernimm(LieferantBankverbindungEingabe.Werte werte, LieferantBankverbindung ziel) {
        ziel.setIban(werte.iban());
        ziel.setBic(werte.bic());
        ziel.setKontoinhaber(werte.kontoinhaber());
        ziel.setBankName(werte.bankName());
    }

    private void bestaetige(LieferantBankverbindung b, Authentication auth) {
        b.bestaetige(FrontendUserPrincipal.anzeigenameAus(auth), LocalDateTime.now(clock));
    }

    private static ResponseStatusException standardOhneRecht() {
        return new ResponseStatusException(HttpStatus.FORBIDDEN, STANDARD_OHNE_RECHT);
    }

    /** Speichert; zwei gleichzeitige Anlagen derselben IBAN scheitern an der eindeutigen Spalte → 400. */
    private LieferantBankverbindung speichere(LieferantBankverbindung b) {
        LieferantBankverbindung gespeichert;
        try {
            gespeichert = repository.saveAndFlush(b);
        } catch (DataIntegrityViolationException e) {
            throw fehler(SCHON_VORHANDEN);
        }
        if (gespeichert.isStandard()) {
            repository.entferneStandardAusser(gespeichert.getLieferant().getId(), gespeichert.getId());
        }
        return gespeichert;
    }

    private LieferantBankverbindung lade(Long lieferantId, Long id) {
        return repository.findByIdAndLieferantId(id, lieferantId).orElseThrow(() ->
                lieferantenRepository.existsById(lieferantId)
                        ? new ResponseStatusException(HttpStatus.NOT_FOUND, "Bankverbindung nicht gefunden.")
                        : lieferantFehlt());
    }

    private ResponseStatusException lieferantFehlt() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Lieferant nicht gefunden.");
    }

    private static ResponseStatusException fehler(String meldung) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, meldung);
    }
}
