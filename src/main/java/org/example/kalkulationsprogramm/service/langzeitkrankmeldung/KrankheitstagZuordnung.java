package org.example.kalkulationsprogramm.service.langzeitkrankmeldung;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

import org.example.kalkulationsprogramm.domain.Abwesenheit;
import org.example.kalkulationsprogramm.domain.AbwesenheitsTyp;
import org.example.kalkulationsprogramm.domain.Langzeitkrankmeldung;
import org.example.kalkulationsprogramm.domain.LangzeitkrankmeldungPhase;
import org.example.kalkulationsprogramm.domain.LangzeitkrankmeldungStatus;
import org.example.kalkulationsprogramm.repository.AbwesenheitRepository;
import org.example.kalkulationsprogramm.repository.LangzeitkrankmeldungPhaseRepository;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Die eine Stelle, die gebuchte Krankheitstage ({@link Abwesenheit}, Typ {@code KRANKHEIT}) der Phase einer langen
 * Krankheit zuordnet. Daran hängt, ob ein Tag in Monatsabschluss, DATEV und Verrechnungslohn als Krankheit,
 * Krankengeld oder Wiedereingliederung zählt. Läuft in der Transaktion des Aufrufers.
 */
@Component
@RequiredArgsConstructor
public class KrankheitstagZuordnung {

    /** Letzter Tag, den eine Abfrage „ab Beginn, ohne Ende“ nennt; {@code LocalDate.MAX} passt nicht in eine DATE-Spalte. */
    private static final LocalDate OHNE_ENDE = LocalDate.of(9999, 12, 31);

    private final AbwesenheitRepository abwesenheitRepository;
    private final LangzeitkrankmeldungPhaseRepository phaseRepository;

    /**
     * Vor dem Speichern neu gebuchter Tage <b>eines</b> Mitarbeiters aufrufen: setzt Meldung und Phase der
     * Krankheitstage. Eine Abfrage für alle Tage, andere Abwesenheiten bleiben unberührt.
     */
    public void ordneNeueZu(Collection<Abwesenheit> neue) {
        List<Abwesenheit> krankheitstage = neue.stream().filter(a -> a.getTyp() == AbwesenheitsTyp.KRANKHEIT).toList();
        if (krankheitstage.isEmpty()) return;
        LocalDate von = krankheitstage.stream().map(Abwesenheit::getDatum).min(LocalDate::compareTo).orElseThrow();
        LocalDate bis = krankheitstage.stream().map(Abwesenheit::getDatum).max(LocalDate::compareTo).orElseThrow();
        List<LangzeitkrankmeldungPhase> phasen = phaseRepository.findImZeitraum(
                krankheitstage.getFirst().getMitarbeiter().getId(), von, bis);
        for (Abwesenheit tag : krankheitstage) {
            setze(tag, PhasenVerlauf.amTag(phasen, tag.getDatum()));
        }
    }

    /**
     * Nach dem Speichern einer Meldung: ordnet alle schon gebuchten Krankheitstage ab Beginn neu zu, auch künftige.
     * Tage ohne Phase (nach dem Ende, zurückgenommene Meldung) werden gelöst, aber nur, wenn sie zu dieser Meldung
     * gehörten; Tage einer anderen Meldung bleiben, wie sie sind.
     *
     * @return die Tage, deren Zuordnung sich geändert hat
     */
    public List<LocalDate> ordneNeuZu(Langzeitkrankmeldung meldung) {
        List<LangzeitkrankmeldungPhase> phasen = meldung.getStatus() == LangzeitkrankmeldungStatus.ABGEBROCHEN
                ? List.of() : meldung.getPhasen();
        List<Abwesenheit> geaendert = new ArrayList<>();
        for (Abwesenheit tag : abwesenheitRepository.findByMitarbeiterIdAndTypAndDatumBetween(
                meldung.getMitarbeiter().getId(), AbwesenheitsTyp.KRANKHEIT, meldung.getBeginn(), OHNE_ENDE)) {
            LangzeitkrankmeldungPhase phase = PhasenVerlauf.amTag(phasen, tag.getDatum());
            if (phase == null ? gehoertZu(tag, meldung) : tag.getLangzeitkrankmeldungPhase() != phase) {
                setze(tag, phase);
                geaendert.add(tag);
            }
        }
        abwesenheitRepository.saveAll(geaendert);
        return geaendert.stream().map(Abwesenheit::getDatum).toList();
    }

    private static boolean gehoertZu(Abwesenheit tag, Langzeitkrankmeldung meldung) {
        return tag.getLangzeitkrankmeldung() != null
                && Objects.equals(tag.getLangzeitkrankmeldung().getId(), meldung.getId());
    }

    private static void setze(Abwesenheit tag, LangzeitkrankmeldungPhase phase) {
        tag.setLangzeitkrankmeldung(phase == null ? null : phase.getLangzeitkrankmeldung());
        tag.setLangzeitkrankmeldungPhase(phase);
    }
}
