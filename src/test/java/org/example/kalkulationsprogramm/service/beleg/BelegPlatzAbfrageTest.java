package org.example.kalkulationsprogramm.service.beleg;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

import jakarta.persistence.EntityManager;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.Sachkonto;
import org.example.kalkulationsprogramm.domain.SachkontoTyp;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.BelegausgabenRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

/**
 * Einige Regeln stehen zweimal, einmal in Java und einmal als Abfrage (bar, Kassenbon, kostenrelevant …). Hier laufen
 * beide Fassungen über alle Kombinationen und müssen dasselbe sagen.
 */
@DataJpaTest
class BelegPlatzAbfrageTest {

    @Autowired private EntityManager em;
    @Autowired private BelegRepository belege;
    private Lieferanten lieferant;

    @BeforeEach
    void lieferant() {
        lieferant = new Lieferanten();
        lieferant.setLieferantenname("Muster GmbH");
        em.persist(lieferant);
    }

    @Test
    void barUndKassenbon_javaUndAbfrageSindSichEinig() {
        for (BelegKategorie kategorie : BelegKategorie.values()) {
            for (Lieferanten von : new Lieferanten[] {null, lieferant}) {
                speichere(kategorie, von, null);
                for (LieferantDokumentTyp art : LieferantDokumentTyp.values()) {
                    speichere(kategorie, von, art);
                }
            }
        }

        assertThat(gefunden(BelegRepository.BAR)).containsExactlyElementsOf(laut(BelegPlatz::istBar)).isNotEmpty();
        assertThat(gefunden(BelegRepository.KASSENBON)).containsExactlyElementsOf(laut(BelegPlatz::istKassenbon))
                .isNotEmpty();
        // Die Listen verneinen beide: Kein Beleg darf dabei an einem NULL verloren gehen.
        assertThat(gefunden("NOT " + BelegRepository.BAR)).containsExactlyElementsOf(laut(b -> !BelegPlatz.istBar(b)));
        assertThat(gefunden("NOT " + BelegRepository.KASSENBON))
                .containsExactlyElementsOf(laut(b -> !BelegPlatz.istKassenbon(b)));
    }

    @Test
    void ungepruefteRechnung_javaUndAbfrageSindSichEinig() {
        for (BelegStatus status : BelegStatus.values()) {
            for (Lieferanten von : new Lieferanten[] {null, lieferant}) {
                for (LieferantDokumentTyp art : mitLeer()) {
                    speichere(b -> {
                        b.setStatus(status);
                        b.setLieferant(von);
                        b.setDokumentTyp(art);
                    });
                }
            }
        }

        assertThat(gefunden(BelegRepository.UNGEPRUEFTE_RECHNUNG))
                .containsExactlyElementsOf(laut(BelegPlatz::istUngepruefteRechnung)).isNotEmpty();
        assertThat(gefunden("NOT " + BelegRepository.UNGEPRUEFTE_RECHNUNG))
                .containsExactlyElementsOf(laut(b -> !BelegPlatz.istUngepruefteRechnung(b)));
        assertThat(laut(BelegPlatz::istUngepruefteRechnung).stream().map(id -> belege.findById(id).orElseThrow()))
                .allSatisfy(b -> assertThat(b.getStatus()).isEqualTo(BelegStatus.NEU))
                .noneMatch(BelegPlatz::istKassenbon);
    }

    /** „Nicht offen“ der Erfolgsanalyse: ausdrücklich unbezahlt, außer Bares und Kassenbons. */
    @Test
    void nichtOffen_javaUndAbfrageSindSichEinig() {
        for (Boolean bezahlt : new Boolean[] {null, true, false}) {
            for (BelegKategorie kategorie : BelegKategorie.values()) {
                for (Lieferanten von : new Lieferanten[] {null, lieferant}) {
                    for (LieferantDokumentTyp art : mitLeer()) {
                        speichere(b -> {
                            b.setBezahlt(bezahlt);
                            b.setBelegKategorie(kategorie);
                            b.setLieferant(von);
                            b.setDokumentTyp(art);
                        });
                    }
                }
            }
        }

        assertThat(gefunden(BelegausgabenRepository.NICHT_OFFEN)).containsExactlyElementsOf(
                laut(b -> !Boolean.FALSE.equals(b.getBezahlt()) || BelegZahlstand.istImmerBezahlt(b)));
    }

    private static List<LieferantDokumentTyp> mitLeer() {
        List<LieferantDokumentTyp> arten = new ArrayList<>(List.of(LieferantDokumentTyp.values()));
        arten.add(null);
        return arten;
    }

    @Test
    void bareinnahmeIstKeineAusgabe() {
        Beleg einnahme = new Beleg();
        einnahme.setBelegKategorie(BelegKategorie.KASSE_EINNAHME);

        assertThat(einnahme.istKostenrelevant()).isFalse();
    }

    @Test
    void kostenrelevant_javaUndAbfrageSindSichEinig() {
        Sachkonto lohn = konto("4120", "Löhne und Gehälter");
        Sachkonto werkzeug = konto("4980", "Werkzeug");
        Sachkonto ohneNummer = konto(null, "Selbst angelegt");
        for (BelegKategorie kategorie : BelegKategorie.values()) {
            for (Sachkonto konto : new Sachkonto[] {null, lohn, werkzeug, ohneNummer}) {
                for (Boolean umbuchung : new Boolean[] {false, true}) {
                    speichere(b -> {
                        b.setBelegKategorie(kategorie);
                        b.setSachkonto(konto);
                        b.setIstUmbuchung(umbuchung);
                    });
                }
            }
        }
        speichere(b -> b.setStatus(BelegStatus.VERWORFEN));
        speichere(b -> b.setStorniertDurchBelegId(1L));
        speichere(b -> b.setStornoFuerBelegId(1L));

        // Verworfenes und Storniertes nimmt nur die Abfrage heraus, in Java prüfen das die Aufrufer.
        Predicate<Beleg> gilt = b -> b.getStatus() != BelegStatus.VERWORFEN && !b.istStorniert()
                && b.getStornoFuerBelegId() == null;
        assertThat(gefunden(BelegRepository.KOSTENRELEVANT))
                .containsExactlyElementsOf(laut(gilt.and(Beleg::istKostenrelevant))).isNotEmpty();
    }

    private List<Long> gefunden(String bedingung) {
        return em.createQuery("SELECT b.id FROM Beleg b LEFT JOIN b.sachkonto sk WHERE " + bedingung
                + " ORDER BY b.id", Long.class).getResultList();
    }

    private List<Long> laut(Predicate<Beleg> regel) {
        return belege.findAll().stream().filter(regel).map(Beleg::getId).sorted().toList();
    }

    private void speichere(BelegKategorie kategorie, Lieferanten von, LieferantDokumentTyp art) {
        speichere(b -> {
            b.setBelegKategorie(kategorie);
            b.setLieferant(von);
            b.setDokumentTyp(art);
        });
    }

    private void speichere(Consumer<Beleg> anpassen) {
        Beleg b = new Beleg();
        b.setUploadDatum(LocalDateTime.of(2026, 12, 1, 8, 0));
        anpassen.accept(b);
        belege.save(b);
    }

    private Sachkonto konto(String nummer, String bezeichnung) {
        Sachkonto konto = new Sachkonto();
        konto.setNummer(nummer);
        konto.setBezeichnung(bezeichnung);
        konto.setKontoTyp(SachkontoTyp.AUFWAND);
        em.persist(konto);
        return konto;
    }
}
