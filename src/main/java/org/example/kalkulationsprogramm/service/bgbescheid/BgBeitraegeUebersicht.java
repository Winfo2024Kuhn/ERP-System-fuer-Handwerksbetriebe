package org.example.kalkulationsprogramm.service.bgbescheid;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Year;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.bgbescheid.BgBeitragsJahrDto;
import org.example.kalkulationsprogramm.dto.bgbescheid.BgBescheidDto;
import org.example.kalkulationsprogramm.dto.bgbescheid.BgSatzHerkunft;
import org.example.kalkulationsprogramm.repository.BgBeitragsbescheidRepository;
import org.example.kalkulationsprogramm.repository.LohnabrechnungRepository;
import org.example.kalkulationsprogramm.repository.LohnsummeJeJahr;
import org.example.kalkulationsprogramm.util.SeitenAnfrage;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Übersicht „Unfallversicherung“: je Jahr Lohnsumme laut ERP, was ohne Bescheid hochgerechnet würde, und
 * der Bescheid. Jahre = Jahre mit Lohnabrechnungen ∪ Jahre mit Bescheid ∪ Vorjahr ∪ laufendes Jahr –
 * vereinigt, sortiert und geschnitten in der Datenbank. Je Seite eine Abfrage für die Jahre, eine für die
 * Anzahl, eine für die Bescheide, eine für die Lohnsummen und eine für die Anzahl Fassungen.
 * {@link #jahr} liefert dieselbe Zeile für genau ein Jahr (auch außerhalb der geladenen Seite).
 */
@Service
@RequiredArgsConstructor
public class BgBeitraegeUebersicht {

    static final int MAX_GROESSE = 30;
    private static final BigDecimal HUNDERT = BigDecimal.valueOf(100);
    private static final BigDecimal NULL_EURO = BigDecimal.ZERO.setScale(2);

    private final BgBeitragsbescheidRepository bescheidRepository;
    private final LohnabrechnungRepository lohnabrechnungRepository;
    private final BgSatzRegelLader regelLader;
    private final BgBescheidAnzeige anzeige;
    private final Clock clock;

    /**
     * Eine Seite Jahre, neueste zuerst. Begrenzung über {@link SeitenAnfrage} ({@code groesse} 1 …
     * {@value #MAX_GROESSE}); die Jahresliste selbst sortiert und schneidet die native Abfrage.
     */
    @Transactional(readOnly = true)
    public Seite<BgBeitragsJahrDto> seite(int seite, int groesse) {
        Pageable anfrage = SeitenAnfrage.von(seite, groesse, MAX_GROESSE, Sort.unsorted());
        int laufendesJahr = Year.now(clock).getValue();
        int vorjahr = laufendesJahr - 1;
        BgSatzRegel regel = regelLader.lade();

        long gesamt = bescheidRepository.anzahlJahre(vorjahr, laufendesJahr);
        // hinter der letzten Seite: leer, ohne Abfrage
        List<Integer> jahre = anfrage.getOffset() >= gesamt ? List.of()
                : bescheidRepository.jahreSeite(vorjahr, laufendesJahr, anfrage.getPageSize(),
                        (int) anfrage.getOffset());
        Map<Integer, BgBescheidDto> bescheide = jahre.isEmpty() ? Map.of()
                : anzeige.dtos(bescheidRepository.findByJahrIn(jahre));
        Map<Integer, BigDecimal> lohnsummen = lohnsummen(jahre);

        List<BgBeitragsJahrDto> zeilen = jahre.stream().map(jahr -> zeile(jahr, regel,
                lohnsummen.getOrDefault(jahr, NULL_EURO), bescheide.get(jahr))).toList();
        return new Seite<>(zeilen, gesamt, anfrage.getPageNumber(), anfrage.getPageSize());
    }

    /** Satz, mit dem Stundensatz-Rechner und Kalkulation im laufenden Jahr rechnen (Regel 3). */
    @Transactional(readOnly = true)
    public BgSatzHerkunft kalkulationssatz() {
        return regelLader.lade().fuerJahr(Year.now(clock).getValue());
    }

    /**
     * Eine Zeile für genau ein Jahr: Bescheid und Lohnsumme nur dieses Jahres. Ohne Lohn und ohne Bescheid
     * trotzdem eine Zeile (Lohnsumme 0, kein Bescheid).
     *
     * @param jahrText 2000 … laufendes Jahr + 1, sonst {@code UngueltigeEingabeException}
     */
    @Transactional(readOnly = true)
    public BgBeitragsJahrDto jahr(String jahrText) {
        int jahr = BgBescheidEingaben.jahr(jahrText, Year.now(clock).getValue());
        BgBescheidDto bescheid = bescheidRepository.findByJahr(jahr).map(anzeige::dto).orElse(null);
        BigDecimal lohnsumme = lohnsummen(List.of(jahr)).getOrDefault(jahr, NULL_EURO);
        return zeile(jahr, regelLader.lade(), lohnsumme, bescheid);
    }

    private static BgBeitragsJahrDto zeile(int jahr, BgSatzRegel regel, BigDecimal lohnsumme, BgBescheidDto bescheid) {
        BigDecimal prozent = regel.ohneEigenenBescheid(jahr).prozent();
        BigDecimal beitrag = lohnsumme.multiply(prozent).divide(HUNDERT, 2, RoundingMode.HALF_UP);
        return new BgBeitragsJahrDto(jahr, lohnsumme, prozent, beitrag, bescheid);
    }

    private Map<Integer, BigDecimal> lohnsummen(List<Integer> jahre) {
        Map<Integer, BigDecimal> jeJahr = new HashMap<>();
        if (jahre.isEmpty()) {
            return jeJahr;
        }
        for (LohnsummeJeJahr summe : lohnabrechnungRepository.bruttoSummeJeJahr(jahre)) {
            if (summe != null && summe.jahr() != null && summe.bruttoSumme() != null) {
                jeJahr.put(summe.jahr(), summe.bruttoSumme().setScale(2, RoundingMode.HALF_UP));
            }
        }
        return jeJahr;
    }
}
