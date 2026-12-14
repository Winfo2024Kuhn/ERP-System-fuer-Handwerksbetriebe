package org.example.kalkulationsprogramm.service;

import lombok.AllArgsConstructor;
import org.example.kalkulationsprogramm.domain.Artikel;
import org.example.kalkulationsprogramm.repository.ArtikelRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import org.apache.commons.text.similarity.JaroWinklerSimilarity;

/**
 * Hilfsservice, der ausgehend von Produktinformationen passende Artikel vorschlägt.
 */
@Service
@AllArgsConstructor
public class ArtikelMatchingService {

    private final ArtikelRepository artikelRepository;

    private final JaroWinklerSimilarity jaro = new JaroWinklerSimilarity();

    /**
     * Liefert eine Liste von maximal fünf Artikeln, die anhand einer Jaro-Winkler-Ähnlichkeit
     * am besten zu den übergebenen Produktdaten passen.
     */
    @Transactional(readOnly = true)
    public List<Artikel> findeBesteTreffer(String produktname, String produktlinie) {
        List<Artikel> kandidaten = artikelRepository.findAll();
        return kandidaten.stream()
                .sorted(Comparator.comparingDouble(
                        a -> -score(produktname, produktlinie, a.getProduktname(), a.getProduktlinie())))
                .limit(5)
                .toList();
    }

    private double score(String name, String line, String artName, String artLine) {
        return similarity(name, artName) * 0.7 + similarity(line, artLine) * 0.3;
    }

    private double similarity(String a, String b) {
        if (a == null || b == null) return 0;
        return jaro.apply(a.toLowerCase(), b.toLowerCase());
    }
}
