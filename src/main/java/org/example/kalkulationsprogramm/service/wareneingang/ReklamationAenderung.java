package org.example.kalkulationsprogramm.service.wareneingang;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.LieferantReklamation;
import org.example.kalkulationsprogramm.domain.ReklamationStatus;
import org.example.kalkulationsprogramm.domain.WareneingangKontrolle;
import org.example.kalkulationsprogramm.domain.WareneingangVerlaufArt;
import org.example.kalkulationsprogramm.repository.LieferantReklamationRepository;
import org.example.kalkulationsprogramm.service.AngemeldeterMitarbeiterService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Status ändern und Löschen auf der Lieferantenseite. Kommt die Reklamation aus einer Wareneingangskontrolle, gehört
 * sie zum Nachweis: Sie lässt sich nicht löschen, und jeder Wechsel steht im Verlauf. Vom Status hängt ab, ob die
 * Lieferung geklärt und die Rechnung frei ist.
 */
@Service
@RequiredArgsConstructor
public class ReklamationAenderung {

    private final LieferantReklamationRepository reklamationen;
    private final KontrolleSperre sperre;
    private final AngemeldeterMitarbeiterService angemeldeterMitarbeiter;
    private final WareneingangVerlaufBuch verlauf;

    /**
     * @return {@code false}, wenn es die Reklamation nicht gibt
     * @throws org.springframework.web.server.ResponseStatusException 409, wenn sie wieder geöffnet werden soll, obwohl
     *                                                                an der Kontrolle schon eine neuere hängt
     */
    @Transactional
    public boolean aendereStatus(Long id, ReklamationStatus status, Authentication anmeldung) {
        WareneingangKontrolle kontrolle = sperre.holeZuReklamation(id).orElse(null);
        LieferantReklamation reklamation = reklamationen.findById(id).orElse(null);
        if (reklamation == null) {
            return false;
        }
        ReklamationStatus vorher = reklamation.getStatus();
        if (kontrolle != null && vorher != status) {
            if (status.istOffen()) {
                pruefeOeffnen(kontrolle, id);
                kontrolle.vergissKlaerung();
            }
            sperre.zaehleHoch(kontrolle);
            verlauf.schreibe(kontrolle, angemeldeterMitarbeiter.handelnderMitarbeiter(anmeldung).orElse(null),
                    anmeldung, WareneingangVerlaufArt.REKLAMATION,
                    WareneingangVerlaufBuch.reklamation(reklamation) + " " + text(vorher, status));
        }
        reklamation.setStatus(status);
        return true;
    }

    /**
     * @return {@code false}, wenn es die Reklamation nicht gibt
     * @throws org.springframework.web.server.ResponseStatusException 409, wenn sie aus einer Kontrolle stammt
     */
    @Transactional
    public boolean loesche(Long id) {
        LieferantReklamation reklamation = reklamationen.findById(id).orElse(null);
        if (reklamation == null) {
            return false;
        }
        if (reklamation.stammtAusKontrolle()) {
            throw KontrolleSperre.konflikt("Diese Reklamation gehört zu einer Wareneingangskontrolle. Schließ sie ab, "
                    + "statt sie zu löschen.");
        }
        reklamationen.delete(reklamation);
        return true;
    }

    private static void pruefeOeffnen(WareneingangKontrolle kontrolle, Long id) {
        LieferantReklamation aktuelle = kontrolle.getReklamation();
        if (aktuelle != null && !aktuelle.getId().equals(id)) {
            throw KontrolleSperre.konflikt("Zu dieser Lieferung gibt es eine neuere Reklamation (Nr. "
                    + aktuelle.getId() + "). Mach bitte dort weiter.");
        }
    }

    private static String text(ReklamationStatus vorher, ReklamationStatus nachher) {
        return switch (nachher) {
            case OFFEN, IN_BEARBEITUNG -> vorher.istOffen()
                    ? (nachher == ReklamationStatus.OFFEN ? "wieder auf offen gesetzt." : "in Bearbeitung.")
                    : "wieder geöffnet.";
            case ABGESCHLOSSEN -> "abgeschlossen.";
            case STORNIERT -> "storniert.";
        };
    }
}
