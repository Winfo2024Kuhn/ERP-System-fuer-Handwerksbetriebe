package org.example.kalkulationsprogramm.service.langzeitkrankmeldung;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Langzeitkrankmeldung;
import org.example.kalkulationsprogramm.domain.LangzeitkrankmeldungPhase;
import org.example.kalkulationsprogramm.domain.LangzeitkrankmeldungPhaseTyp;
import org.example.kalkulationsprogramm.domain.LangzeitkrankmeldungStatus;

/**
 * Wann welche Phase einer langen Krankheit gilt und wie die Phasen nachrücken, wenn die Meldung beendet, wieder
 * geöffnet, umgestellt oder eine Phase gelöscht wird. Rein, ohne Datenbank; ob das Ergebnis zulässig ist
 * (Überlappung, Lücke), prüft danach der {@code LangzeitkrankmeldungService}.
 */
public final class PhasenVerlauf {

    private PhasenVerlauf() {
    }

    public static List<LangzeitkrankmeldungPhase> sortiert(Collection<LangzeitkrankmeldungPhase> phasen) {
        return phasen.stream().sorted(Comparator.comparing(LangzeitkrankmeldungPhase::getVonDatum)).toList();
    }

    /** Die an diesem Tag geltende Phase oder {@code null}. */
    public static LangzeitkrankmeldungPhase amTag(Collection<LangzeitkrankmeldungPhase> phasen, LocalDate tag) {
        return phasen.stream()
                .filter(p -> !p.getVonDatum().isAfter(tag))
                .filter(p -> p.getBisDatum() == null || !p.getBisDatum().isBefore(tag))
                .min(Comparator.comparing(LangzeitkrankmeldungPhase::getVonDatum))
                .orElse(null);
    }

    /** Die Lohnfortzahlung ist vorbei, aber das Büro hat noch keine Folgephase angelegt (ab Tag 43). */
    public static boolean umstellungFaellig(Langzeitkrankmeldung meldung, LocalDate heute) {
        return heute.isAfter(meldung.getLohnfortzahlungBis()) && nurLohnfortzahlung(meldung);
    }

    /** Laufende Meldung, für die nach der Lohnfortzahlung noch nichts angelegt ist. */
    public static boolean nurLohnfortzahlung(Langzeitkrankmeldung meldung) {
        LangzeitkrankmeldungPhase letzte = letzte(meldung);
        return meldung.getStatus() == LangzeitkrankmeldungStatus.LAUFEND
                && letzte != null && letzte.getTyp() == LangzeitkrankmeldungPhaseTyp.LOHNFORTZAHLUNG;
    }

    /**
     * Zählt dieser Tag laut Meldung als krank? Von Beginn bis Ende, aber nicht während der Wiedereingliederung (dort wird
     * gestempelt). Tage ohne Phase, etwa nach Tag 42 vor dem Umstellen, zählen mit; nach einer Wiedereingliederung mit
     * Enddatum nicht, denn dann arbeitet er vermutlich wieder.
     */
    static boolean istKrankheitstag(Langzeitkrankmeldung meldung, LocalDate tag) {
        if (meldung.getStatus() == LangzeitkrankmeldungStatus.ABGEBROCHEN || tag.isBefore(meldung.getBeginn())
                || (meldung.getEnde() != null && tag.isAfter(meldung.getEnde()))) {
            return false;
        }
        LangzeitkrankmeldungPhase zuletztBegonnen = meldung.getPhasen().stream().filter(p -> !p.getVonDatum().isAfter(tag))
                .max(Comparator.comparing(LangzeitkrankmeldungPhase::getVonDatum)).orElse(null);
        return zuletztBegonnen == null || zuletztBegonnen.getTyp() != LangzeitkrankmeldungPhaseTyp.WIEDEREINGLIEDERUNG;
    }

    /** Länger als sechs Wochen krank und noch kein Gespräch zur Rückkehr angeboten (§ 167 Abs. 2 SGB IX), ab Tag 43. */
    public static boolean bemFaellig(Langzeitkrankmeldung meldung, LocalDate heute) {
        return meldung.getStatus() == LangzeitkrankmeldungStatus.LAUFEND && meldung.getBemAngebotenAm() == null
                && !heute.isBefore(meldung.getBeginn().plusDays(42));
    }

