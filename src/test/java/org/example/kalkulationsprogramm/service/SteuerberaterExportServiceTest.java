package org.example.kalkulationsprogramm.service;

import org.example.kalkulationsprogramm.domain.*;
import org.example.kalkulationsprogramm.dto.SteuerberaterPaketDto;
import org.example.kalkulationsprogramm.repository.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.*;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class SteuerberaterExportServiceTest {
    @TempDir Path uploads;

    @Test
    void paketEnthaeltCsvPdfBelegeUndFehlendeDateiInLiesmich() throws Exception {
        Beleg bezahlt = beleg(1L, "bezahlt.pdf", "Musterbaustoffe GmbH");
        Beleg offen = beleg(2L, "offen.jpg", "Musterbaustoffe GmbH");
        Beleg fehlt = beleg(3L, "fehlt.png", "Musterbaustoffe GmbH");
        Files.createDirectories(uploads.resolve("belege"));
        Files.writeString(uploads.resolve("belege/bezahlt.pdf"), "pdf");
        Files.writeString(uploads.resolve("belege/offen.jpg"), "jpg");
        SteuerberaterExportService service = service(List.of(bezahlt, offen, fehlt));
        LieferantGeschaeftsdokument daten = new LieferantGeschaeftsdokument(); daten.setBezahlt(true); daten.setBezahltAm(LocalDate.of(2026, 9, 12));
        LieferantDokument dokument = new LieferantDokument(); dokument.setGeschaeftsdaten(daten);
        when(lieferantDokumente.findByBelegIds(any())).thenReturn(List.of(verknuepfung(bezahlt, dokument)));

        Map<String, String> entries = unzip(service.erzeugeZip(2026, 9, new Mitarbeiter(), true));

        assertThat(entries.keySet()).anyMatch(n -> n.endsWith("01_Kassenbuch_2026-09.pdf"));
        assertThat(entries.keySet()).anyMatch(n -> n.endsWith("02_Buchungen_DATEV_2026-09.csv"));
        String rechnungen = entries.entrySet().stream().filter(e -> e.getKey().endsWith("03_Eingangsrechnungen_2026-09.csv")).findFirst().orElseThrow().getValue();
        assertThat(rechnungen).contains("12.09.2026", "offen");
        assertThat(entries.keySet()).anyMatch(n -> n.contains("04_Belege/0001_2026-09-10_Musterbaustoffe_GmbH.pdf"));
        assertThat(entries.keySet()).anyMatch(n -> n.contains("04_Belege/0002_2026-09-10_Musterbaustoffe_GmbH.jpg"));
        assertThat(entries.entrySet().stream().filter(e -> e.getKey().endsWith("LIESMICH.txt")).findFirst().orElseThrow().getValue()).contains("Fehlende Dateien", "fehlt.png");
        verify(anteile).findByBelegIds(List.of(1L, 2L, 3L));
        verify(lieferantDokumente).findByBelegIds(List.of(1L, 2L, 3L));
        verify(lieferantDokumente, never()).findByBelegId(anyLong());
    }

    @Test
    void vorpruefungNenntFehlendesKontoUndZahlungsart() {
        Beleg ohneKonto = beleg(1L, "a.pdf", "Musterbaustoffe GmbH"); ohneKonto.setSachkonto(null);
        Beleg ohneZahlungsart = beleg(2L, "b.pdf", "Musterbaustoffe GmbH"); ohneZahlungsart.setZahlungsart(" ");
        SteuerberaterExportService service = service(List.of(ohneKonto, ohneZahlungsart));

        SteuerberaterPaketDto.Vorpruefung result = service.pruefe(2026, 2);

        assertThat(result.getAnzahlBelege()).isEqualTo(2);
        assertThat(result.getOffenePunkte()).extracting(SteuerberaterPaketDto.OffenerPunkt::getWasFehlt)
                .containsExactly("Konto fehlt", "Zahlungsart fehlt");
        assertThat(result.isBeraternummerFehlt()).isFalse();
        assertThat(result.isMandantennummerFehlt()).isFalse();
    }

    /** Ein Konto gibt es nur bei Bargeld; dort fehlt es auch nur, wenn sich keins ableiten lässt. */
    @Test
    void vorpruefungVermisstDasKontoNurBeiBargeld() {
        Beleg karte = ohneKonto(1L, BelegKategorie.BANK);
        Beleg bar = ohneKonto(2L, BelegKategorie.KASSE_AUSGABE);
        Beleg einnahme = ohneKonto(3L, BelegKategorie.KASSE_EINNAHME);
        Beleg einlage = ohneKonto(4L, BelegKategorie.PRIVATEINLAGE);
        Beleg zurBank = ohneKonto(5L, BelegKategorie.KASSE_AUSGABE);
        zurBank.setQuelle(BelegQuelle.TRANSFER);

        assertThat(service(List.of(karte, bar, einnahme, einlage, zurBank)).pruefe(2026, 9).getOffenePunkte())
                .extracting(SteuerberaterPaketDto.OffenerPunkt::getBelegId, SteuerberaterPaketDto.OffenerPunkt::getWasFehlt)
                .containsExactly(tuple(2L, "Konto fehlt"), tuple(3L, "Konto fehlt"));
    }

    private Beleg ohneKonto(long id, BelegKategorie kategorie) {
        Beleg b = beleg(id, "a.pdf", "Musterbaustoffe GmbH");
        b.setBelegKategorie(kategorie);
        b.setSachkonto(null);
        return b;
    }

    @Test
    void vorpruefungErlaubtLeereZahlungsartBeiEigenenUndUmbuchungen() {
        Beleg eigeneEinlage = beleg(1L, "a.pdf", "Musterbaustoffe GmbH"); eigeneEinlage.setBelegKategorie(BelegKategorie.PRIVATEINLAGE); eigeneEinlage.setZahlungsart("");
        Beleg eigeneEntnahme = beleg(2L, "b.pdf", "Musterbaustoffe GmbH"); eigeneEntnahme.setBelegKategorie(BelegKategorie.PRIVATENTNAHME); eigeneEntnahme.setZahlungsart(" ");
        Beleg umbuchung = beleg(3L, "c.pdf", "Musterbaustoffe GmbH"); umbuchung.setIstUmbuchung(true); umbuchung.setZahlungsart(null);
        Beleg normal = beleg(4L, "d.pdf", "Musterbaustoffe GmbH"); normal.setZahlungsart("");

        SteuerberaterPaketDto.Vorpruefung result = service(List.of(eigeneEinlage, eigeneEntnahme, umbuchung, normal)).pruefe(2026, 9);

        assertThat(result.getOffenePunkte()).extracting(SteuerberaterPaketDto.OffenerPunkt::getBelegId).containsExactly(4L);
        assertThat(result.getOffenePunkte()).extracting(SteuerberaterPaketDto.OffenerPunkt::getWasFehlt).containsExactly("Zahlungsart fehlt");
    }

    @Test
    void vorpruefungMeldetUnbekanntenMwstSatz() {
        Beleg nurSatz = beleg(1L, "a.pdf", "Musterbaustoffe GmbH"); nurSatz.setMwstSatz(new BigDecimal("16"));
        Beleg konto = beleg(2L, "b.pdf", "Musterbaustoffe GmbH"); konto.setMwstSatz(new BigDecimal("16")); konto.setSachkonto(null);
        Beleg alles = beleg(3L, "c.pdf", "Musterbaustoffe GmbH"); alles.setMwstSatz(new BigDecimal("16")); alles.setSachkonto(null); alles.setZahlungsart("");

        assertThat(service(List.of(nurSatz, konto, alles)).pruefe(2026, 9).getOffenePunkte())
                .extracting(SteuerberaterPaketDto.OffenerPunkt::getWasFehlt)
                .containsExactly("MwSt-Satz prüfen", "Konto fehlt, MwSt-Satz prüfen", "Konto und Zahlungsart fehlen, MwSt-Satz prüfen");
    }

    @Test
    void vorpruefungLaesstBekannteFehlendeUndSteuerfreieBuchungenInRuhe() {
        Beleg alt = beleg(1L, "a.pdf", "Musterbaustoffe GmbH"); alt.setMwstSatz(new BigDecimal("0.19"));
        Beleg ohne = beleg(2L, "b.pdf", "Musterbaustoffe GmbH"); ohne.setMwstSatz(null);
        Beleg privat = beleg(3L, "c.pdf", "Musterbaustoffe GmbH"); privat.setBelegKategorie(BelegKategorie.PRIVATENTNAHME); privat.setMwstSatz(new BigDecimal("16"));
        Beleg transfer = beleg(4L, "d.pdf", "Musterbaustoffe GmbH"); transfer.setQuelle(BelegQuelle.TRANSFER); transfer.setMwstSatz(new BigDecimal("16"));
        Beleg bank = beleg(5L, "e.pdf", "Musterbaustoffe GmbH"); bank.setBelegKategorie(BelegKategorie.BANK); bank.setMwstSatz(new BigDecimal("16"));

        assertThat(service(List.of(alt, ohne, privat, transfer, bank)).pruefe(2026, 9).getOffenePunkte()).isEmpty();
    }

    @Test
    void eingangsrechnungsListeZeigtFestgeschriebenenAltsatzInProzent() throws Exception {
        Beleg alt = beleg(1L, "a.pdf", "Musterbaustoffe GmbH"); alt.setMwstSatz(new BigDecimal("0.19")); alt.setFestgeschrieben(true);

        Map<String, String> entries = unzip(service(List.of(alt)).erzeugeZip(2026, 9, new Mitarbeiter(), false));

        String liste = entries.entrySet().stream().filter(e -> e.getKey().contains("03_Eingangsrechnungen")).findFirst().orElseThrow().getValue();
        assertThat(liste).contains(";10;19,00;11,90;").doesNotContain("0,19");
        assertThat(alt.getMwstSatz()).isEqualTo(new BigDecimal("0.19"));
    }

    private BelegKostenstellenAnteilRepository anteile;
    private LieferantDokumentRepository lieferantDokumente;

    private SteuerberaterExportService service(List<Beleg> belege) {
        BelegRepository belegRepository = mock(BelegRepository.class); anteile = mock(BelegKostenstellenAnteilRepository.class); lieferantDokumente = mock(LieferantDokumentRepository.class);
        KasseEinstellungRepository einstellungen = mock(KasseEinstellungRepository.class); FirmeninformationRepository firmen = mock(FirmeninformationRepository.class);
        BelegeKasseExportPdfService pdf = mock(BelegeKasseExportPdfService.class); KasseDatevExportService datev = mock(KasseDatevExportService.class);
        when(belegRepository.findGeprueftImZeitraumNachNummer(any(), any())).thenReturn(belege);
        when(anteile.findByBelegIds(any())).thenReturn(List.of());
        when(lieferantDokumente.findByBelegIds(any())).thenReturn(List.of());
        KasseEinstellung e = new KasseEinstellung(); e.setDatevBeraternummer("123"); e.setDatevMandantennummer("45"); e.setKassenkontoNummer("1000"); e.setBankkontoNummer("1200"); when(einstellungen.findSingleton()).thenReturn(Optional.of(e));
        Firmeninformation f = new Firmeninformation(); f.setFirmenname("Musterbetrieb GmbH"); when(firmen.findFirmeninformation()).thenReturn(Optional.of(f));
        try { Path p = Files.createTempFile(uploads, "pdf", ".pdf"); Files.writeString(p, "pdf"); when(pdf.generatePdf(anyInt(), anyInt(), any(), eq(true))).thenReturn(p); } catch (Exception ex) { throw new RuntimeException(ex); }
        when(datev.erzeugeCsvBytes(any())).thenReturn("datev".getBytes(StandardCharsets.UTF_8));
        SteuerberaterExportService service = new SteuerberaterExportService(belegRepository, anteile, lieferantDokumente, einstellungen, firmen, pdf, datev);
        ReflectionTestUtils.setField(service, "uploadPath", uploads.toString()); return service;
    }

    private static Beleg beleg(Long id, String datei, String lieferantName) {
        Beleg b = new Beleg(); b.setId(id); b.setBelegDatum(LocalDate.of(2026, 9, 10)); b.setLaufendeNummer(id); b.setGespeicherterDateiname(datei); b.setOriginalDateiname(datei); b.setBetragNetto(BigDecimal.TEN); b.setBetragBrutto(new BigDecimal("11.90")); b.setMwstSatz(new BigDecimal("19")); b.setZahlungsart("Bar"); b.setBeschreibung("Material"); b.setBelegKategorie(BelegKategorie.KASSE_AUSGABE);
        Sachkonto konto = new Sachkonto(); konto.setNummer("4930"); b.setSachkonto(konto); Lieferanten l = new Lieferanten(); l.setLieferantenname(lieferantName); b.setLieferant(l); return b;
    }
    private static LieferantDokument verknuepfung(Beleg b, LieferantDokument d) { d.setBeleg(b); return d; }
    private static Map<String, String> unzip(byte[] bytes) throws Exception { Map<String,String> result = new LinkedHashMap<>(); try (ZipInputStream zip = new ZipInputStream(new java.io.ByteArrayInputStream(bytes), StandardCharsets.UTF_8)) { java.util.zip.ZipEntry entry; while ((entry = zip.getNextEntry()) != null) result.put(entry.getName(), new String(zip.readAllBytes(), StandardCharsets.UTF_8)); } return result; }
}
