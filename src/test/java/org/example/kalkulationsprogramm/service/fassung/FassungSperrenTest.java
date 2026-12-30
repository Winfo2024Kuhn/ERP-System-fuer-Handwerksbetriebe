package org.example.kalkulationsprogramm.service.fassung;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.example.kalkulationsprogramm.domain.ErsetzungsEntscheidung;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.repository.LieferantDokumentErsetzungRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import jakarta.persistence.EntityManager;

/**
 * Zwei Klicks auf „Rückgängig“ gleichzeitig. Läuft mit H2 und über {@code DatenbankKompatibilitaetFassungSperrenTest}
 * mit PostgreSQL; räumt deshalb nur die eigenen Zeilen auf.
 */
@DataJpaTest(showSql = false)
@Import(FassungService.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Timeout(60)
public class FassungSperrenTest {

    @Autowired EntityManager em;
    @Autowired PlatformTransactionManager transaktionen;
    @Autowired FassungService service;
    @Autowired LieferantDokumentErsetzungRepository ersetzungen;

    private TransactionTemplate tx;
    private Lieferanten lieferant;
    private Long alt;
    private Long neu;

    @BeforeEach
    void anlegen() {
        tx = new TransactionTemplate(transaktionen);
        tx.executeWithoutResult(s -> {
            lieferant = new Lieferanten();
            lieferant.setLieferantenname("Muster Stahl GmbH " + UUID.randomUUID());
            em.persist(lieferant);
            alt = ab("1184");
            neu = ab("1201");
        });
        service.entscheide(neu, alt, ErsetzungsEntscheidung.NEUE_VERSION, null);
    }

    private Long ab(String nummer) {
        LieferantDokument d = new LieferantDokument();
        d.setLieferant(lieferant);
        d.setTyp(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG);
        d.setOriginalDateiname("beleg.pdf");
        d.setUploadDatum(LocalDateTime.now());
        LieferantGeschaeftsdokument gd = new LieferantGeschaeftsdokument();
        gd.setDokument(d);
        gd.setDokumentNummer(nummer);
        gd.setDokumentDatum(LocalDate.of(2026, 10, 1));
        d.setGeschaeftsdaten(gd);
        em.persist(d);
        return d.getId();
    }

    @AfterEach
    void aufraeumen() {
        tx.executeWithoutResult(s -> {
            em.find(LieferantDokument.class, neu).getVerknuepfteDokumente().clear();
            em.flush();
            em.createQuery("DELETE FROM LieferantDokumentErsetzung e WHERE e.altDokumentId = :id")
                    .setParameter("id", alt).executeUpdate();
            for (String ql : List.of("DELETE FROM LieferantGeschaeftsdokument g WHERE g.id IN :ids",
                    "DELETE FROM LieferantDokument d WHERE d.id IN :ids")) {
                em.createQuery(ql).setParameter("ids", List.of(alt, neu)).executeUpdate();
            }
            em.createQuery("DELETE FROM Lieferanten l WHERE l.id = :id").setParameter("id", lieferant.getId())
                    .executeUpdate();
        });
    }

    @Test
    @DisplayName("Der zweite Klick wartet auf den ersten und bekommt 404")
    void zweimalRueckgaengig() throws Exception {
        CompletableFuture<Object> zweiter = tx.execute(s -> {
            service.macheRueckgaengig(alt, null);
            em.flush();
            CompletableFuture<Object> lauf = CompletableFuture.supplyAsync(() -> {
                try {
                    service.macheRueckgaengig(alt, null);
                    return "fertig";
                } catch (RuntimeException e) {
                    return e;
                }
            });
            try {
                // Nicht mehr als eine Sekunde: Der Lauf muss warten, bis diese Transaktion fertig ist.
                return CompletableFuture.completedFuture((Object) ("nicht gewartet: " + lauf.get(1, TimeUnit.SECONDS)));
            } catch (TimeoutException e) {
                return lauf;
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });

        assertThat(zweiter.get(20, TimeUnit.SECONDS)).isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        assertThat(ersetzungen.findByAltDokumentIdIn(List.of(alt))).isEmpty();
    }
}
