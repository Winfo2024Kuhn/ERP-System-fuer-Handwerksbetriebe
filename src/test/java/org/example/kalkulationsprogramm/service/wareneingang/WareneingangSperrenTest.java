package org.example.kalkulationsprogramm.service.wareneingang;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.repository.WareneingangKontrolleRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Kontrolle am Handy, während im Büro jemand denselben Lieferschein ändert. Läuft mit H2 und über
 * {@code DatenbankKompatibilitaetWareneingangSperrenTest} mit PostgreSQL; dort teilen sich mehrere Tests eine
 * Datenbank, deshalb räumt der Test nur die eigenen Zeilen auf.
 */
@Timeout(60)
public class WareneingangSperrenTest extends WareneingangTestBasis {

    @Autowired WareneingangSchutz schutz;
    @Autowired WareneingangKontrolleRepository kontrollen;
    @Autowired LieferantGeschaeftsdokumentRepository geschaeftsdaten;

    private Long ls;

    @BeforeEach
    void lieferscheinAnlegen() {
        ls = lieferschein("LS-" + UUID.randomUUID(), ware(ROHR, "4"));
    }

    @Override
    @AfterEach
    void aufraeumen() {
        einstellung.speichere(false);
        tx.executeWithoutResult(s -> {
            em.createQuery("FROM LieferantDokument d WHERE d.lieferant.id = :id", LieferantDokument.class)
                    .setParameter("id", lieferant).getResultList().forEach(d -> d.getVerknuepfteDokumente().clear());
            em.flush();
            for (String ql : List.of("DELETE FROM WareneingangPosition p WHERE p.kontrolle.id IN "
                    + "(SELECT k.id FROM WareneingangKontrolle k WHERE k.lieferschein.lieferant.id = :id)",
                    "DELETE FROM WareneingangKontrolle k WHERE k.lieferschein.id IN "
                            + "(SELECT d.id FROM LieferantDokument d WHERE d.lieferant.id = :id)",
                    "DELETE FROM LieferantDokumentPosition p WHERE p.geschaeftsdokument.id IN "
                            + "(SELECT d.id FROM LieferantDokument d WHERE d.lieferant.id = :id)",
                    "DELETE FROM LieferantGeschaeftsdokument g WHERE g.id IN "
                            + "(SELECT d.id FROM LieferantDokument d WHERE d.lieferant.id = :id)",
                    "DELETE FROM LieferantDokument d WHERE d.lieferant.id = :id",
                    "DELETE FROM Lieferanten l WHERE l.id = :id")) {
                em.createQuery(ql).setParameter("id", lieferant).executeUpdate();
            }
            em.createQuery("DELETE FROM Mitarbeiter m WHERE m.id IN :ids").setParameter("ids", List.of(max, erika))
                    .executeUpdate();
        });
    }

    @Test
    @DisplayName("Kontrolle speichert gerade: Der Artwechsel wartet und wird dann abgelehnt")
    void artwechselNachDerKontrolle() throws Exception {
        Object ergebnis = waehrend(s -> erfassung.speichere(max, ls, allesPasst(ls)), () -> inTransaktion(this::wechsleArt));

        abgelehnt(ergebnis, HttpStatus.CONFLICT, "schon kontrolliert");
        assertThat(typ()).isEqualTo(LieferantDokumentTyp.LIEFERSCHEIN);
    }

    @Test
    @DisplayName("Artwechsel läuft gerade: Die Kontrolle wartet und findet keine Lieferung mehr")
    void kontrolleNachDemArtwechsel() throws Exception {
        var eingabe = allesPasst(ls);
        Object ergebnis = waehrend(s -> wechsleArt(), () -> erfassung.speichere(max, ls, eingabe));

        abgelehnt(ergebnis, HttpStatus.NOT_FOUND, "gibt es nicht mehr");
        assertThat(kontrollen.existsByLieferscheinId(ls)).isFalse();
    }

    @Test
    @DisplayName("Kontrolle speichert gerade: Entfernen wartet und wird dann abgelehnt")
    void entfernenNachDerKontrolle() throws Exception {
        Object ergebnis = waehrend(s -> erfassung.speichere(max, ls, allesPasst(ls)),
                () -> inTransaktion(() -> schutz.pruefeEntfernen(dokument())));
        abgelehnt(ergebnis, HttpStatus.CONFLICT, "schon kontrolliert");

        assertThat((Boolean) tx.execute(s -> schutz.istKontrolliert(dokument()))).isTrue();
    }

