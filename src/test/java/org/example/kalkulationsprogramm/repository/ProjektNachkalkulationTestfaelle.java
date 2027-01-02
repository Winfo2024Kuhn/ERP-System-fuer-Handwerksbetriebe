package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.assertj.core.api.recursive.comparison.RecursiveComparisonConfiguration;
import org.example.kalkulationsprogramm.domain.Artikel;
import org.example.kalkulationsprogramm.domain.ArtikelInProjekt;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.Mahnstufe;
import org.example.kalkulationsprogramm.domain.Materialkosten;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Verrechnungseinheit;
import org.example.kalkulationsprogramm.service.nachkalkulation.ProjektErgebnis;
import org.example.kalkulationsprogramm.service.nachkalkulation.ProjektNachkalkulationService;
import org.hibernate.Hibernate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;

/**
 * Nachkalkulation mit echten Abfragen: Lagerware, Lieferantenanteile und Kundenabzüge vieler Projekte. Dieselben Fälle
 * laufen auf H2 ({@link ProjektNachkalkulationRepositoryTest}) und gegen echtes PostgreSQL
 * ({@link DatenbankKompatibilitaetNachkalkulationTest}). Fragt nur selbst angelegte IDs ab, nur Dummy-Daten.
 */
@Transactional
abstract class ProjektNachkalkulationTestfaelle {

    @Autowired ProjektNachkalkulationService service;
    @Autowired LieferantDokumentProjektAnteilRepository anteile;
    @Autowired ArtikelInProjektRepository artikel;
    @Autowired KundenabzugRepository abzuege;
    @Autowired ProjektDokumentRepository dokumente;
    @Autowired EntityManager em;

    private static final RecursiveComparisonConfiguration CENTGENAU = RecursiveComparisonConfiguration.builder()
            .withComparatorForType(BigDecimal::compareTo, BigDecimal.class).build();

    private final String kennung = UUID.randomUUID().toString().substring(0, 8);
    private Lieferanten lieferant;
    private Projekt eins;
    private Projekt zwei;

    @BeforeEach
    void setUp() {
        lieferant = new Lieferanten();
        lieferant.setLieferantenname("Muster Lieferant " + kennung);
        em.persist(lieferant);
        eins = projekt("1", "1190.00");
        zwei = projekt("2", "2380.00");
    }

    @Test
    @DisplayName("Alle drei Materialwege in einem Projekt, das zweite Projekt bleibt davon unberührt")
    void alleMaterialwege() {
        Materialkosten hand = new Materialkosten();
        hand.setProjekt(eins);
        hand.setBetrag(new BigDecimal("100.00"));
        em.persist(hand);
        artikel(eins, true);
        artikel(eins, false);
        LieferantDokument rechnung = dokument("200.00");
        anteil(rechnung, eins, 50, "119.00");
        anteil(rechnung, zwei, 50, "119.00");
        anteil(dokument(null), zwei, null, "30.00");
        em.flush();
        em.clear();

        Map<Long, ProjektErgebnis> ergebnisse = service.fuerProjekte(
                List.of(em.find(Projekt.class, eins.getId()), em.find(Projekt.class, zwei.getId())));

        // 100 von Hand + 4 × 2,50 Lager + 50 % von 200 netto; der bestellte Artikel zählt nicht
        assertThat(ergebnisse.get(eins.getId())).isEqualTo(new ProjektErgebnis(new BigDecimal("1000.00"),
                new BigDecimal("0.00"), new BigDecimal("210.00"), new BigDecimal("0.00"), new BigDecimal("790.00")));
        assertThat(ergebnisse.get(zwei.getId()).material()).isEqualByComparingTo("130.00");
        assertThat(service.fuerProjekt(eins.getId())).contains(ergebnisse.get(eins.getId()));
    }

