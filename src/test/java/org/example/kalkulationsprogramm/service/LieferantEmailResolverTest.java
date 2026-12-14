package org.example.kalkulationsprogramm.service;

import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.repository.LieferantAnsprechpartnerAdresse;
import org.example.kalkulationsprogramm.repository.LieferantAnsprechpartnerRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * Tests fuer die Zuordnung einer E-Mail-Adresse zu einem Lieferanten.
 *
 * <p>Fachlich: Bei einer eigenen Firmen-Domain gehoert jede Adresse dahinter zum
 * selben Partner – die Adresse muss also nicht beim Lieferanten gespeichert sein.
 * Bei Freemail-Adressen (gmx.de, t-online.de) sagt die Domain dagegen nichts aus;
 * dort zaehlt nur die exakt hinterlegte Adresse.
 *
 * <p>Alle Daten sind Dummy-Daten (DSGVO).
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("LieferantEmailResolver")
class LieferantEmailResolverTest {

    @Mock
    private LieferantenRepository lieferantenRepository;

    @Mock
    private LieferantAnsprechpartnerRepository ansprechpartnerRepository;

    @Mock
    private EigeneMailDomains eigeneMailDomains;

    private LieferantEmailResolver resolver;

    @BeforeEach
    void setUp() {
        resolver = new LieferantEmailResolver(lieferantenRepository, ansprechpartnerRepository, eigeneMailDomains);
    }

    private static Lieferanten lieferant(long id, String name, String... emails) {
        Lieferanten lieferant = new Lieferanten();
        lieferant.setId(id);
        lieferant.setLieferantenname(name);
        lieferant.setKundenEmails(new java.util.ArrayList<>(List.of(emails)));
        return lieferant;
    }

    private void mitLieferanten(Lieferanten... lieferanten) {
        when(lieferantenRepository.findAllWithEmails()).thenReturn(List.of(lieferanten));
        resolver.refresh();
    }

    @Test
    @DisplayName("Exakt hinterlegte Adresse trifft")
    void exakteAdresse_trifft() {
        mitLieferanten(lieferant(1L, "Muster Stahl GmbH", "info@musterstahl.example"));

        assertThat(resolver.resolve(List.of("info@musterstahl.example"))).contains(1L);
    }

    @Test
    @DisplayName("Andere Adresse derselben Firmen-Domain trifft ebenfalls")
    void andereAdresseGleicherFirmenDomain_trifft() {
        mitLieferanten(lieferant(1L, "Muster Stahl GmbH", "info@musterstahl.example"));

        // Adresse ist NICHT beim Lieferanten gespeichert – die Firmen-Domain reicht
        assertThat(resolver.resolve(List.of("einkauf@musterstahl.example"))).contains(1L);
    }

    @Test
    @DisplayName("Freemail-Domain zieht keine fremde Adresse mit")
    void freemailDomain_ziehtNichts() {
        mitLieferanten(lieferant(1L, "Muster Schlosserei", "muster.schlosserei@t-online.de"));

        // Die hinterlegte Adresse selbst trifft weiterhin
        assertThat(resolver.resolve(List.of("muster.schlosserei@t-online.de"))).contains(1L);
        // Eine fremde t-online-Adresse (z.B. ein Kunde) aber nicht
        assertThat(resolver.resolve(List.of("max.mustermann@t-online.de"))).isEmpty();
    }

    @Test
    @DisplayName("Mehrdeutige Firmen-Domain wird nicht zugeordnet")
    void mehrdeutigeDomain_wirdNichtZugeordnet() {
        mitLieferanten(
                lieferant(1L, "Muster Stahl GmbH", "info@gemeinsam.example"),
                lieferant(2L, "Muster Holz GmbH", "kontakt@gemeinsam.example"));

        assertThat(resolver.resolve(List.of("unbekannt@gemeinsam.example"))).isEmpty();
        // Die exakten Adressen bleiben eindeutig
        assertThat(resolver.resolve(List.of("info@gemeinsam.example"))).contains(1L);
    }

