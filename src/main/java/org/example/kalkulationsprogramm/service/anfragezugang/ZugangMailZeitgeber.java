package org.example.kalkulationsprogramm.service.anfragezugang;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.AnfrageZugangMail;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.service.mail.AnfrageMailVersand;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Verschickt wartende Mails, sobald sie fällig sind. Während des Versands ist die Adresse gesperrt
 * ({@link ZugangVorgaenge}), aber keine Datenbankverbindung belegt. Ohne Einrichtung fragt er nichts ab.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class ZugangMailZeitgeber {

    private final AnfrageZugangEinstellungen einstellungen;
    private final WartendeZugangMails wartende;
    private final ZugangVorgaenge vorgaenge;
    private final AnfrageRepository anfrageRepository;
    private final MitarbeiterRepository mitarbeiterRepository;
    private final AnfrageMailVersand mailVersand;
    private final ZugangNotizen notizen;

    /** Verschickt, aber der Eintrag ließ sich noch nicht löschen: nicht noch einmal verschicken. */
    private final Set<Long> schonVerschickt = ConcurrentHashMap.newKeySet();

    @Scheduled(initialDelay = 30_000, fixedDelay = 30_000)
    public void verschickeFaellige() {
        if (!einstellungen.eingerichtet()) {
            return;
        }
        for (AnfrageZugangMail mail : wartende.faellige()) {
            try {
                // Wird gerade freigegeben oder entzogen, ist die Mail beim nächsten Takt dran.
                vorgaenge.wennFrei(ZugangStand.schluessel(mail.getEmail()), () -> bearbeite(mail));
            } catch (RuntimeException e) {
                log.error("Anfrage {}: Wartende Mail zur Freigabe nicht bearbeitet ({})", mail.getAnfrageId(),
                        e.getClass().getSimpleName());
            }
        }
    }

    private void bearbeite(AnfrageZugangMail mail) {
        if (schonVerschickt.contains(mail.getId())) {
            loescheVerschickte(mail);
            return;
        }
        wartende.beginneVersuch(mail.getId()).ifPresent(versuch -> anfrageRepository.findById(versuch.mail().getAnfrageId())
                .ifPresent(anfrage -> versuche(anfrage, versuch)));
    }

    private void versuche(Anfrage anfrage, WartendeZugangMails.Versuch versuch) {
        AnfrageZugangMail mail = versuch.mail();
        if (!AnfrageAdressen.enthaelt(anfrage, mail.getEmail())) {
            log.info("Anfrage {}: Wartende Mail verworfen, die Adresse steht nicht mehr in der Anfrage.", anfrage.getId());
            wartende.loesche(mail);
            return;
        }
        boolean verschickt = versuch.sendbar() && mailVersand.versende(anfrage, ZugangMailText.vonWartender(mail));
        if (verschickt) {
            schonVerschickt.add(mail.getId());
            loescheVerschickte(mail);
        } else if (versuch.istLetzter()) {
            wartende.loesche(mail);
            notizen.notiere(anfrage, mitarbeiterRepository.findById(mail.getMitarbeiterId()).orElse(null),
                    einstellungen.bezeichnung() + ": Die Mail an " + mail.getEmail()
                            + " ging nicht raus. Bitte noch einmal verlängern oder selbst schreiben.");
        }
    }

    private void loescheVerschickte(AnfrageZugangMail mail) {
        wartende.loesche(mail);
        schonVerschickt.remove(mail.getId());
    }
}
