package org.example.kalkulationsprogramm.service.terminkalender;

import java.util.List;

import org.example.kalkulationsprogramm.domain.KalenderEintrag;
import org.example.kalkulationsprogramm.domain.KalenderEintragArt;
import org.example.kalkulationsprogramm.repository.KalenderEintragRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Vor dem Löschen einer Anfrage: Der Rückmelde-Termin ({@link KalenderEintragArt#ANFRAGE_FRIST}) hat ohne Anfrage
 * keinen Sinn und wird gelöscht; von Hand angelegte Termine bleiben und verlieren nur den Bezug zur Anfrage.
 * Sonst scheitert das Löschen am Fremdschlüssel {@code kalender_eintrag.anfrage_id} – und danach auch das
 * Mitlöschen eines verwaisten Kunden, weil der Rückmelde-Termin auf ihn zeigt.
 *
 * <p>Bewusst über die Entitäten statt per Massen-DELETE: so räumt Hibernate auch die Teilnehmer-Zuordnungen weg.
 */
@Service
@RequiredArgsConstructor
public class AnfrageKalenderBereinigung {

    private final KalenderEintragRepository kalenderEintragRepository;

    @Transactional
    public void vorDemLoeschen(Long anfrageId) {
        List<KalenderEintrag> eintraege = kalenderEintragRepository.findByAnfrageIdOrderByDatumDesc(anfrageId);
        for (KalenderEintrag eintrag : eintraege) {
            if (eintrag.getArt() == KalenderEintragArt.ANFRAGE_FRIST) {
                kalenderEintragRepository.delete(eintrag);
            } else {
                eintrag.setAnfrage(null);
            }
        }
        kalenderEintragRepository.flush();
    }
}
