package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.junit.jupiter.api.Test;

import jakarta.persistence.EntityManager;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

/**
 * Offene Posten der Eingangsrechnungen: Ob eine Rechnung offen ist, entscheidet
 * allein {@code bezahlt}. Das Hinweis-Flag {@code bereitsGezahlt} (automatisch
 * erkannt) darf eine nicht bezahlte Rechnung nicht verstecken.
 */
@DataJpaTest
class OffenePostenEingangRepositoryTest {

    private final LieferantenRepository lieferantenRepository;
    private final LieferantDokumentRepository dokumentRepository;
    private final LieferantGeschaeftsdokumentRepository repository;
    private final EntityManager entityManager;

    @Autowired
    OffenePostenEingangRepositoryTest(LieferantenRepository lieferantenRepository,
            LieferantDokumentRepository dokumentRepository,
            LieferantGeschaeftsdokumentRepository repository,
            EntityManager entityManager) {
        this.lieferantenRepository = lieferantenRepository;
        this.dokumentRepository = dokumentRepository;
        this.repository = repository;
        this.entityManager = entityManager;
    }

    @Test
    void offenIstAllesMitBezahltFalseAuchWennFruehereAutomatikBereitsGezahltGesetztHat() {
        speichern("RE-OFFEN", false, false);
        speichern("RE-AUTO-ALT", false, true);
        speichern("RE-BEZAHLT", true, true);

        assertThat(repository.findAllOffeneEingangsrechnungen())
                .extracting(LieferantGeschaeftsdokument::getDokumentNummer)
                .containsExactlyInAnyOrder("RE-OFFEN", "RE-AUTO-ALT");
        assertThat(repository.findAllOffeneGenehmigte())
                .extracting(LieferantGeschaeftsdokument::getDokumentNummer)
                .containsExactlyInAnyOrder("RE-OFFEN", "RE-AUTO-ALT");
    }

    @Test
    void neuAngelegtBisZumLadenAusDerDatenbank() {
        LieferantGeschaeftsdokument gespeichert = speichern("RE-NEU", false, false);
        // Nach persist im selben Persistenzkontext: weiterhin dasselbe, neu angelegte Objekt
        assertThat(gespeichert.istNeuAngelegt()).isTrue();
        assertThat(repository.findById(gespeichert.getId()).orElseThrow().istNeuAngelegt()).isTrue();

        entityManager.clear();
        LieferantGeschaeftsdokument geladen = repository.findById(gespeichert.getId()).orElseThrow();

        assertThat(geladen.istNeuAngelegt()).isFalse();
        // Die Automatik ändert einen geladenen Datensatz nicht mehr
        geladen.markiereAutomatischBezahlt(LocalDate.of(2026, 12, 2));
        assertThat(geladen.getBezahlt()).isFalse();
        assertThat(geladen.getBereitsGezahlt()).isFalse();
    }

    private LieferantGeschaeftsdokument speichern(String nummer, boolean bezahlt, boolean bereitsGezahlt) {
        var lieferant = new Lieferanten();
        lieferant.setLieferantenname("Musterhandel " + nummer);
        lieferantenRepository.saveAndFlush(lieferant);
        var dokument = new LieferantDokument();
        dokument.setLieferant(lieferant);
        dokument.setTyp(LieferantDokumentTyp.RECHNUNG);
        dokument.setOriginalDateiname(nummer + ".pdf");
        dokument.setGespeicherterDateiname(nummer + ".pdf");
        dokumentRepository.saveAndFlush(dokument);
        var daten = new LieferantGeschaeftsdokument();
        daten.setDokument(dokument);
        daten.setDokumentNummer(nummer);
        daten.setDokumentDatum(LocalDate.of(2026, 11, 24));
        daten.setBetragBrutto(new BigDecimal("119.00"));
        daten.setBezahlt(bezahlt);
        daten.setBereitsGezahlt(bereitsGezahlt);
        daten.setGenehmigt(true);
        return repository.saveAndFlush(daten);
    }
}