    @Test
    @DisplayName("Dauert die Kontrolle zu lange, kommt nach dem Zeitlimit ein verständlicher Satz")
    void zeitlimit() {
        tx.executeWithoutResult(s -> {
            erfassung.speichere(max, ls, allesPasst(ls));
            assertThat(CompletableFuture.supplyAsync(() -> versuche(() -> inTransaktion(this::wechsleArt))))
                    .succeedsWithin(Duration.ofSeconds(20))
                    .satisfies(e -> abgelehnt(e, HttpStatus.CONFLICT, "wird gerade gespeichert"));
        });
    }

    /**
     * Wie {@code NummernDoppelBereinigung}: erst alle Geschäftsdaten sperren, dann die Dokumente ändern. Hielte der
     * Nachtrag schon das eine Dokument, während er auf das andere wartet, bliebe hier alles stehen.
     */
    @Test
    @DisplayName("Doppel werden gerade bereinigt: Das Nachtragen der Positionen wartet, ohne ein Dokument festzuhalten")
    void nachtragGegenBereinigung() throws Exception {
        Long ab = bestellung("AB-" + UUID.randomUUID());
        Long erster = ohnePositionen(ab);
        Long zweiter = ohnePositionen(ab);

        CompletableFuture<Object> nachtrag = tx.execute(s -> {
            geschaeftsdaten.sperreZumBereinigen(List.of(erster, zweiter));
            benenneUm(zweiter);
            CompletableFuture<Object> lauf = starte(() -> {
                lieferungsPositionen.stelleBereit(erster);
                return "fertig";
            });
            benenneUm(erster);
            return lauf;
        });

        assertThat(nachtrag.get(20, TimeUnit.SECONDS)).isEqualTo("fertig");
        assertThat(tx.execute(s -> lieferungsPositionen.vergleiche(erster)).positionen()).hasSize(1);
    }

    private Long ohnePositionen(Long bestellung) {
        Long id = lieferschein("LS-" + UUID.randomUUID());
        aendere(id, d -> d.getGeschaeftsdaten().setAiRawJson(
                "{\"artikelPositionen\":[{\"bezeichnung\":\"Rohr\",\"menge\":4,\"mengeneinheit\":\"Stk\"}]}"));
        verknuepfe(id, bestellung);
        return id;
    }

    private void benenneUm(Long id) {
        em.find(LieferantDokument.class, id).setOriginalDateiname("beleg.pdf");
        em.flush();
    }

    // ===================== Hilfen =====================

    /** Hält die erste Änderung offen, bis die zweite nachweislich wartet, und speichert dann erst fest. */
    private Object waehrend(Consumer<Object> erste, Callable<Object> zweite) throws Exception {
        CompletableFuture<Object> lauf = tx.execute(s -> {
            erste.accept(s);
            return starte(zweite);
        });
        return lauf.get(20, TimeUnit.SECONDS);
    }

    private static CompletableFuture<Object> starte(Callable<Object> aufruf) {
        CompletableFuture<Object> lauf = CompletableFuture.supplyAsync(() -> versuche(aufruf));
        assertThat(lauf).failsWithin(Duration.ofMillis(800)).withThrowableOfType(TimeoutException.class);
        return lauf;
    }

    private static Object versuche(Callable<Object> aufruf) {
        try {
            return aufruf.call();
        } catch (Exception e) {
            return e;
        }
    }

    private Object inTransaktion(Runnable aenderung) {
        tx.executeWithoutResult(s -> aenderung.run());
        return "gespeichert";
    }

    /** Wie „Dokument bearbeiten“ am PC. */
    private void wechsleArt() {
        LieferantDokument dokument = dokument();
        schutz.pruefeArtwechsel(dokument, LieferantDokumentTyp.SONSTIG);
        dokument.setTyp(LieferantDokumentTyp.SONSTIG);
    }

    private LieferantDokument dokument() {
        return em.find(LieferantDokument.class, ls);
    }

    private LieferantDokumentTyp typ() {
        return tx.execute(s -> dokument().getTyp());
    }

    private static void abgelehnt(Object ergebnis, HttpStatus status, String meldung) {
        assertThat(ergebnis).isInstanceOfSatisfying(ResponseStatusException.class, e -> {
            assertThat(e.getStatusCode()).isEqualTo(status);
            assertThat(e.getReason()).contains(meldung);
        });
    }
}
