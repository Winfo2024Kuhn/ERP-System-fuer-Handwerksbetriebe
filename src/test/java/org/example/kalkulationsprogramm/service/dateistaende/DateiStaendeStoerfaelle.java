package org.example.kalkulationsprogramm.service.dateistaende;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.example.kalkulationsprogramm.domain.AnfrageDokument;
import org.example.kalkulationsprogramm.domain.DateiStaende;
import org.example.kalkulationsprogramm.domain.DateiStaendeFehler;
import org.example.kalkulationsprogramm.repository.AnfrageDokumentRepository;
import org.example.kalkulationsprogramm.service.DateiSpeicherService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Was schiefgehen kann: Sperren, volle Platte, kaputte oder verwaiste Dateien. Teil von {@link DateiStaendeTestfaelle}. */
abstract class DateiStaendeStoerfaelle extends DateiStaendeSicherungsfaelle {

    static Path standOrdner(String dateiname) {
        return UPLOADS.resolve("staende").resolve(dateiname);
    }

    static void warte(CountDownLatch zeichen) {
        try {
            zeichen.await(30, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Führt {@code waehrenddessen} aus, solange ein anderer Lauf die Datei gesperrt hält. */
    private void beiGesperrter(String dateiname, Runnable waehrenddessen) throws Exception {
        CountDownLatch gesperrt = new CountDownLatch(1);
        CountDownLatch fertig = new CountDownLatch(1);
        CompletableFuture<Void> andere = CompletableFuture.runAsync(() -> transaktion.executeWithoutResult(s -> {
            sperre.sperre(dateiname).orElseThrow();
            gesperrt.countDown();
            warte(fertig);
        }));
        try {
            assertThat(gesperrt.await(10, TimeUnit.SECONDS)).isTrue();
            waehrenddessen.run();
        } finally {
            fertig.countDown();
        }
        andere.get(10, TimeUnit.SECONDS);
    }

    // ---------- Dokumente löschen ----------

    /** So löscht {@code ProjektManagementService.loescheProjekt}: alle Dokumente in einer Transaktion. */
    @Test
    void gesperrtesZweitesDokumentLaesstDateiUndStaendeDesErstenStehen() throws Exception {
        String zweite = lege("xlsx");
        Files.writeString(CAD.resolve(zweite), "zweite Datei");
        verwaltung.schalte(name, true);
        verwaltung.schalte(zweite, true);
        Path hochgeladen = Files.writeString(UPLOADS.resolve(name), "hochgeladen");
        DateiSpeicherService speicher = speicher(anfrageDokumente, verwaltung);
        List<Long> ids = List.of(name, zweite).stream()
                .map(n -> dokumente.findByGespeicherterDateiname(n).orElseThrow().getId()).toList();
        Runnable loescheAlle = () -> transaktion.executeWithoutResult(s -> ids.forEach(speicher::loescheDatei));

        beiGesperrter(zweite, () -> erwarteFehler(409, "gerade gesichert", loescheAlle));

        assertThat(hochgeladen).exists();
        assertThat(inhalte()).containsExactly("Stand 1");

        loescheAlle.run();
        assertThat(hochgeladen).doesNotExist();
        assertThat(dateienInAblage()).isEmpty();
        assertThat(koepfe.findAll()).isEmpty();
    }

    @Test
    void anfrageDateiVerschwindetErstNachDemCommit() {
        AnfrageDokumentRepository repository = mock(AnfrageDokumentRepository.class);
        AnfrageDokument dokument = new AnfrageDokument();
        dokument.setGespeicherterDateiname(name);
        when(repository.findById(5L)).thenReturn(Optional.of(dokument));
        DateiSpeicherService speicher = speicher(repository, verwaltung);

        transaktion.executeWithoutResult(status -> {
            speicher.loescheAnfrageDatei(5L);
            status.setRollbackOnly();
        });
        assertThat(datei).exists();

        transaktion.executeWithoutResult(status -> speicher.loescheAnfrageDatei(5L));
        assertThat(datei).doesNotExist();
    }

    /** Das Einschalten hat das Dokument schon gefunden und wartet an der Sperre, dann erst wird es gelöscht. */
    @Test
    void einschaltenPrueftNachDemWartenObEsDasDokumentNochGibt() throws Exception {
        verwaltung.schalte(name, true);
        verwaltung.schalte(name, false);
        CountDownLatch gesperrt = new CountDownLatch(1);
        CompletableFuture<Void> loeschen = CompletableFuture.runAsync(() -> transaktion.executeWithoutResult(s -> {
            sperre.sperre(name).orElseThrow();
            gesperrt.countDown();
            warteBisJemandAnEinerSperreWartet();
            dokumente.delete(dokumente.findByGespeicherterDateiname(name).orElseThrow());
        }));
        assertThat(gesperrt.await(10, TimeUnit.SECONDS)).isTrue();

        erwarteFehler(404, "Datei gibt es nicht", () -> verwaltung.schalte(name, true));

        loeschen.get(10, TimeUnit.SECONDS);
        assertThat(koepfe.findAll()).noneMatch(DateiStaende::isAktiv);
        assertThat(standOrdner(name)).doesNotExist();
    }

    // ---------- Aufräumen ----------

    @Test
    void aufraeumenLoeschtNurWasZuKeinemStandGehoert() throws IOException {
        verwaltung.schalte(name, true);
        Files.writeString(standOrdner(name).resolve("4.xlsx"), "Rest");
        String ausgeschaltet = lege("sza");
        Path verwaist = Files.createDirectories(standOrdner(ausgeschaltet));
        Files.writeString(verwaist.resolve("3.sza"), "Rest");
        Files.writeString(verwaist.resolve("neu.tmp"), "Rest");
        Path fremd = Files.createDirectories(standOrdner("notizen")).resolve("1.txt");
        Files.writeString(fremd, "bleibt");
        Path daneben = Files.writeString(UPLOADS.resolve(ausgeschaltet), "bleibt");

        aufraeumung.raeumeAuf();

        assertThat(verwaist).doesNotExist();
        assertThat(dateienInAblage()).containsExactly("1.xlsx");
        assertThat(inhalte()).containsExactly("Stand 1");
        assertThat(fremd).exists();
        assertThat(daneben).exists();
        assertThat(koepfe.findAll()).hasSize(1);
        Files.delete(fremd);
        Files.delete(daneben);
    }

    @Test
    void aufraeumenEntferntStaendeOhneDokument() throws IOException {
        verwaltung.schalte(name, true);
        lege("pdf");
        dokumente.delete(dokumente.findByGespeicherterDateiname(name).orElseThrow());

        aufraeumung.raeumeAuf();

        assertThat(koepfe.findAll()).isEmpty();
        assertThat(standOrdner(name)).doesNotExist();
        assertThat(datei).exists();
    }

    @Test
    void aufraeumenStoertLaufendesEinschaltenNicht() throws Exception {
        CountDownLatch kopiert = new CountDownLatch(1);
        CountDownLatch weiter = new CountDownLatch(1);
        doAnswer(inv -> {
            Object summe = inv.callRealMethod();
            kopiert.countDown();
            warte(weiter);
            return summe;
        }).when(dateiKopie).kopiere(any(), any());
        CompletableFuture<Void> einschalten = CompletableFuture.runAsync(() -> verwaltung.schalte(name, true));
        assertThat(kopiert.await(10, TimeUnit.SECONDS)).isTrue();

        aufraeumung.raeumeAuf();
        weiter.countDown();
        einschalten.get(10, TimeUnit.SECONDS);

        assertThat(inhalte()).containsExactly("Stand 1");
    }

    // ---------- Letzter Fehler ----------

    @Test
    void vollePlatteStehtAmDokumentBisWiederGesichertIst() throws IOException {
        verwaltung.schalte(name, true);
        assertThat(dto().letzterFehler()).isNull();
        doReturn(false).when(plattenPlatz).reichtFuer(any(), anyLong());
        aendereUndSichere(2);
        assertThat(dto().letzterFehler()).isEqualTo(DateiStaendeFehler.KEIN_PLATZ);

        doReturn(true).when(plattenPlatz).reichtFuer(any(), anyLong());
        pruefeNachRuhe();
        assertThat(dto().letzterFehler()).isNull();
        assertThat(inhalte()).containsExactly("Stand 2", "Stand 1");
    }

    @Test
    void fehlerVerschwindetAuchWennDieAlteDateiZurueckkommt() throws IOException {
        verwaltung.schalte(name, true);
        doReturn(false).when(plattenPlatz).reichtFuer(any(), anyLong());
        aendereUndSichere(2);
        assertThat(dto().letzterFehler()).isEqualTo(DateiStaendeFehler.KEIN_PLATZ);
        schreibe("Stand 1", GESPEICHERT);

        pruefung.pruefe();

        assertThat(dto().letzterFehler()).isNull();
        assertThat(dto().staende()).hasSize(1);
    }

    @Test
    void vollePlatteBeimWiederherstellenBleibtNachDemAbbruchStehen() throws IOException {
        verwaltung.schalte(name, true);
        Long erster = dto().staende().getFirst().id();
        schreibe("ungesichert", GESPEICHERT.plusSeconds(60));
        doReturn(false).when(plattenPlatz).reichtFuer(any(), anyLong());

        erwarteFehler(409, "zu wenig Platz", () -> wiederherstellung.stelleWiederHer(name, erster));

        assertThat(datei).hasContent("ungesichert");
        assertThat(dto().letzterFehler()).isEqualTo(DateiStaendeFehler.KEIN_PLATZ);
    }

    @Test
    void nichtLesbarZaehltErstBeimZweitenMalInFolge() throws IOException {
        verwaltung.schalte(name, true);
        doAnswer(inv -> {
            throw new AccessDeniedException("gesperrt");
        }).when(dateiKopie).kopiere(any(), any());
        aendereUndSichere(2);
        assertThat(dto().letzterFehler()).isNull();

        pruefeNachRuhe();
        assertThat(dto().letzterFehler()).isEqualTo(DateiStaendeFehler.NICHT_LESBAR);

        doCallRealMethod().when(dateiKopie).kopiere(any(), any());
        pruefeNachRuhe();
        assertThat(dto().letzterFehler()).isNull();
        assertThat(inhalte()).containsExactly("Stand 2", "Stand 1");
    }

    @Test
    void inExcelGesperrteDateiIstKeinFehler() throws IOException {
        verwaltung.schalte(name, true);
        Path sperrdatei = Files.writeString(CAD.resolve("~$" + name), "x");
        doAnswer(inv -> {
            throw new AccessDeniedException("gesperrt");
        }).when(dateiKopie).kopiere(any(), any());
        aendereUndSichere(2);
        pruefeNachRuhe();
        pruefeNachRuhe();

        assertThat(dto().letzterFehler()).isNull();
        Files.delete(sperrdatei);
    }

    // ---------- Beschädigte Stände ----------

    @Test
    void beschaedigterStandWirdNichtAusgeliefert() throws IOException {
        verwaltung.schalte(name, true);
        Long id = dto().staende().getFirst().id();
        Path stand = standOrdner(name).resolve("1.xlsx");

        Files.writeString(stand, "Stand X");
        erwarteFehler(409, "beschädigt", () -> download.oeffne(name, id));
        Files.writeString(stand, "Stand");
        erwarteFehler(409, "beschädigt", () -> download.oeffne(name, id));
        Files.delete(stand);
        erwarteFehler(409, "beschädigt", () -> download.oeffne(name, id));
    }

    /** Der aktuelle Inhalt darf nur überschrieben werden, wenn er in einem heilen Stand steckt. */
    @ParameterizedTest
    @ValueSource(strings = { "fehlt", "kaputt!", "kurz" })
    void wiederherstellenSichertNeuWennDerNeuesteStandKaputtIst(String schaden) throws IOException {
        verwaltung.schalte(name, true);
        Long erster = dto().staende().getFirst().id();
        aendereUndSichere(2);
        Path neuester = standOrdner(name).resolve("2.xlsx");
        if ("fehlt".equals(schaden)) {
            Files.delete(neuester);
        } else {
            Files.writeString(neuester, schaden);
        }

        wiederherstellung.stelleWiederHer(name, erster);

        assertThat(datei).hasContent("Stand 1");
        assertThat(inhalte()).containsExactly("Stand 1", "Stand 2", "Stand 1");
    }

    @Test
    void inLibreOfficeGeoeffneteDateiWirdNichtErsetzt() throws IOException {
        verwaltung.schalte(name, true);
        Long erster = dto().staende().getFirst().id();
        aendereUndSichere(2);
        Path sperrdatei = Files.writeString(CAD.resolve(".~lock." + name + "#"), "x");

        erwarteFehler(409, "noch in LibreOffice geöffnet", () -> wiederherstellung.stelleWiederHer(name, erster));

        assertThat(datei).hasContent("Stand 2");
        Files.delete(sperrdatei);
    }
}
