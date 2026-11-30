package org.example.kalkulationsprogramm.service.verrechnungslohn;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.LangzeitkrankmeldungPhase;
import org.example.kalkulationsprogramm.domain.LangzeitkrankmeldungPhaseTyp;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MitarbeiterArt;
import org.example.kalkulationsprogramm.domain.ZeitkontoVersion;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.Modus;
import org.example.kalkulationsprogramm.repository.LangzeitkrankmeldungPhaseRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.repository.ZeitkontoVersionRepository;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Lädt die aktiven Menschen (keine System-Mitarbeiter) und je Mitarbeiter die Jahresdaten, die
 * Lohn- und Stunden-Block teilen. Bewusst OHNE TagesSollService: kalkulatorisches Jahres-Normalsoll
 * aus Vertragsversionen; der heutige Schalter fuehrtZeitkonto entfernt keine historischen Werte.
 */
@Component
@RequiredArgsConstructor
public class MitarbeiterJahrLader {

    private final MitarbeiterRepository mitarbeiterRepository;
    private final ZeitkontoVersionRepository zeitkontoVersionRepository;
    private final LangzeitkrankmeldungPhaseRepository phaseRepository;

    public List<Mitarbeiter> aktiveMenschen() {
        return mitarbeiterRepository.findByAktivTrue().stream()
                .filter(ma -> ma.getArt() == MitarbeiterArt.MENSCH).toList();
    }

    public MitarbeiterJahr lade(Mitarbeiter ma, int jahr, Modus modus) {
        LocalDate jahresStart = LocalDate.of(jahr, 1, 1);
        LocalDate jahresEnde = LocalDate.of(jahr, 12, 31);
        Map<LocalDate, ZeitkontoVersion> versionen = new HashMap<>();
        for (ZeitkontoVersion v : zeitkontoVersionRepository.findImZeitraum(ma.getId(), jahresStart, jahresEnde)) {
            LocalDate von = v.getGueltigVon().isBefore(jahresStart) ? jahresStart : v.getGueltigVon();
            LocalDate bis = v.getGueltigBis() == null || v.getGueltigBis().isAfter(jahresEnde)
                    ? jahresEnde : v.getGueltigBis();
            for (LocalDate tag = von; !tag.isAfter(bis); tag = tag.plusDays(1)) {
                versionen.put(tag, v);
            }
        }
        return new MitarbeiterJahr(ma, jahr, modus, versionen, ausgeklammerteTage(ma.getId(), jahresStart, jahresEnde));
    }

    /**
     * Kalendertage im Zeitraum [von, bis], die zu einer Krankengeld- oder
     * Wiedereingliederungsphase des Mitarbeiters gehoeren (Langzeitkrankmeldung,
     * Task 13). Eine Abfrage je Mitarbeiter, ausserhalb jeder Tagesschleife.
     */
    private Set<LocalDate> ausgeklammerteTage(Long mitarbeiterId, LocalDate von, LocalDate bis) {
        List<LangzeitkrankmeldungPhase> phasen = phaseRepository.findImZeitraum(mitarbeiterId, von, bis);
        Set<LocalDate> tage = new HashSet<>();
        for (LangzeitkrankmeldungPhase phase : phasen) {
            if (phase.getTyp() != LangzeitkrankmeldungPhaseTyp.KRANKENGELD
                    && phase.getTyp() != LangzeitkrankmeldungPhaseTyp.WIEDEREINGLIEDERUNG) {
                continue;
            }
            LocalDate phasenVon = phase.getVonDatum().isAfter(von) ? phase.getVonDatum() : von;
            LocalDate phasenBisRoh = phase.getBisDatum();
            LocalDate phasenBis = (phasenBisRoh == null || phasenBisRoh.isAfter(bis)) ? bis : phasenBisRoh;
            for (LocalDate d = phasenVon; !d.isAfter(phasenBis); d = d.plusDays(1)) {
                tage.add(d);
            }
        }
        return tage;
    }
}
