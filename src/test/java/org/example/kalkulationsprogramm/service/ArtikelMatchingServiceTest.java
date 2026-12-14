package org.example.kalkulationsprogramm.service;

import org.example.kalkulationsprogramm.domain.Artikel;
import org.example.kalkulationsprogramm.repository.ArtikelRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@Import(ArtikelMatchingService.class)
class ArtikelMatchingServiceTest {

    @Autowired
    private ArtikelRepository artikelRepository;

    @Autowired
    private ArtikelMatchingService artikelMatchingService;

    @Test
    void findetBestenTrefferNachAehnlichkeit() {
        Artikel a1 = new Artikel();
        a1.setProduktname("Quadratrohr 50X3");
        a1.setProduktlinie("EN 10305-5");
        artikelRepository.save(a1);

        Artikel a2 = new Artikel();
        a2.setProduktname("Rundrohr 50X3");
        a2.setProduktlinie("EN 10219");
        artikelRepository.save(a2);

        List<Artikel> treffer = artikelMatchingService.findeBesteTreffer("Quadratrohr 50X3", "EN 10305-5");

        assertThat(treffer).isNotEmpty();
        assertThat(treffer.getFirst().getProduktname()).isEqualTo("Quadratrohr 50X3");
    }
}