    /** Beenden: Phasen nach dem letzten Krankheitstag entfallen, länger geplante oder offene enden an ihm. */
    public static void kuerzeAuf(Langzeitkrankmeldung meldung, LocalDate letzterKrankheitstag) {
        meldung.getPhasen().removeIf(p -> p.getVonDatum().isAfter(letzterKrankheitstag));
        for (LangzeitkrankmeldungPhase phase : meldung.getPhasen()) {
            if (phase.getBisDatum() == null || phase.getBisDatum().isAfter(letzterKrankheitstag)) {
                phase.setBisDatum(letzterKrankheitstag);
            }
        }
    }

    /** Wieder öffnen: Die Lohnfortzahlung läuft wieder bis zu ihrem Stichtag, jede andere letzte Phase ist offen. */
    public static void oeffneLetzte(Langzeitkrankmeldung meldung) {
        LangzeitkrankmeldungPhase letzte = letzte(meldung);
        if (letzte == null) return;
        if (letzte.getTyp() == LangzeitkrankmeldungPhaseTyp.LOHNFORTZAHLUNG) {
            setzeLohnfortzahlungsEnde(meldung, letzte);
        } else {
            letzte.setBisDatum(null);
        }
    }

    /**
     * Umstellen: Beginnt eine neue Phase mitten in der letzten, endet diese am Vortag, auch wenn sie schon ein
     * Enddatum hatte. Startet die neue vor oder am Beginn der letzten, bleibt alles stehen und die Prüfung lehnt ab.
     */
    public static void beendeLetzteVor(Langzeitkrankmeldung meldung, LocalDate neuerBeginn) {
        LangzeitkrankmeldungPhase letzte = letzte(meldung);
        if (letzte == null || neuerBeginn == null || meldung.getStatus() != LangzeitkrankmeldungStatus.LAUFEND
                || !neuerBeginn.isAfter(letzte.getVonDatum())) {
            return;
        }
        if (letzte.getBisDatum() == null || !letzte.getBisDatum().isBefore(neuerBeginn)) {
            letzte.setBisDatum(neuerBeginn.minusDays(1));
        }
    }

    /**
     * Phase löschen. War es bei einer laufenden Meldung die letzte, gilt die davor wieder so lange wie vor dem
     * Umstellen: Lohnfortzahlung bis zum Stichtag, Krankengeld offen. Eine Stufe der Wiedereingliederung ist wieder
     * offen, wenn sie genau am Vortag endete: Die Oberfläche legt Stufen ohne Ende an, das Ende kam also von
     * {@link #beendeLetzteVor}. Sonst behält sie ihr Ende.
     */
    public static void entferne(Langzeitkrankmeldung meldung, LangzeitkrankmeldungPhase phase) {
        boolean warLetzte = phase == letzte(meldung);
        meldung.getPhasen().remove(phase);
        LangzeitkrankmeldungPhase letzte = letzte(meldung);
        if (!warLetzte || letzte == null || meldung.getStatus() != LangzeitkrankmeldungStatus.LAUFEND) return;
        switch (letzte.getTyp()) {
            case LOHNFORTZAHLUNG -> setzeLohnfortzahlungsEnde(meldung, letzte);
            case KRANKENGELD -> letzte.setBisDatum(null);
            case WIEDEREINGLIEDERUNG -> {
                if (phase.getVonDatum().minusDays(1).equals(letzte.getBisDatum())) letzte.setBisDatum(null);
            }
        }
    }

    /** Liegt der Stichtag vor dem Beginn der Phase (von Hand verschoben), bleibt ihr bisheriges Ende. */
    private static void setzeLohnfortzahlungsEnde(Langzeitkrankmeldung meldung, LangzeitkrankmeldungPhase lohnfortzahlung) {
        if (!meldung.getLohnfortzahlungBis().isBefore(lohnfortzahlung.getVonDatum())) {
            lohnfortzahlung.setBisDatum(meldung.getLohnfortzahlungBis());
        }
    }

    private static LangzeitkrankmeldungPhase letzte(Langzeitkrankmeldung meldung) {
        return meldung.getPhasen().stream().max(Comparator.comparing(LangzeitkrankmeldungPhase::getVonDatum)).orElse(null);
    }
}
