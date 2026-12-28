package org.example.kalkulationsprogramm.service.erechnung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.lieferantduplikat.NummernDoppelErgebnisDto;
import org.example.kalkulationsprogramm.service.lieferantduplikat.NummernDoppelBereinigung;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.server.ResponseStatusException;

/**
 * Doppel löschen, während jemand anderes denselben Beleg bearbeitet. Läuft mit H2 und über
 * {@code DatenbankKompatibilitaetNummernDoppelGleichzeitigTest} mit PostgreSQL; dort teilen sich mehrere
 * Tests eine Datenbank, deshalb eigener Lieferant, eigene Nummer und Aufräumen nur der eigenen Zeilen.
 */
@Timeout(60)
@ExtendWith(OutputCaptureExtension.class)
public class NummernDoppelGleichzeitigTest extends DoppelteBelegeTestBasis {

    private static final Authentication ADMIN = new TestingAuthenticationToken("max.mustermann", null);

    private String nummer;
    private LieferantDokument aelter;
    private LieferantDokument juenger;

    @BeforeEach
    void legeDoppelAn() {
        nummer = "RE-" + UUID.randomUUID();
        aelter = beleg(LieferantDokumentTyp.RECHNUNG, nummer, PDF, null, false);
        juenger = beleg(LieferantDokumentTyp.RECHNUNG, nummer, "uuid_juenger.pdf", null, false);
    }

    @Override
    @AfterEach
    void aufraeumen() {
        dokumentRepository.findAllById(List.of(aelter.getId(), juenger.getId())).forEach(dokumentRepository::delete);
        lieferantenRepository.delete(lieferant);
    }

    @Test
    @DisplayName("Das Doppel wird gerade als bezahlt gespeichert: Der Lauf wartet, behält es und löscht das andere")
    void siehtDenNeuenStand() throws Exception {
        NummernDoppelErgebnisDto antwort = loescheWaehrend(juenger, daten -> daten.setBezahlt(true));

        assertThat(antwort.geloescht()).isEqualTo(1);
        assertThat(dokumentRepository.findById(aelter.getId())).isEmpty();
        assertThat(geschaeftsdokumentRepository.findById(juenger.getId())).get()
                .extracting(LieferantGeschaeftsdokument::getBezahlt).isEqualTo(true);
    }

    @Test
    @DisplayName("Die Nummer wird gerade berichtigt: Danach ist es kein Doppel mehr, nichts wird gelöscht")
    void berichtigteNummerIstKeinDoppelMehr() throws Exception {
        loescheWaehrend(juenger, daten -> daten.setDokumentNummer(nummer + "-B"));

        assertThat(dokumentRepository.findAllById(List.of(aelter.getId(), juenger.getId()))).hasSize(2);
    }

    @Test
    @DisplayName("Der Beleg bleibt länger gesperrt: 409 nach dem Zeitlimit, nichts gelöscht, keine Nummer im Log")
    void zeitlimit(CapturedOutput log) {
        transaktion.executeWithoutResult(status -> {
            lade(juenger).getGeschaeftsdaten().setBezahlt(true);
            geschaeftsdokumentRepository.flush();
            long start = System.nanoTime();

            // Mit Zeitlimit: Dieser Test hält die Sperre selbst, ohne Limit im Code hinge er sonst für immer
            assertThatThrownBy(() -> CompletableFuture.supplyAsync(() -> nummernDoppel().loesche(ADMIN))
                    .get(20, TimeUnit.SECONDS)).cause().isInstanceOfSatisfying(ResponseStatusException.class, fehler -> {
                        assertThat(fehler.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
                        assertThat(fehler.getReason()).isEqualTo(NummernDoppelBereinigung.GERADE_IN_BEARBEITUNG);
                    });

            assertThat(Duration.ofNanos(System.nanoTime() - start)).isBetween(Duration.ofSeconds(3),
                    Duration.ofSeconds(20));
        });

        assertThat(dokumentRepository.findAllById(List.of(aelter.getId(), juenger.getId()))).hasSize(2);
        assertThat(log.getAll()).contains("Duplikat-Bereinigung abgebrochen").doesNotContain(nummer);
    }

    /** Ändert den Beleg, startet das Löschen, prüft, dass es wartet, und speichert dann erst fest. */
    private NummernDoppelErgebnisDto loescheWaehrend(LieferantDokument beleg,
            Consumer<LieferantGeschaeftsdokument> aenderung) throws Exception {
        CompletableFuture<NummernDoppelErgebnisDto> lauf = transaktion.execute(status -> {
            aenderung.accept(lade(beleg).getGeschaeftsdaten());
            geschaeftsdokumentRepository.flush();
            var gestartet = CompletableFuture.supplyAsync(() -> nummernDoppel().loesche(ADMIN));
            assertThat(gestartet).failsWithin(Duration.ofMillis(800))
                    .withThrowableOfType(java.util.concurrent.TimeoutException.class);
            return gestartet;
        });
        return lauf.get(20, TimeUnit.SECONDS);
    }
}