    @Test
    @DisplayName("Anteile kommen nach ID sortiert, auch ohne Geschäftsdaten, nie von Kostenstellen")
    void anteileJeProjekt() {
        LieferantDokument mitNetto = dokument("200.00");
        LieferantDokument ohneDaten = dokument(null);
        anteil(mitNetto, zwei, 25, "59.50");
        anteil(ohneDaten, eins, null, "30.00");
        anteil(mitNetto, null, 75, "150.00");
        em.flush();
        em.clear();

        assertThat(anteile.findLieferantenanteileJeProjekt(List.of(eins.getId(), zwei.getId())))
                .extracting(LieferantenanteilZeile::projektId, LieferantenanteilZeile::dokumentId,
                        LieferantenanteilZeile::prozent)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(zwei.getId(), mitNetto.getId(), 25),
                        org.assertj.core.groups.Tuple.tuple(eins.getId(), ohneDaten.getId(), null));
        assertThat(anteile.findLieferantenanteileJeProjekt(List.of(zwei.getId()))).singleElement().satisfies(z -> {
            assertThat(z.betragNetto()).isEqualByComparingTo("200.00");
            assertThat(z.gespeicherterBetrag()).isEqualByComparingTo("59.50");
        });
    }

    @Test
    @DisplayName("Nur Lagerware, der Artikel ist gleich mitgeladen")
    void nurLagerware() {
        ArtikelInProjekt lager = artikel(eins, true);
        artikel(eins, false);
        artikel(zwei, false);
        em.flush();
        em.clear();

        assertThat(artikel.findLagerartikelJeProjekt(List.of(eins.getId(), zwei.getId()))).singleElement()
                .satisfies(a -> {
                    assertThat(a.getId()).isEqualTo(lager.getId());
                    assertThat(Hibernate.isInitialized(a.getArtikel())).isTrue();
                });
    }

    @Test
    @DisplayName("Skonto und Nachlass: nur bezahlte, nicht stornierte Rechnungen, nach Projekt und Monat der Zahlung")
    void kundenabzuege() {
        // Weit in der Zukunft, damit eine gefüllte Testdatenbank nichts beisteuert
        LocalDate maerz = LocalDate.of(2199, 3, 31);
        posten(eins, "1", maerz, "20.00", true, null);
        posten(eins, "2", maerz.plusDays(1), "5.00", true, null);
        posten(zwei, "3", maerz, "7.00", true, null);
        posten(eins, "4", maerz, null, true, null);
        posten(eins, "5", maerz, "100.00", false, null);
        posten(eins, "6", maerz, "100.00", true, Mahnstufe.ERSTE_MAHNUNG);
        String storniert = posten(eins, "7", maerz, "100.00", true, null).getDokumentid();
        AusgangsGeschaeftsDokument dokument = new AusgangsGeschaeftsDokument();
        dokument.setDokumentNummer(storniert);
        dokument.setTyp(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
        dokument.setDatum(maerz);
        dokument.setStorniert(true);
        em.persist(dokument);
        em.flush();
        em.clear();

        assertThat(abzuege.summeJeProjekt(List.of(eins.getId(), zwei.getId())))
                .usingRecursiveFieldByFieldElementComparator(CENTGENAU)
                .containsExactlyInAnyOrder(new KundenabzugJeProjekt(eins.getId(), new BigDecimal("25")),
                        new KundenabzugJeProjekt(zwei.getId(), new BigDecimal("7")));
        assertThat(abzuege.summeJeMonat(LocalDate.of(2199, 1, 1), LocalDate.of(2199, 12, 31)))
                .usingRecursiveFieldByFieldElementComparator(CENTGENAU)
                .containsExactlyInAnyOrder(new KundenabzugJeMonat(3, new BigDecimal("27")),
                        new KundenabzugJeMonat(4, new BigDecimal("5")));
        assertThat(service.fuerProjekt(eins.getId())).hasValueSatisfying(ergebnis -> {
            assertThat(ergebnis.kundenabzuege()).isEqualByComparingTo("25");
            assertThat(ergebnis.ergebnis()).isEqualByComparingTo("975");
        });
    }

    @Test
    @DisplayName("Eine mit Skonto bezahlte Rechnung zählt für „Projekt bezahlt“ mit ihrem vollen Betrag")
    void mitAbzugBezahltZaehltVoll() {
        ProjektGeschaeftsdokument rechnung = posten(eins, "1", LocalDate.of(2026, 12, 20), "20.00", true, null);
        rechnung.setGezahltBrutto(new BigDecimal("1166.20"));
        rechnung.setAbzugBrutto(new BigDecimal("23.80"));
        em.flush();
        em.clear();

        // Der ProjektpreisService vergleicht genau diese Summe mit dem Auftragspreis
        assertThat(dokumente.sumBezahlteRechnungenByProjektId(eins.getId())).isEqualByComparingTo("1190.00");
        assertThat(dokumente.existsOffenePostenByProjektId(eins.getId())).isFalse();
    }

    private ProjektGeschaeftsdokument posten(Projekt projekt, String nummer, LocalDate bezahltAm, String abzugNetto,
            boolean bezahlt, Mahnstufe mahnstufe) {
        ProjektGeschaeftsdokument posten = new ProjektGeschaeftsdokument();
        posten.setProjekt(projekt);
        posten.setDokumentid("RE-" + kennung + "-" + nummer);
        posten.setGeschaeftsdokumentart("Rechnung");
        posten.setRechnungsdatum(bezahltAm);
        posten.setOriginalDateiname("rechnung.pdf");
        posten.setGespeicherterDateiname(kennung + "-" + nummer + ".pdf");
        posten.setBruttoBetrag(new BigDecimal("1190.00"));
        posten.setBezahlt(bezahlt);
        posten.setBezahltAm(bezahltAm);
        posten.setMahnstufe(mahnstufe);
        posten.setAbzugNetto(abzugNetto == null ? null : new BigDecimal(abzugNetto));
        em.persist(posten);
        return posten;
    }

    private Projekt projekt(String nummer, String brutto) {
        Projekt projekt = new Projekt();
        projekt.setBauvorhaben("Geländer " + kennung);
        projekt.setAuftragsnummer("N-" + kennung + "-" + nummer);
        projekt.setAnlegedatum(LocalDate.of(2026, 12, 1));
        projekt.setBruttoPreis(new BigDecimal(brutto));
        em.persist(projekt);
        return projekt;
    }

    private ArtikelInProjekt artikel(Projekt projekt, boolean ausLager) {
        Artikel stamm = new Artikel();
        stamm.setProduktname("Schraube " + kennung);
        stamm.setVerrechnungseinheit(Verrechnungseinheit.STUECK);
        em.persist(stamm);
        ArtikelInProjekt position = new ArtikelInProjekt();
        position.setProjekt(projekt);
        position.setArtikel(stamm);
        position.setStueckzahl(4);
        position.setPreisProStueck(new BigDecimal("2.50"));
        position.setHinzugefuegtAm(LocalDate.of(2026, 12, 2));
        position.setBestellt(true);
        position.setAusLager(ausLager);
        em.persist(position);
        return position;
    }

    private LieferantDokument dokument(String netto) {
        LieferantDokument dokument = new LieferantDokument();
        dokument.setLieferant(lieferant);
        dokument.setTyp(LieferantDokumentTyp.RECHNUNG);
        dokument.setUploadDatum(LocalDateTime.of(2026, 12, 3, 8, 0));
        if (netto != null) {
            LieferantGeschaeftsdokument daten = new LieferantGeschaeftsdokument();
            daten.setDokument(dokument);
            daten.setBetragNetto(new BigDecimal(netto));
            dokument.setGeschaeftsdaten(daten);
        }
        em.persist(dokument);
        return dokument;
    }

    private void anteil(LieferantDokument dokument, Projekt projekt, Integer prozent, String gespeichert) {
        LieferantDokumentProjektAnteil anteil = new LieferantDokumentProjektAnteil();
        anteil.setDokument(dokument);
        anteil.setProjekt(projekt);
        anteil.setProzent(prozent);
        anteil.setBerechneterBetrag(new BigDecimal(gespeichert));
        em.persist(anteil);
    }
}
