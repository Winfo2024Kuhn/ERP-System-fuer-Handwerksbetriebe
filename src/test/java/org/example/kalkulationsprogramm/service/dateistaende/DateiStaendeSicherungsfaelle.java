package org.example.kalkulationsprogramm.service.dateistaende;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.DateiStandAnlass;
import org.example.kalkulationsprogramm.dto.dateistaende.DateiStaendeDto;
import org.example.kalkulationsprogramm.dto.dateistaende.DateiStandDto;
import org.junit.jupiter.api.Test;

/** Ein- und Ausschalten sowie das Sichern im Hintergrund. Teil von {@link DateiStaendeTestfaelle}. */
abstract class DateiStaendeSicherungsfaelle extends DateiStaendeUmgebung {

    // ---------- Ein- und Ausschalten ----------

    @Test
    void ohneEinschaltenGibtEsKeineStaende() {
        assertThat(dto()).isEqualTo(new DateiStaendeDto(false, 5, 7L, 35L, 0L, List.of(), null));
    }

    @Test
    void einschaltenSichertSofortDenErstenStand() throws IOException {
        verwaltung.schalte(name, true);

        DateiStaendeDto dto = dto();
        assertThat(dto.aktiv()).isTrue();
        assertThat(dto.belegterSpeicher()).isEqualTo(7);
        assertThat(dto.staende()).singleElement().satisfies(s -> {
            assertThat(s.anlass()).isEqualTo(DateiStandAnlass.EINGESCHALTET);
            assertThat(s.gespeichertAm()).isEqualTo(LocalDateTime.of(2026, 12, 29, 14, 30));
            assertThat(s.aktuell()).isTrue();
        });
        assertThat(inhalte()).containsExactly("Stand 1");
        assertThat(dateienInAblage()).containsExactly("1.xlsx");
    }

    @Test
    void nochmalEinschaltenLegtKeinenWeiterenStandAn() throws IOException {
        verwaltung.schalte(name, true);
        schreibe("Stand 2", GESPEICHERT.plusSeconds(60));
        verwaltung.schalte(name, true);

        assertThat(inhalte()).containsExactly("Stand 1");
        assertThat(dto().staende().getFirst().aktuell()).isFalse();
    }

    @Test
    void ausschaltenLoeschtAlleStaendeAberNichtDieDatei() throws IOException {
        verwaltung.schalte(name, true);
        aendereUndSichere(2);
        verwaltung.schalte(name, false);
        verwaltung.schalte(name, false);

        assertThat(dto().aktiv()).isFalse();
        assertThat(dto().staende()).isEmpty();
        assertThat(dateienInAblage()).isEmpty();
        assertThat(datei).hasContent("Stand 2");

        verwaltung.schalte(name, true);
        assertThat(inhalte()).containsExactly("Stand 2");
    }

    @Test
    void gleichzeitigesEinschaltenLegtGenauEinenStandAn() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        List<CompletableFuture<Void>> laeufe = Stream.of(1, 2).map(i -> CompletableFuture.runAsync(() -> {
            try {
                start.await();
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            verwaltung.schalte(name, true);
        })).toList();
        start.countDown();
        for (CompletableFuture<Void> lauf : laeufe) {
            lauf.get(20, TimeUnit.SECONDS);
        }
        assertThat(inhalte()).containsExactly("Stand 1");
    }

    @Test
    void falscheDateiartUndFehlendeDateiWerdenAbgelehnt() throws IOException {
        String pdf = lege("pdf");
        assertThatThrownBy(() -> verwaltung.schalte(pdf, true))
                .isInstanceOf(org.example.kalkulationsprogramm.exception.UngueltigeEingabeException.class);
        Files.delete(datei);
        erwarteFehler(409, "fehlt im Datei-Ordner", () -> verwaltung.schalte(name, true));

        assertThat(dto()).isEqualTo(new DateiStaendeDto(false, 5, null, null, 0L, List.of(), null));
    }

    @Test
    void unbekannterNameUndPfadeGeben404() {
        for (String boese : List.of("gibt-es-nicht.xlsx", "../../etc/passwd", "'; DROP TABLE datei_stand; --",
                "<script>alert(1)</script>.xlsx")) {
            erwarteFehler(404, "Datei gibt es nicht", () -> anzeige.zeige(boese));
            erwarteFehler(404, "Datei gibt es nicht", () -> verwaltung.schalte(boese, true));
        }
    }

    @Test
    void zuWenigPlatzVerhindertDasEinschalten() throws IOException {
        doReturn(false).when(plattenPlatz).reichtFuer(any(), anyLong());

        erwarteFehler(409, "zu wenig Platz", () -> verwaltung.schalte(name, true));

        assertThat(dto().aktiv()).isFalse();
    }

    @Test
    void symbolischerLinkWirdNichtGelesen() throws IOException {
        Path geheim = Files.writeString(UPLOADS.resolve("geheim.txt"), "geheim");
        Files.delete(datei);
        Files.createSymbolicLink(datei, geheim);

        erwarteFehler(409, "fehlt im Datei-Ordner", () -> verwaltung.schalte(name, true));
        Files.delete(datei);
    }

    // ---------- Hintergrundprüfung ----------

