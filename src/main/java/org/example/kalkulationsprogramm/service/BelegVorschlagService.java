package org.example.kalkulationsprogramm.service;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.Sachkonto;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.SachkontoRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Schlägt für die Prüfung ein Sachkonto vor, ohne die bestätigte Zuordnung zu verändern. Vorschläge für die
 * Kostenstelle macht {@code service/beleg/KostenstellenVorschlag}; die ordnet man in Bestellungen zu.
 */
@Service
@RequiredArgsConstructor
public class BelegVorschlagService {
    private final BelegRepository belegRepository;
    private final SachkontoRepository sachkontoRepository;

    /** Reihenfolge: aktive KI-Zuordnung, geprüfte Historie des Lieferanten. */
    @Transactional(readOnly = true)
    public Vorschlag sachkonto(Beleg beleg) {
        Sachkonto kiKonto = beleg.getKiVorgeschlagenerSachkontoId() == null ? null
                : sachkontoRepository.findById(beleg.getKiVorgeschlagenerSachkontoId()).orElse(null);
        if (kiKonto != null && kiKonto.isAktiv()) {
            return vorschlag(kiKonto, Quelle.KI, kiBegruendung(beleg));
        }
        var lieferant = beleg.getLieferant();
        if (lieferant == null || lieferant.getId() == null) {
            return null;
        }
        // Höchstens 20 geprüfte Belege. Ein noch nicht gespeicherter Beleg hat keine ID zum Ausschließen.
        List<Sachkonto> historie = belegRepository.findLetzteGepruefteByLieferant(lieferant.getId(),
                        beleg.getId() != null ? beleg.getId() : 0L, PageRequest.of(0, 20)).stream()
                .map(Beleg::getSachkonto).filter(Objects::nonNull)
                .filter(k -> k.isAktiv() && k.getId() != null).toList();
        return ausHistorie(historie, lieferant.getLieferantenname());
    }

    /** Begründung zum KI-Vorschlag in einem Satz. */
    public static String kiBegruendung(Beleg beleg) {
        String text = beleg.getKiKostenkontoBegruendung();
        return text == null || text.isBlank() ? "Die KI schlägt das vor." : "Die KI schlägt das vor: " + text;
    }

    private static Vorschlag ausHistorie(List<Sachkonto> historie, String lieferantName) {
        // LinkedHashMap erhält die Reihenfolge der absteigend sortierten Historie: Bei Gleichstand gewinnt die jüngste.
        Map<Long, Long> haeufigkeiten = historie.stream().collect(
                Collectors.groupingBy(Sachkonto::getId, LinkedHashMap::new, Collectors.counting()));
        Long haeufigsteId = null;
        long anzahl = 0;
        for (var eintrag : haeufigkeiten.entrySet()) {
            if (eintrag.getValue() > anzahl) {
                haeufigsteId = eintrag.getKey();
                anzahl = eintrag.getValue();
            }
        }
        for (Sachkonto konto : historie) {
            if (konto.getId().equals(haeufigsteId)) {
                return vorschlag(konto, Quelle.HISTORIE,
                        "Bei " + lieferantName + " hast du zuletzt " + anzahl + "-mal dieses Konto genommen.");
            }
        }
        return null;
    }

    private static Vorschlag vorschlag(Sachkonto konto, Quelle quelle, String begruendung) {
        return new Vorschlag(konto.getId(), konto.getNummer(), konto.getBezeichnung(), quelle, begruendung);
    }

    public record Vorschlag(Long id, String nummer, String bezeichnung,
                            Quelle quelle, String begruendung) {}
    public enum Quelle { KI, HISTORIE, LIEFERANT_STANDARD }
}
