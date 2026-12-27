package org.example.kalkulationsprogramm.service.langzeitkrankmeldung;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.example.kalkulationsprogramm.domain.AbwesenheitsTyp;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag.Status;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag.Typ;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** Stündlicher Lauf und Büro im selben Moment: zwei echte Transaktionen, der zweite wartet und sieht den neuen Stand. */
@Transactional(propagation = Propagation.NOT_SUPPORTED)
public class KrankheitstageGleichzeitigTest extends LangeKrankheitTestbasis {

    @Autowired PlatformTransactionManager transaktionen;

    private Long meldung;

    @BeforeEach
    @Override
    void grundstand() {
        in(super::grundstand);
    }

    /** Hier rollt nichts von selbst zurück. */
    @AfterEach
    void aufraeumen() {
        in(() -> {
            for (String was : new String[] { "Abwesenheit a WHERE a", "MonatsSaldo a WHERE a", "Urlaubsantrag a WHERE a", "ZeitkontoVersion a WHERE a" }) {
                em.getEntityManager().createQuery("DELETE FROM " + was + ".mitarbeiter.id = :id").setParameter("id", max.getId()).executeUpdate();
            }
            if (meldung != null) em.remove(krankmeldungen.findeMitPhasen(meldung));
            em.flush();
            em.remove(em.find(Mitarbeiter.class, max.getId()));
        });
    }

    private void in(Runnable arbeit) {
        new TransactionTemplate(transaktionen).executeWithoutResult(t -> arbeit.run());
    }

    /** {@code erster} läuft fast fertig, dann startet {@code zweiter}; erst danach geht es in {@code danach} weiter. */
    private void gleichzeitig(Runnable erster, Runnable danach, Runnable zweiter) throws Exception {
        CountDownLatch bereit = new CountDownLatch(1);
        CompletableFuture<Void> a = CompletableFuture.runAsync(() -> in(() -> {
            erster.run();
            em.flush();
            bereit.countDown();
            warten();
            danach.run();
        }));
        assertThat(bereit.await(10, TimeUnit.SECONDS)).isTrue();
        CompletableFuture<Void> b = CompletableFuture.runAsync(zweiter);
        a.get(20, TimeUnit.SECONDS);
        b.get(20, TimeUnit.SECONDS);
    }

