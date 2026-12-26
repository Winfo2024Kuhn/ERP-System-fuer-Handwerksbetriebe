package org.example.kalkulationsprogramm.service.abwesenheit;

import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.OutOfOfficeSchedule;
import org.example.kalkulationsprogramm.dto.abwesenheit.AbwesenheitSpeichern;
import org.example.kalkulationsprogramm.repository.OooReplyLogRepository;
import org.example.kalkulationsprogramm.repository.OutOfOfficeScheduleRepository;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/** Speichert und löscht Notizen – für persönliche und die des Betriebs gleich. Läuft in der Transaktion des Aufrufers. */
@Component
@RequiredArgsConstructor
class AbwesenheitSpeicherung {

    private final OutOfOfficeScheduleRepository notizen;
    private final OooReplyLogRepository protokoll;

    /** Übernimmt geprüfte Angaben ({@link AbwesenheitPruefung}). Ab jetzt gilt die aktuelle Signatur statt einer festen. */
    OutOfOfficeSchedule speichern(OutOfOfficeSchedule notiz, AbwesenheitSpeichern eingabe, String titel) {
        if (notiz.getId() != null && ganzNeuerZeitraum(notiz, eingabe.von(), eingabe.bis())) {
            // Notiz vom Vorjahr wiederverwendet: Wer damals eine Antwort bekam, soll wieder eine bekommen.
            protokoll.loescheFuerNotiz(notiz.getId());
        }
        notiz.setTitle(titel);
        notiz.setStartAt(eingabe.von());
        notiz.setEndAt(eingabe.bis());
        notiz.setActive(eingabe.aktiv());
        notiz.setSubjectTemplate(AbwesenheitText.betreffZumSpeichern(eingabe.betreff()));
        notiz.setBodyTemplate(AbwesenheitText.nachrichtZumSpeichern(eingabe.nachricht()));
        notiz.setSignature(null);
        notiz.setSignaturAnhaengen(eingabe.signaturAnhaengen());
        return notizen.saveAndFlush(notiz);
    }

    void loeschen(OutOfOfficeSchedule notiz) {
        protokoll.loescheFuerNotiz(notiz.getId());
        notizen.delete(notiz);
    }

    private static boolean ganzNeuerZeitraum(OutOfOfficeSchedule alt, LocalDate von, LocalDate bis) {
        return von.isAfter(alt.getEndAt()) || bis.isBefore(alt.getStartAt());
    }
}