    @Test
    @DisplayName("Leere, unbekannte und kaputte Eingaben liefern nichts")
    void ungueltigeEingaben_liefernNichts() {
        mitLieferanten(lieferant(1L, "Muster Stahl GmbH", "info@musterstahl.example"));

        assertThat(resolver.resolve((java.util.Collection<String>) null)).isEmpty();
        assertThat(resolver.resolve((String) null)).isEmpty();
        assertThat(resolver.resolve(List.of())).isEmpty();
        assertThat(resolver.resolve(List.of("ohne-at-zeichen"))).isEmpty();
        assertThat(resolver.resolve(List.of("   "))).isEmpty();
        assertThat(resolver.resolve(List.of("fremd@andere.example"))).isEmpty();
    }

    @Test
    @DisplayName("Gross-/Kleinschreibung und Leerzeichen sind egal")
    void schreibweise_istEgal() {
        mitLieferanten(lieferant(1L, "Muster Stahl GmbH", "info@musterstahl.example"));

        assertThat(resolver.resolve(List.of("  INFO@MusterStahl.Example  "))).contains(1L);
    }
    private void mitAnsprechpartnern(LieferantAnsprechpartnerAdresse... zeilen) {
        when(ansprechpartnerRepository.findeAlleAdressen()).thenReturn(List.of(zeilen));
    }

    private static LieferantAnsprechpartnerAdresse person(long lieferantId, String email) {
        return new LieferantAnsprechpartnerAdresse(lieferantId, email, "Innendienst");
    }

    private static LieferantAnsprechpartnerAdresse vertreter(long lieferantId, String email, String aufgabe) {
        return new LieferantAnsprechpartnerAdresse(lieferantId, email, aufgabe);
    }

    @Test
    @DisplayName("Handelsvertreter zählt nur mit der genauen Adresse, nie mit seiner Domain")
    void vertreterNurGenaueAdresse() {
        mitAnsprechpartnern(vertreter(1L, "max@vertretung-muster.example", "Handelsvertreter"),
                vertreter(2L, "erika@vertretung-muster.example", "VERTRETER"));
        mitLieferanten(lieferant(1L, "Musterstahl GmbH", "info@musterstahl.example"),
                lieferant(2L, "Muster Handel KG", "info@muster-handel.example"));

        assertThat(resolver.resolve("max@vertretung-muster.example")).contains(1L);
        assertThat(resolver.resolve("erika@vertretung-muster.example")).contains(2L);
        assertThat(resolver.resolve("buero@vertretung-muster.example")).isEmpty();
        assertThat(resolver.istLieferantenAdresse("buero@vertretung-muster.example")).isFalse();
        assertThat(resolver.istLieferantenAdresse("max@vertretung-muster.example")).isTrue();
        assertThat(resolver.reichweite("max@vertretung-muster.example", 1L))
                .isEqualTo(LieferantEmailResolver.Reichweite.ADRESSE);
    }

    @Test
    @DisplayName("Vertreter mit Adresse auf der Firmen-Domain des Lieferanten: Backfill trotzdem nur die genaue Adresse")
    void vertreterAufFirmenDomainHoechstensAdresse() {
        mitAnsprechpartnern(vertreter(1L, "max@musterstahl.example", "Vertretung Süd"));
        mitLieferanten(lieferant(1L, "Musterstahl GmbH", "info@musterstahl.example"));

        assertThat(resolver.resolve("rechnung@musterstahl.example")).contains(1L);
        assertThat(resolver.reichweite("max@musterstahl.example", 1L))
                .isEqualTo(LieferantEmailResolver.Reichweite.ADRESSE);
        assertThat(resolver.reichweite("info@musterstahl.example", 1L))
                .isEqualTo(LieferantEmailResolver.Reichweite.DOMAIN);
    }

    @Test
    @DisplayName("Eigene Firmen-Domain (Absender-Postfächer) zählt nie als Lieferanten-Domain, die genaue Adresse schon")
    void eigeneDomainNieLieferantenDomain() {
        when(eigeneMailDomains.alle()).thenReturn(java.util.Set.of("musterbetrieb.example"));
        mitAnsprechpartnern(person(1L, "max.mustermann@musterbetrieb.example"));
        mitLieferanten(lieferant(1L, "Musterstahl GmbH", "info@musterstahl.example"));

        assertThat(resolver.resolve("max.mustermann@musterbetrieb.example")).contains(1L);
        assertThat(resolver.resolve("chef@musterbetrieb.example")).isEmpty();
        assertThat(resolver.istLieferantenAdresse("chef@musterbetrieb.example")).isFalse();
        assertThat(resolver.reichweite("max.mustermann@musterbetrieb.example", 1L))
                .isEqualTo(LieferantEmailResolver.Reichweite.ADRESSE);
    }

