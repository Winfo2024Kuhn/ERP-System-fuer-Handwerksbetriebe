package org.example.kalkulationsprogramm.service.beleg;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKostenstellenAnteil;
import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.repository.BelegKostenstellenAnteilRepository;
import org.example.kalkulationsprogramm.repository.KostenstelleRepository;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Verteilt einen Beleg am PC auf mehrere Kostenstellen (#60): z. B. ein Tankbeleg zu 60 % auf eine Baustelle und zu
 * 40 % auf die Werkstatt. Ersetzt die bisherige Aufteilung vollständig. Läuft in der Transaktion von
 * {@link BelegBearbeitung}.
 */
@Component
@RequiredArgsConstructor
public class BelegKostenstellenAufteilung {

    private static final int MAX_BESCHREIBUNG = 255;

    private final BelegKostenstellenAnteilRepository anteilRepository;
    private final KostenstelleRepository kostenstelleRepository;

    /**
     * Prüft: je Eintrag eine Kostenstelle und genau eines von Prozent oder festem Betrag; Prozent zwischen 0 und 100,
     * zusammen höchstens 100; feste Beträge zusammen höchstens der zu buchende Nettobetrag (bei einem Mischbon nur
     * der Firmenanteil). Dann alte Anteile löschen und die neuen mit berechnetem Betrag anlegen.
     *
     * @throws IllegalArgumentException bei ungültiger Aufteilung oder unbekannter Kostenstelle (HTTP 400)
     */
    void ersetze(Beleg beleg, List<BelegDto.KostenstellenSplitDto> splits) {
        pruefe(beleg, splits);
        anteilRepository.deleteByBelegId(beleg.getId());

        // zugeordnetVon bleibt leer: validiertVon am Beleg genügt für die Nachvollziehbarkeit.
        int standardStartJahr = beleg.getBelegDatum() != null
                ? beleg.getBelegDatum().getYear()
                : LocalDate.now().getYear();
        for (BelegDto.KostenstellenSplitDto s : splits) {
            Kostenstelle ks = kostenstelleRepository.findById(s.getKostenstelleId()).orElse(null);
            if (ks == null) {
                throw new IllegalArgumentException("Kostenstelle " + s.getKostenstelleId() + " existiert nicht");
            }
            BelegKostenstellenAnteil anteil = new BelegKostenstellenAnteil();
            anteil.setBeleg(beleg);
            anteil.setKostenstelle(ks);
            anteil.setProzent(s.getProzent());
            anteil.setAbsoluterBetrag(s.getAbsoluterBetrag());
            anteil.setBeschreibung(s.getBeschreibung());
            anteil.setStreckungJahre(s.getStreckungJahre() != null && s.getStreckungJahre() > 0 ? s.getStreckungJahre() : 1);
            // Startjahr immer setzen, sonst zählte isStreckungAktivFuerJahr den Anteil in jedem Jahr.
            anteil.setStreckungStartJahr(s.getStreckungStartJahr() != null ? s.getStreckungStartJahr() : standardStartJahr);
            anteil.setZugeordnetVon(null);
            // Buchungsbetrag statt Originalbetrag: bei einem Mischbon nur der Firmenanteil (wie am Handy).
            anteil.berechneAnteil(beleg.getBuchungsbetragNetto(), beleg.getBuchungsbetragBrutto());
            anteilRepository.save(anteil);
        }
    }

    private static void pruefe(Beleg beleg, List<BelegDto.KostenstellenSplitDto> splits) {
        int prozentSumme = 0;
        BigDecimal betragSumme = BigDecimal.ZERO;
        for (BelegDto.KostenstellenSplitDto s : splits) {
            if (s.getKostenstelleId() == null) {
                throw new IllegalArgumentException("Kostenstelle pro Split-Eintrag ist Pflicht");
            }
            boolean hatProzent = s.getProzent() != null;
            boolean hatAbsolut = s.getAbsoluterBetrag() != null;
            if (hatProzent == hatAbsolut) {
                throw new IllegalArgumentException(
                        "Pro Split-Eintrag genau eines von prozent ODER absoluterBetrag setzen");
            }
            if (hatProzent) {
                if (s.getProzent() < 0 || s.getProzent() > 100) {
                    throw new IllegalArgumentException("Prozent muss zwischen 0 und 100 liegen");
                }
                prozentSumme += s.getProzent();
            }
            if (hatAbsolut) {
                betragSumme = betragSumme.add(s.getAbsoluterBetrag());
            }
            if (s.getBeschreibung() != null && s.getBeschreibung().length() > MAX_BESCHREIBUNG) {
                throw new IllegalArgumentException("Split-Beschreibung zu lang (max. 255 Zeichen)");
            }
        }
        if (prozentSumme > 100) {
            throw new IllegalArgumentException(
                    "Summe der Prozent-Anteile darf 100% nicht ueberschreiten (aktuell " + prozentSumme + "%)");
        }
        BigDecimal obergrenze = beleg.getBuchungsbetragNetto();
        if (obergrenze != null && betragSumme.compareTo(obergrenze) > 0) {
            throw new IllegalArgumentException(
                    "Summe der Betraege (" + betragSumme + ") darf den zu buchenden Belegbetrag ("
                            + obergrenze + ") nicht ueberschreiten");
        }
    }
}
