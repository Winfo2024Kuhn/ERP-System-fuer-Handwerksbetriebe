package org.example.kalkulationsprogramm.service.dateistaende;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.AnfrageDokument;
import org.example.kalkulationsprogramm.domain.DateiStandAnlass;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.ProjektArt;
import org.example.kalkulationsprogramm.dto.dateistaende.DateiStandDto;
import org.example.kalkulationsprogramm.repository.AnfrageDokumentRepository;
import org.example.kalkulationsprogramm.service.DateiSpeicherService;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

/**
 * Frühere Stände von Planungsdateien mit echten Dateien und echten Transaktionen. Die Fälle laufen auf H2
 * ({@link DateiStaendeTest}) und gegen PostgreSQL ({@link DateiStaendePostgresTest}).
 */
abstract class DateiStaendeTestfaelle extends DateiStaendeStoerfaelle {

    // ---------- Wiederherstellen ----------

    @Test
    void wiederherstellenHoltDenInhaltUndSichertDenAktuellenVorher() throws IOException {
        verwaltung.schalte(name, true);
        Long erster = dto().staende().getFirst().id();
        schreibe("noch ungesichert", GESPEICHERT.plusSeconds(60));

        wiederherstellung.stelleWiederHer(name, erster);

        assertThat(datei).hasContent("Stand 1");
        assertThat(inhalte()).containsExactly("Stand 1", "noch ungesichert", "Stand 1");
        assertThat(dto().staende()).extracting(DateiStandDto::anlass).containsExactly(
                DateiStandAnlass.WIEDERHERGESTELLT, DateiStandAnlass.VOR_WIEDERHERSTELLEN,
                DateiStandAnlass.EINGESCHALTET);
        assertThat(dto().staende().getFirst().aktuell()).isTrue();
        try (Stream<Path> ordner = Files.list(CAD)) {
            assertThat(ordner.filter(p -> p.getFileName().toString().contains(name)).toList()).containsExactly(datei);
        }
        pruefeNachRuhe();
        assertThat(dto().staende()).hasSize(3);
    }

    @Test
    void aeltesterStandLaesstSichAuchBeiVollenPlaetzenZurueckholen() throws IOException {
        verwaltung.schalte(name, true);
        for (int i = 2; i <= 5; i++) {
            aendereUndSichere(i);
        }
        Long aeltester = dto().staende().getLast().id();
        schreibe("ungesichert", GESPEICHERT.plusSeconds(999));

        wiederherstellung.stelleWiederHer(name, aeltester);

        assertThat(datei).hasContent("Stand 1");
        assertThat(inhalte()).containsExactly("Stand 1", "ungesichert", "Stand 5", "Stand 4", "Stand 3");
        assertThat(dateienInAblage()).hasSize(5);
    }

    /** Scheitert das Ersetzen, nachdem der aktuelle Inhalt gesichert ist, bleibt der gewünschte Stand erhalten. */
    @Test
    void scheitertDasErsetzenBleibtDerAeltesteStandErhalten() throws IOException {
        verwaltung.schalte(name, true);
        for (int i = 2; i <= 5; i++) {
            aendereUndSichere(i);
        }
        Long aeltester = dto().staende().getLast().id();
        schreibe("ungesichert", GESPEICHERT.plusSeconds(999));
        doAnswer(inv -> {
            Object summe = inv.callRealMethod();
            if (!inv.getArgument(0).equals(datei)) {
                schreibe("jemand speichert", GESPEICHERT.plusSeconds(1200));
            }
            return summe;
        }).when(dateiKopie).kopiere(any(), any());

        erwarteFehler(409, "gerade geändert", () -> wiederherstellung.stelleWiederHer(name, aeltester));

        assertThat(datei).hasContent("jemand speichert");
        assertThat(inhalt(aeltester)).isEqualTo("Stand 1");
        assertThat(inhalte()).containsExactly("ungesichert", "Stand 5", "Stand 4", "Stand 3", "Stand 1");
    }