    @Test
    @DisplayName("Neuladen läuft nacheinander: ein älterer Lauf überschreibt nie einen neueren Stand")
    void neuladenUeberschreibtKeinenNeuerenStand() throws Exception {
        java.util.concurrent.CountDownLatch ersterLiest = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch weiter = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.atomic.AtomicInteger aufruf = new java.util.concurrent.atomic.AtomicInteger();
        when(lieferantenRepository.findAllWithEmails()).thenAnswer(a -> {
            if (aufruf.incrementAndGet() == 1) {
                ersterLiest.countDown();
                weiter.await(5, java.util.concurrent.TimeUnit.SECONDS);
                return List.of(lieferant(1L, "Alter Stand GmbH", "info@alt.example"));
            }
            return List.of(lieferant(1L, "Musterstahl GmbH", "info@musterstahl.example"));
        });

        Thread aelter = new Thread(resolver::refresh);
        aelter.start();
        assertThat(ersterLiest.await(5, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
        Thread neuer = new Thread(resolver::refresh);
        neuer.start();
        neuer.join(300); // ohne Sperre wäre der neue Lauf hier schon fertig
        weiter.countDown();
        aelter.join(5_000);
        neuer.join(5_000);

        assertThat(resolver.resolve("info@musterstahl.example")).contains(1L);
        assertThat(resolver.resolve("info@alt.example")).isEmpty();
    }

    @Test
    @DisplayName("Adresse eines Ansprechpartners trifft genau, seine Firmen-Domain auch für andere Adressen")
    void ansprechpartnerAdresseUndDomain_treffen() {
        mitAnsprechpartnern(person(1L, "max@musterstahl-handel.example"));
        mitLieferanten(lieferant(1L, "Musterstahl GmbH", "info@musterstahl.example"));

        assertThat(resolver.resolve(List.of("max@musterstahl-handel.example"))).contains(1L);
        assertThat(resolver.resolve(List.of("rechnung@musterstahl-handel.example"))).contains(1L);
        assertThat(resolver.resolve("Max Mustermann <MAX@musterstahl-handel.example>")).contains(1L);
        assertThat(resolver.istLieferantenAdresse("rechnung@musterstahl-handel.example")).isTrue();
        assertThat(resolver.istLieferantenAdresse("fremd@andere.example")).isFalse();
    }

    @Test
    @DisplayName("Freemail-Adresse eines Ansprechpartners zählt nur genau, nie als Domain")
    void ansprechpartnerFreemail_nurGenau() {
        mitAnsprechpartnern(person(1L, "max.mustermann@gmx.de"));
        mitLieferanten(lieferant(1L, "Musterstahl GmbH", "info@musterstahl.example"));

        assertThat(resolver.resolve("max.mustermann@gmx.de")).contains(1L);
        assertThat(resolver.resolve("erika.musterfrau@gmx.de")).isEmpty();
        assertThat(resolver.istLieferantenAdresse("max.mustermann@gmx.de")).isTrue();
        assertThat(resolver.istLieferantenAdresse("erika.musterfrau@gmx.de")).isFalse();
    }

    @Test
    @DisplayName("Freemail-Adresse eines Lieferanten macht nicht jede Freemail-Mail zur Lieferanten-Mail")
    void lieferantFreemail_istKeineLieferantenDomain() {
        mitLieferanten(lieferant(1L, "Muster Schlosserei", "muster.schlosserei@t-online.de"));

        assertThat(resolver.istLieferantenAdresse("muster.schlosserei@t-online.de")).isTrue();
        assertThat(resolver.istLieferantenAdresse("max.mustermann@t-online.de")).isFalse();
    }

    @Test
    @DisplayName("Mehrdeutig über Ansprechpartner: keine Zuordnung, aber weiter eine Lieferanten-Adresse")
    void mehrdeutigUeberAnsprechpartner() {
        mitAnsprechpartnern(person(2L, "max@musterstahl-handel.example"),
                person(1L, "erika@musterstahl-handel.example"));
        mitLieferanten(lieferant(1L, "Musterstahl GmbH", "info@musterstahl.example"),
                lieferant(2L, "Musterholz GmbH", "info@musterholz.example"));

        assertThat(resolver.resolve("unbekannt@musterstahl-handel.example")).isEmpty();
        assertThat(resolver.resolve("max@musterstahl-handel.example")).contains(2L);
        assertThat(resolver.istLieferantenAdresse("unbekannt@musterstahl-handel.example")).isTrue();
    }

    @Test
    @DisplayName("Dieselbe Adresse beim Lieferanten und seinem Ansprechpartner bleibt eindeutig")
    void gleicheAdresseGleicherLieferant_eindeutig() {
        mitAnsprechpartnern(person(1L, "info@musterstahl.example"));
        mitLieferanten(lieferant(1L, "Musterstahl GmbH", "info@musterstahl.example"));

        assertThat(resolver.resolve("info@musterstahl.example")).contains(1L);
    }

    @Test
    @DisplayName("Nach dem Commit lädt der Resolver neu (ohne Transaktion sofort)")
    void neuLadenNachCommit_ohneTransaktionSofort() {
        mitLieferanten(lieferant(1L, "Musterstahl GmbH", "info@musterstahl.example"));
        assertThat(resolver.resolve("max@musterstahl-handel.example")).isEmpty();

        mitAnsprechpartnern(person(1L, "max@musterstahl-handel.example"));
        resolver.neuLadenNachCommit();

        assertThat(resolver.resolve("max@musterstahl-handel.example")).contains(1L);
    }

    @Test
    @DisplayName("Mit Transaktion erst nach dem Commit neu laden, bei Rollback gar nicht")
    void neuLadenNachCommit_mitTransaktion() {
        mitLieferanten(lieferant(1L, "Musterstahl GmbH", "info@musterstahl.example"));
        mitAnsprechpartnern(person(1L, "max@musterstahl-handel.example"));
        org.springframework.transaction.support.TransactionSynchronizationManager.initSynchronization();
        try {
            resolver.neuLadenNachCommit();
            assertThat(resolver.resolve("max@musterstahl-handel.example")).isEmpty();
            for (var sync : org.springframework.transaction.support.TransactionSynchronizationManager
                    .getSynchronizations()) {
                sync.afterCommit();
            }
            assertThat(resolver.resolve("max@musterstahl-handel.example")).contains(1L);
        } finally {
            org.springframework.transaction.support.TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    @DisplayName("Reichweite der Rückwirkung: eigene Firmen-Domain, sonst nur die genaue Adresse, mehrdeutig nichts")
    void reichweiteFuerRueckwirkung() {
        mitLieferanten(
                lieferant(1L, "Musterstahl GmbH", "info@musterstahl.example", "max.mustermann@gmx.de"),
                lieferant(2L, "Muster Handel KG", "einkauf@muster-handel.example"),
                lieferant(3L, "Muster Bau GmbH", "bau@muster-handel.example"));

        assertThat(resolver.reichweite("Max@Musterstahl.example", 1L))
                .isEqualTo(LieferantEmailResolver.Reichweite.DOMAIN);
        // Freemail: nie die Domain, nur die genaue Adresse
        assertThat(resolver.reichweite("max.mustermann@gmx.de", 1L))
                .isEqualTo(LieferantEmailResolver.Reichweite.ADRESSE);
        // Domain gehört zwei Lieferanten, die genaue Adresse aber nur einem
        assertThat(resolver.reichweite("einkauf@muster-handel.example", 2L))
                .isEqualTo(LieferantEmailResolver.Reichweite.ADRESSE);
        assertThat(resolver.reichweite("verkauf@muster-handel.example", 2L))
                .isEqualTo(LieferantEmailResolver.Reichweite.KEINE);
        // gehört einem anderen Lieferanten
        assertThat(resolver.reichweite("info@musterstahl.example", 2L))
                .isEqualTo(LieferantEmailResolver.Reichweite.KEINE);
        assertThat(resolver.reichweite("keine-adresse", 1L))
                .isEqualTo(LieferantEmailResolver.Reichweite.KEINE);
        assertThat(resolver.reichweite(null, 1L))
                .isEqualTo(LieferantEmailResolver.Reichweite.KEINE);
    }
}