    @Test
    void sichertErstNachZehnMinutenRuhe() throws IOException {
        verwaltung.schalte(name, true);
        schreibe("Stand 2", GESPEICHERT.plusSeconds(60));
        pruefung.pruefe();
        uhr.weiter(Duration.ofMinutes(8));
        schreibe("Stand 2b", GESPEICHERT.plusSeconds(120));
        pruefung.pruefe();
        uhr.weiter(Duration.ofMinutes(9));
        pruefung.pruefe();
        assertThat(dto().staende()).hasSize(1);

        uhr.weiter(Duration.ofMinutes(1));
        pruefung.pruefe();
        assertThat(inhalte()).containsExactly("Stand 2b", "Stand 1");
        assertThat(dto().staende()).extracting(DateiStandDto::aktuell).containsExactly(true, false);
        assertThat(dto().staende().getFirst().anlass()).isEqualTo(DateiStandAnlass.GEAENDERT);
    }

    /** PCs dürfen eine alte Änderungszeit mitschicken; sie zählt nicht als „lange unverändert“. */
    @Test
    void alteAenderungszeitWirdErkanntUndTrotzdemAbgewartet() throws IOException {
        verwaltung.schalte(name, true);
        schreibe("Stand 2", GESPEICHERT.minus(Duration.ofDays(400)));
        pruefung.pruefe();
        assertThat(dto().staende()).hasSize(1);

        uhr.weiter(Duration.ofMinutes(10));
        pruefung.pruefe();
        assertThat(inhalte()).containsExactly("Stand 2", "Stand 1");
    }

    @Test
    void gleicherInhaltZiehtNurDieZeitNach() throws IOException {
        verwaltung.schalte(name, true);
        schreibe("Stand 1", GESPEICHERT.plusSeconds(600));
        assertThat(dto().staende().getFirst().aktuell()).isFalse();

        pruefeNachRuhe();

        assertThat(dto().staende()).hasSize(1);
        assertThat(dto().staende().getFirst().aktuell()).isTrue();
        org.mockito.Mockito.clearInvocations(dateiKopie);
        pruefeNachRuhe();
        org.mockito.Mockito.verifyNoInteractions(dateiKopie);
    }

    @Test
    void sechsterStandVerdraengtDenAeltesten() throws IOException {
        verwaltung.schalte(name, true);
        for (int i = 2; i <= 9; i++) {
            aendereUndSichere(i);
            assertThat(dateienInAblage()).hasSizeLessThanOrEqualTo(5).allMatch(d -> d.matches("[1-6]\\.xlsx"));
        }
        assertThat(inhalte()).containsExactly("Stand 9", "Stand 8", "Stand 7", "Stand 6", "Stand 5");
    }

    @Test
    void kurzFehlendeDateiUndFehlerEinerAnderenHaltenNichtsAuf() throws IOException {
        verwaltung.schalte(name, true);
        String zweite = lege("sza");
        Path zweiteDatei = Files.writeString(CAD.resolve(zweite), "Halle 1");
        verwaltung.schalte(zweite, true);
        Files.delete(datei);
        pruefeNachRuhe();
        assertThat(dto().staende()).hasSize(1);

        Files.writeString(datei, "kaputt");
        Files.writeString(zweiteDatei, "Halle 22");
        doAnswer(inv -> {
            if (inv.getArgument(0).equals(datei)) {
                throw new IllegalStateException("unerwartet");
            }
            return inv.callRealMethod();
        }).when(dateiKopie).kopiere(any(), any());
        pruefeNachRuhe();

        assertThat(dto().staende()).hasSize(1);
        assertThat(anzeige.zeige(zweite).staende()).hasSize(2);
    }

    @Test
    void aenderungWaehrendDesKopierensVerwirftDieKopie() throws IOException {
        verwaltung.schalte(name, true);
        schreibe("Stand 2", GESPEICHERT.plusSeconds(60));
        doAnswer(inv -> {
            Object summe = inv.callRealMethod();
            schreibe("Stand 3", GESPEICHERT.plusSeconds(120));
            return summe;
        }).doCallRealMethod().when(dateiKopie).kopiere(any(), any());

        pruefeNachRuhe();
        assertThat(inhalte()).containsExactly("Stand 1");
        assertThat(dateienInAblage()).containsExactly("1.xlsx");

        pruefeNachRuhe();
        assertThat(inhalte()).containsExactly("Stand 3", "Stand 1");
    }

    /** Scheitert die Datenbank nach dem Schreiben, bleiben alle fünf Stände heil und der freie Platz wird neu belegt. */
    @Test
    void rollbackBeschaedigtKeinenStand() throws IOException {
        verwaltung.schalte(name, true);
        for (int i = 2; i <= 5; i++) {
            aendereUndSichere(i);
        }
        schreibe("Stand 6", GESPEICHERT.plusSeconds(999));
        transaktion.executeWithoutResult(status -> {
            var kopf = sperre.sperre(name).orElseThrow();
            assertThat(sicherung.sichere(kopf, DateiStandAnlass.GEAENDERT, null))
                    .isEqualTo(StandSicherung.Ergebnis.GESICHERT);
            status.setRollbackOnly();
        });
        assertThat(inhalte()).containsExactly("Stand 5", "Stand 4", "Stand 3", "Stand 2", "Stand 1");

        schreibe("Stand 7", GESPEICHERT.plusSeconds(1000));
        pruefeNachRuhe();
        assertThat(inhalte()).containsExactly("Stand 7", "Stand 5", "Stand 4", "Stand 3", "Stand 2");
    }
}