    @Test
    void neuestenUnveraendertenStandZurueckholenAendertNichts() throws IOException {
        verwaltung.schalte(name, true);
        FileTime vorher = Files.getLastModifiedTime(datei);

        wiederherstellung.stelleWiederHer(name, dto().staende().getFirst().id());

        assertThat(Files.getLastModifiedTime(datei)).isEqualTo(vorher);
        assertThat(dto().staende()).hasSize(1);
    }

    @Test
    void inExcelGeoeffneteDateiWirdNichtErsetzt() throws IOException {
        verwaltung.schalte(name, true);
        Long erster = dto().staende().getFirst().id();
        aendereUndSichere(2);
        Path sperrdatei = Files.writeString(CAD.resolve("~$" + name), "x");

        assertThatThrownBy(() -> wiederherstellung.stelleWiederHer(name, erster))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getReason()).isEqualTo(
                        "Die Datei ist noch in Excel geöffnet. Schließ sie überall und versuch es noch einmal."));
        assertThat(datei).hasContent("Stand 2");
        Files.delete(sperrdatei);
    }

    @Test
    void wiederherstellenOhneDateiFremderOderBeschaedigterStand() throws IOException {
        verwaltung.schalte(name, true);
        Long erster = dto().staende().getFirst().id();
        aendereUndSichere(2);
        String andere = lege("xlsx");
        Files.writeString(CAD.resolve(andere), "andere Datei");
        verwaltung.schalte(andere, true);
        Long fremd = anzeige.zeige(andere).staende().getFirst().id();

        for (long unbekannt : new long[] { fremd, 0L, -1L, Long.MAX_VALUE }) {
            erwarteFehler(404, "Stand gibt es nicht", () -> wiederherstellung.stelleWiederHer(name, unbekannt));
            erwarteFehler(404, "Stand gibt es nicht", () -> download.oeffne(name, unbekannt));
        }
        Files.writeString(UPLOADS.resolve("staende").resolve(name).resolve("1.xlsx"), "Unsinn");
        erwarteFehler(409, "beschädigt", () -> wiederherstellung.stelleWiederHer(name, erster));
        assertThat(datei).hasContent("Stand 2");
        Files.delete(datei);
        erwarteFehler(409, "fehlt im Datei-Ordner", () -> wiederherstellung.stelleWiederHer(name, erster));
    }

    // ---------- Download, Löschen, Listen ----------

    @Test
    void downloadNameNenntDatumUndUhrzeit() throws IOException {
        verwaltung.schalte(name, true);
        try (StandDownload.Datei geladen = download.oeffne(name, dto().staende().getFirst().id())) {
            assertThat(geladen.name()).isEqualTo("Kalkulation Müller (Stand 2026-12-29 14-30).xlsx");
            assertThat(geladen.groesse()).isEqualTo(7);
        }
    }

    @Test
    void loeschenMitDemDokumentEntferntAllesErstNachDemCommit() throws IOException {
        verwaltung.schalte(name, true);
        transaktion.executeWithoutResult(status -> {
            verwaltung.loescheMitDokument(name);
            status.setRollbackOnly();
        });
        assertThat(inhalte()).containsExactly("Stand 1");

        transaktion.executeWithoutResult(status -> verwaltung.loescheMitDokument(name));

        assertThat(koepfe.findAll()).isEmpty();
        assertThat(staende.findAll()).isEmpty();
        assertThat(UPLOADS.resolve("staende").resolve(name)).doesNotExist();
        assertThat(datei).exists();
    }

    /** Wird aus einer Anfrage ein Projekt, wandern die Stände mit; erst mit dem Projektdokument verschwinden sie. */
    @Test
    void uebernahmeInsProjektBehaeltDieStaende() throws IOException {
        dokumente.deleteAll(dokumente.findByGespeicherterDateinameIgnoreCase(name).stream().toList());
        Kunde kunde = new Kunde();
        kunde.setKundennummer("STAENDE-1");
        kunde.setName("Max Mustermann");
        Anfrage anfrage = new Anfrage();
        anfrage.setKunde(kunde);
        anfrage.setBauvorhaben("Treppe");
        anfrage.setAnlegedatum(LocalDate.of(2026, 12, 29));
        Projekt projekt = new Projekt();
        projekt.setBauvorhaben("Treppe");
        projekt.setAuftragsnummer("STAENDE-1");
        projekt.setAnlegedatum(LocalDate.of(2026, 12, 29));
        projekt.setBruttoPreis(BigDecimal.ZERO);
        projekt.setProjektArt(ProjektArt.values()[0]);
        projekt.setKundenId(kunde);
        AnfrageDokument anfrageDokument = new AnfrageDokument();
        anfrageDokument.setAnfrage(anfrage);
        anfrageDokument.setOriginalDateiname("Kalkulation Müller.xlsx");
        anfrageDokument.setGespeicherterDateiname(name);
        transaktion.executeWithoutResult(status -> List.of(kunde, anfrage, projekt, anfrageDokument)
                .forEach(em::persist));
        verwaltung.schalte(name, true);
        DateiSpeicherService speicher = speicher(anfrageDokumente, verwaltung);
        try {
            transaktion.executeWithoutResult(status -> {
                speicher.verschiebeAnfragesDatei(anfrageDokument, em.getReference(Projekt.class, projekt.getId()));
                em.remove(em.getReference(Anfrage.class, anfrage.getId()));
            });
            assertThat(anfrageDokumente.findByGespeicherterDateinameIgnoreCase(name)).isEmpty();
            assertThat(inhalte()).containsExactly("Stand 1");

            Long projektDokument = dokumente.findByGespeicherterDateiname(name).orElseThrow().getId();
            transaktion.executeWithoutResult(status -> speicher.loescheDatei(projektDokument));
            assertThat(koepfe.findAll()).isEmpty();
            assertThat(dateienInAblage()).isEmpty();
        } finally {
            transaktion.executeWithoutResult(status -> {
                em.remove(em.getReference(Projekt.class, projekt.getId()));
                em.remove(em.getReference(Kunde.class, kunde.getId()));
            });
        }
    }

    @Test
    void loeschenEinesAnfrageDokumentsEntferntDieStaende() {
        StaendeVerwaltung staendeMock = mock(StaendeVerwaltung.class);
        AnfrageDokumentRepository repository = mock(AnfrageDokumentRepository.class);
        AnfrageDokument dokument = new AnfrageDokument();
        dokument.setGespeicherterDateiname(name);
        when(repository.findById(5L)).thenReturn(Optional.of(dokument));
        DateiSpeicherService speicher = speicher(repository, staendeMock);

        speicher.loescheAnfrageDatei(5L);

        verify(staendeMock).loescheMitDokument(name);
        verify(repository).delete(dokument);
    }

    @Test
    void hochladenSchaltetNurPassendeEinUndFehlerSchadenNicht() throws IOException {
        String ohneDatei = lege("tcd");
        TestDokument tabelle = new TestDokument(name);
        TestDokument fehlt = new TestDokument(ohneDatei);
        TestDokument pdf = new TestDokument("abc.pdf");

        dokumentStaende.nachHochladen(false, List.of(tabelle));
        assertThat(tabelle.aktiv).isFalse();
        dokumentStaende.nachHochladen(true, List.of(fehlt, pdf, tabelle));

        assertThat(List.of(tabelle.aktiv, fehlt.aktiv, pdf.aktiv)).containsExactly(true, false, false);
        assertThat(List.of(tabelle.moeglich, fehlt.moeglich, pdf.moeglich)).containsExactly(true, true, false);
        assertThat(koepfe.findAll()).filteredOn(k -> k.isAktiv()).hasSize(1);
    }

    static class TestDokument implements org.example.kalkulationsprogramm.dto.dateistaende.DokumentMitStaenden {
        private final String dateiname;
        private boolean moeglich;
        private boolean aktiv;

        TestDokument(String dateiname) {
            this.dateiname = dateiname;
        }

        @Override
        public String getGespeicherterDateiname() {
            return dateiname;
        }

        @Override
        public void setStaendeMoeglich(boolean moeglich) {
            this.moeglich = moeglich;
        }

        @Override
        public void setStaendeAktiv(boolean aktiv) {
            this.aktiv = aktiv;
        }
    }
}