    private static void warten() {
        try {
            Thread.sleep(700);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Morgen ist Urlaub, das Attest ist schon bestätigt: Der Lauf von morgen wandelt den Tag um. */
    private Long urlaubMorgenMitAttest() {
        Long[] antrag = new Long[1];
        in(() -> {
            antrag[0] = genehmigt(Typ.URLAUB, HEUTE.plusDays(1), HEUTE.plusDays(1)).getId();
            meldung = krankSeit(HEUTE.minusDays(7));
            meldung(meldung).setAttestBestaetigtAm(HEUTE);
        });
        StellbareUhr.stelleAuf(HEUTE.plusDays(1));
        return antrag[0];
    }

    private void bleibtKrank(Long antrag) {
        in(() -> {
            LocalDate morgen = HEUTE.plusDays(1);
            assertThat(kalender(morgen, morgen)).containsExactly(morgen + " KRANKHEIT 8.00");
            assertThat(em.find(Urlaubsantrag.class, antrag).getStatus()).isEqualTo(Status.STORNIERT);
        });
    }

    @Test
    @DisplayName("Der Lauf wandelt gerade um, das Büro storniert den Urlaub: Der Krankheitstag bleibt")
    void laufVorStorno() throws Exception {
        Long antrag = urlaubMorgenMitAttest();
        gleichzeitig(() -> eintragen.fortschreiben(meldung), () -> { }, () -> antraege.stornoAntrag(antrag));
        bleibtKrank(antrag);
    }

    @Test
    @DisplayName("Das Büro storniert den Urlaub, der Lauf wartet und trägt den Tag dann selbst als krank ein")
    void stornoVorLauf() throws Exception {
        Long antrag = urlaubMorgenMitAttest();
        gleichzeitig(() -> antraege.stornoAntrag(antrag), () -> { }, () -> eintragen.fortschreiben(meldung));
        bleibtKrank(antrag);
    }

    @Test
    @DisplayName("Der Lauf ändert den Tag, das Büro löscht ihn von Hand: Es entscheidet nach dem neuen Stand, Urlaub kommt zurück")
    void laufVorLoeschen() throws Exception {
        Long antrag = urlaubMorgenMitAttest();
        LocalDate morgen = HEUTE.plusDays(1);
        Long[] tag = new Long[1];
        in(() -> tag[0] = tag(morgen).getId());
        gleichzeitig(() -> eintragen.fortschreiben(meldung), () -> { }, () -> abwesenheiten.loescheAbwesenheit(tag[0]));
        in(() -> {
            assertThat(kalender(morgen, morgen)).containsExactly(morgen + " URLAUB 8.00");
            assertThat(tag(morgen).getUrlaubsantrag().getId()).isEqualTo(antrag);
        });
    }

    @Test
    @DisplayName("Meldung zurücknehmen und Krankheitsantrag stornieren zugleich: keine Verklemmung, der Urlaub ist wieder da")
    void meldungUndStorno() throws Exception {
        LocalDate tag = HEUTE.minusDays(3);
        Long[] krank = new Long[1];
        in(() -> {
            abwesenheiten.bucheAbwesenheit(max.getId(), tag, AbwesenheitsTyp.URLAUB, false);
            krank[0] = offen(Typ.KRANKHEIT, tag, tag).getId();
            antraege.approveAntrag(krank[0], true);
            meldung = krankSeit(HEUTE.minusDays(7));
        });
        gleichzeitig(() -> eintragen.sperre(max.getId()), () -> krankmeldungen.abbrechen(meldung), () -> antraege.stornoAntrag(krank[0]));
        in(() -> assertThat(kalender(HEUTE.minusDays(7), HEUTE)).containsExactly(tag + " URLAUB 8.00"));
    }

    @Test
    @DisplayName("Der Lauf trägt ein und ein Admin hakt das Gespräch ab, das Büro beendet zugleich: kein Konflikt, beides gilt")
    void laufVorBeenden() throws Exception {
        in(() -> meldung = krankSeit(HEUTE.minusDays(7)));
        LocalDate morgen = HEUTE.plusDays(1);
        StellbareUhr.stelleAuf(morgen);
        gleichzeitig(() -> {
            eintragen.fortschreiben(meldung);
            attest.gespraechAngeboten(meldung, krankmeldungen.findeMitPhasen(meldung).getVersion());
        }, () -> { }, () -> krankmeldungen.beenden(meldung, HEUTE));
        in(() -> {
            assertThat(kalender(HEUTE.minusDays(7), morgen)).containsExactlyElementsOf(krank(HEUTE.minusDays(7), HEUTE));
            assertThat(meldung(meldung).getBemAngebotenAm()).isEqualTo(morgen);
        });
    }

    @Test
    @DisplayName("Geschäftsführer trägt denselben Urlaub zweimal zugleich ein: Nur einer kommt durch")
    void geschaeftsfuehrerDoppelt() throws Exception {
        in(() -> em.find(Mitarbeiter.class, max.getId()).setIstGeschaeftsfuehrer(true));
        CompletableFuture<Throwable> fehler = new CompletableFuture<>();
        gleichzeitig(() -> antraege.createAntrag(max.getId(), HEUTE, HEUTE, null, Typ.URLAUB), () -> { }, () -> {
            try {
                antraege.createAntrag(max.getId(), HEUTE, HEUTE, null, Typ.URLAUB);
                fehler.complete(null);
            } catch (RuntimeException e) {
                fehler.complete(e);
            }
        });
        assertThat(fehler.get()).isInstanceOf(IllegalStateException.class);
        in(() -> assertThat(antraege.getAntraegeByMitarbeiter(max.getId())).hasSize(1));
    }

    @Test
    @DisplayName("Der Monat wird gerade abgeschlossen: Genehmigen wartet und lehnt dann ab")
    void abschlussVorGenehmigen() throws Exception {
        Long[] antrag = new Long[1];
        in(() -> antrag[0] = offen(Typ.URLAUB, HEUTE, HEUTE).getId());
        CompletableFuture<Throwable> fehler = new CompletableFuture<>();
        gleichzeitig(() -> {
            eintragen.sperre(max.getId());
            festschreiben(2026, 12);
        }, () -> { }, () -> {
            try {
                antraege.approveAntrag(antrag[0], null);
                fehler.complete(null);
            } catch (RuntimeException e) {
                fehler.complete(e);
            }
        });
        assertThat(fehler.get()).isNotNull().hasMessageContaining("festgeschrieben");
        in(() -> assertThat(kalender(HEUTE, HEUTE)).isEmpty());
    }
}
