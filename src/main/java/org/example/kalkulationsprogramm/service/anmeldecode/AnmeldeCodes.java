package org.example.kalkulationsprogramm.service.anmeldecode;

import java.util.Optional;
import java.util.UUID;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MitarbeiterArt;
import org.example.kalkulationsprogramm.dto.Mitarbeiter.AnmeldeCodeDto;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.service.mail.MailSecretService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Die eine Stelle für den Anmelde-Code der Handy-App: Mitarbeiter zum Code finden (auch mit Zeilensperre),
 * neuen Code erzeugen, Code fürs Büro wieder anzeigen.
 *
 * <p>Gespeichert wird nur der Hash ({@link AnmeldeCodeHash}, zum Suchen) und eine mit
 * {@code mail.credentials.encryption-key} verschlüsselte Fassung (zum Anzeigen); der Klartext nie. Ohne
 * eingerichteten Schlüssel gilt ein neuer Code trotzdem, lässt sich aber nur direkt beim Erzeugen einmal sehen.
 * Codes, Hashes und verschlüsselte Fassungen gehen nie in Logs oder Fehlermeldungen.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AnmeldeCodes {

    private final MitarbeiterRepository repository;
    private final MailSecretService verschluesselung;

    /**
     * Aktiver Mensch zu diesem Code (Groß-/Kleinschreibung und Leerraum egal), sonst leer.
     * Fehlt der Code oder ist er leer, kommt ohne Datenbankabfrage leer zurück – Aufrufer
     * brauchen keine eigene Prüfung davor.
     */
    @Transactional(readOnly = true)
    public Optional<Mitarbeiter> findeAktiven(String code) {
        String hash = AnmeldeCodeHash.von(code);
        return hash == null ? Optional.empty() : repository.findAktivenMenschZumAnmeldeCodeHash(hash);
    }

    /**
     * Wie {@link #findeAktiven}, sperrt die Zeile aber bis zum Ende der Transaktion (Start/Stop/Pause
     * nacheinander statt gleichzeitig). Nur innerhalb einer laufenden Transaktion sinnvoll.
     */
    @Transactional
    public Optional<Mitarbeiter> findeAktivenZumSperren(String code) {
        String hash = AnmeldeCodeHash.von(code);
        return hash == null ? Optional.empty() : repository.findAktivenMenschZumAnmeldeCodeHashForUpdate(hash);
    }

    /** Stand des Codes fürs Büro. 404, wenn es den Mitarbeiter nicht gibt oder er ein System-Mitarbeiter ist. */
    @Transactional(readOnly = true)
    public AnmeldeCodeDto zeige(Long mitarbeiterId) {
        Mitarbeiter mitarbeiter = mensch(mitarbeiterId);
        if (mitarbeiter.getAnmeldeCodeHash() == null) {
            return AnmeldeCodeDto.keiner();
        }
        return entschluessle(mitarbeiter).map(code -> new AnmeldeCodeDto(true, true, code))
                .orElseGet(AnmeldeCodeDto::nichtAnzeigbar);
    }

    /** Code für den QR-Code: nur, wenn es einen gibt und er anzeigbar ist. */
    @Transactional(readOnly = true)
    public Optional<String> anzeigbarerCode(Long mitarbeiterId) {
        return repository.findById(mitarbeiterId)
                .filter(m -> m.getArt() == MitarbeiterArt.MENSCH && m.getAnmeldeCodeHash() != null)
                .flatMap(this::entschluessle);
    }

    /**
     * Neuer Code („Handy verloren“): ersetzt Hash und verschlüsselte Fassung, der alte Code meldet ab sofort
     * niemanden mehr an. Ohne Schlüssel enthält nur diese Antwort den Code ({@code anzeigbar = false}).
     *
     * @param handelnderBenutzerId ID des angemeldeten Büro-Benutzers, nur fürs Protokoll (darf {@code null} sein)
     */
    @Transactional
    public AnmeldeCodeDto erneuere(Long mitarbeiterId, Long handelnderBenutzerId) {
        Mitarbeiter mitarbeiter = mensch(mitarbeiterId);
        String code = UUID.randomUUID().toString();
        boolean anzeigbar = verschluesselung.isConfigured();
        mitarbeiter.setAnmeldeCodeHash(AnmeldeCodeHash.von(code));
        mitarbeiter.setAnmeldeCodeVerschluesselt(anzeigbar ? verschluesselung.encrypt(code) : null);
        repository.save(mitarbeiter);
        // Nur IDs, nie Code, Hash oder Namen.
        log.info("[AnmeldeCodes] Neuer Anmelde-Code für Mitarbeiter {} erzeugt (Benutzer {}).", mitarbeiterId,
                handelnderBenutzerId);
        return new AnmeldeCodeDto(true, anzeigbar, code);
    }

    private Mitarbeiter mensch(Long mitarbeiterId) {
        return repository.findById(mitarbeiterId)
                .filter(m -> m.getArt() == MitarbeiterArt.MENSCH)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Mitarbeiter nicht gefunden."));
    }

    /** Entschlüsselt die gespeicherte Fassung; nur wenn sie lesbar ist und zum gültigen Hash passt. */
    private Optional<String> entschluessle(Mitarbeiter mitarbeiter) {
        String verschluesselt = mitarbeiter.getAnmeldeCodeVerschluesselt();
        if (verschluesselt == null || verschluesselt.isBlank() || !verschluesselung.isConfigured()) {
            return Optional.empty();
        }
        try {
            String code = verschluesselung.decrypt(verschluesselt);
            return code != null && AnmeldeCodeHash.von(code).equals(mitarbeiter.getAnmeldeCodeHash())
                    ? Optional.of(code)
                    : Optional.empty();
        } catch (IllegalStateException nichtLesbar) {
            // Anderer Schlüssel oder beschädigt: Code gilt weiter, ist aber nicht mehr anzeigbar.
            return Optional.empty();
        }
    }
}
