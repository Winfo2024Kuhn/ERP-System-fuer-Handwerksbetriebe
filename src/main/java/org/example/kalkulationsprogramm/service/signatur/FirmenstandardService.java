package org.example.kalkulationsprogramm.service.signatur;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.SignaturFirmenstandard;
import org.example.kalkulationsprogramm.dto.signatur.FirmenstandardDto;
import org.example.kalkulationsprogramm.dto.signatur.SignaturDaten;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.SignaturFirmenstandardRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Der Firmenstandard für Signaturen: ein Design für alle, festgelegt vom Admin. Beim Speichern werden in derselben
 * Transaktion die Signaturen aller aktiven Benutzer erneuert – entweder alles oder nichts.
 */
@Service
@RequiredArgsConstructor
public class FirmenstandardService {

    private final SignaturFirmenstandardRepository repository;
    private final SignaturVorbelegung vorbelegung;
    private final SignaturAbgleich abgleich;
    private final Clock clock;

    @Transactional(readOnly = true)
    public FirmenstandardDto laden() {
        return repository.finde().map(FirmenstandardService::zuDto)
                .orElseGet(() -> new FirmenstandardDto(false, vorbelegung.entwurf(), false, false, null, null, null));
    }

    /** @param geaendertVon Anzeigename des angemeldeten Admins */
    @Transactional
    public FirmenstandardDto.Gespeichert speichern(FirmenstandardDto.Speichern eingabe, String geaendertVon) {
        if (eingabe == null) {
            throw new UngueltigeEingabeException("Es fehlen die Angaben zur Signatur.");
        }
        SignaturDaten daten = SignaturVorbelegung.ohnePerson(SignaturDatenPruefung.zumSpeichern(eingabe.daten()));
        if (daten.firma().isBlank()) {
            throw new UngueltigeEingabeException("Bitte trag den Firmennamen ein. Er steht in jeder Signatur.");
        }
        Optional<SignaturFirmenstandard> vorhanden = repository.finde();
        if (!Objects.equals(vorhanden.map(SignaturFirmenstandard::getVersion).orElse(null), eingabe.version())) {
            throw veraltet();
        }
        SignaturFirmenstandard zeile = vorhanden.orElseGet(SignaturFirmenstandard::new);
        zeile.setDaten(SignaturDatenJson.schreibe(daten));
        zeile.setHandyAusMitarbeiter(eingabe.handyAusMitarbeiter());
        zeile.setFestnetzAusMitarbeiter(eingabe.festnetzAusMitarbeiter());
        zeile.setGeaendertAm(LocalDateTime.now(clock));
        zeile.setGeaendertVon(geaendertVon);
        try {
            zeile = repository.saveAndFlush(zeile);
        } catch (OptimisticLockingFailureException | DataIntegrityViolationException e) {
            // Zwei Admins haben im selben Moment gespeichert.
            throw veraltet();
        }
        return new FirmenstandardDto.Gespeichert(zuDto(zeile), abgleich.alle());
    }

    /** Gespeicherter Firmenstandard; leer, solange keiner festgelegt ist. */
    @Transactional(readOnly = true)
    Optional<Firmenstandard> aktueller() {
        return repository.finde().map(Firmenstandard::aus);
    }

    /**
     * Wie {@link #aktueller()}, hält aber andere Speichernde bis zum Ende der Transaktion auf. Muss der erste
     * Datenbankzugriff sein: Wer vorher schon einen Stand geladen hat und dann wartet, arbeitet mit einem veralteten.
     */
    @Transactional
    Optional<Firmenstandard> gesperrt() {
        return repository.findeGesperrt(SignaturFirmenstandard.EINZIGE_ID).map(Firmenstandard::aus);
    }

    /** Gespeicherter Firmenstandard, sonst der Vorschlag mit ausgeschalteten Nummern-Schaltern. */
    @Transactional(readOnly = true)
    Firmenstandard aktuellerOderVorschlag() {
        return aktueller().orElseGet(() -> new Firmenstandard(vorbelegung.entwurf(), false, false));
    }

    private static ResponseStatusException veraltet() {
        return new ResponseStatusException(HttpStatus.CONFLICT,
                "Jemand anders hat den Firmenstandard gerade geändert. Lade die Seite neu und trag deine Änderung noch einmal ein.");
    }

    private static FirmenstandardDto zuDto(SignaturFirmenstandard z) {
        Firmenstandard s = Firmenstandard.aus(z);
        return new FirmenstandardDto(true, s.daten(), s.handyAusMitarbeiter(), s.festnetzAusMitarbeiter(),
                z.getGeaendertAm(), z.getGeaendertVon(), z.getVersion());
    }
}
