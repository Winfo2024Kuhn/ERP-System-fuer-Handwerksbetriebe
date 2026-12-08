package org.example.kalkulationsprogramm.service.bwa;

import org.example.kalkulationsprogramm.domain.BwaDokumentArt;
import org.example.kalkulationsprogramm.domain.BwaHerkunft;
import org.example.kalkulationsprogramm.domain.BwaKontenrahmen;
import org.example.kalkulationsprogramm.domain.BwaKostengruppe;
import org.example.kalkulationsprogramm.domain.BwaLeseQuelle;
import org.example.kalkulationsprogramm.domain.BwaLeseStatus;
import org.example.kalkulationsprogramm.domain.BwaPosition;
import org.example.kalkulationsprogramm.domain.BwaUpload;
import org.example.kalkulationsprogramm.service.bwa.SummenSaldenTextLeser.Ergebnis;
import org.example.kalkulationsprogramm.service.bwa.SummenSaldenTextLeser.Zeile;
import org.example.kalkulationsprogramm.service.ki.KiDienst;
import org.example.kalkulationsprogramm.service.ki.KiFunktion;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Lesereihenfolge LOKAL → KI (nur mit Zustimmung) → nicht gelesen; Handzeilen bleiben. */
class BwaLeseServiceTest {

    private static final byte[] PDF = "%PDF-1.7 erfunden".getBytes();
    private static final Clock UHR = Clock.fixed(Instant.parse("2026-10-12T08:00:00Z"), ZoneOffset.UTC);

    /** Erfundene Summen- und Saldenliste im SKR03 (Monat, kumuliert ohne Spaltenkopf). */
    private static final String SALDENLISTE = String.join("\n",
            "Muster Metallbau GmbH   Summen und Salden (pro Monat) September 2026   SKR 03",
            "  1800 Privatentnahmen allgemein   1.000,00   9.000,00",
            "  4100 Löhne und Gehälter   9.000,00   81.000,00",
            "  4360 Versicherungen   350,00   3.150,00",
            "  4510 Kfz-Steuern   20,00   180,00",
            "  8400 Erlöse 19 % USt   20.000,00   180.000,00");

    private KiDienst kiDienst;
    private BwaKiLeser kiLeser;
    private String pdfText;
    private BwaLeseService service;

    @BeforeEach
    void setUp() {
        kiDienst = mock(KiDienst.class);
        kiLeser = mock(BwaKiLeser.class);
        pdfText = SALDENLISTE;
        service = new BwaLeseService(kiDienst, kiLeser, UHR, pdf -> pdfText);
    }

    private static BwaUpload bwa() {
        BwaUpload bwa = new BwaUpload();
        bwa.setId(7L);
        bwa.setJahr(2026);
        bwa.setMonat(9);
        bwa.setHerkunft(BwaHerkunft.EMAIL);
        bwa.setOriginalDateiname("1_2026_Summen_und_Salden.pdf");
        return bwa;
    }

    private static BwaPosition position(BwaUpload bwa, String konto, BwaLeseQuelle quelle, boolean manuell) {
        BwaPosition p = new BwaPosition();
        p.setBwaUpload(bwa);
        p.setKontonummer(konto);
        p.setBezeichnung("Zeile " + konto);
        p.setBetragKumuliert(new BigDecimal("1.00"));
        p.setKostengruppe(BwaKostengruppe.SONSTIGES);
        p.setQuelle(quelle);
        p.setManuellGeaendert(manuell);
        bwa.getPositionen().add(p);
        return p;
    }

    @Test
    void liestLokalUndSpeichertNurLaufendeKosten() {
        BwaUpload bwa = bwa();

        BwaLeseService.Kopfdaten kopf = service.lies(bwa, PDF, true);

        assertThat(bwa.getPositionen()).extracting(BwaPosition::getKontonummer).containsExactly("4360", "4510");
        BwaPosition versicherung = bwa.getPositionen().getFirst();
        assertThat(versicherung.getKostengruppe()).isEqualTo(BwaKostengruppe.VERSICHERUNG_BEITRAG);
        assertThat(versicherung.getBetragMonat()).isEqualByComparingTo("350.00");
        assertThat(versicherung.getBetragKumuliert()).isEqualByComparingTo("3150.00");
        assertThat(versicherung.getQuelle()).isEqualTo(BwaLeseQuelle.LOKAL);
        assertThat(versicherung.isManuellGeaendert()).isFalse();
        assertThat(versicherung.getBwaUpload()).isSameAs(bwa);
        assertThat(bwa.getLeseStatus()).isEqualTo(BwaLeseStatus.GELESEN);
        assertThat(bwa.getLeseQuelle()).isEqualTo(BwaLeseQuelle.LOKAL);
        assertThat(bwa.getKontenrahmen()).isEqualTo(BwaKontenrahmen.SKR03);
        assertThat(bwa.getDokumentArt()).isEqualTo(BwaDokumentArt.SUMMEN_SALDEN);
        assertThat(bwa.getAnalyseDatum()).isEqualTo(LocalDateTime.of(2026, 10, 12, 8, 0));
        assertThat(kopf.jahr()).isEqualTo(2026);
        assertThat(kopf.monat()).isEqualTo(9);
        verify(kiLeser, never()).lies(any());
    }

    @Test
    void privatanteilKfzUndTelefonWirdAlsMinderungGespeichert() {
        pdfText = String.join("\n", SALDENLISTE,
                "  8921 Verwendung von Gegenst. (Fzg) 19% USt   1.031,02 H   3.093,06 H",
                "  8922 Verwendung von Gegenst. (Telefon) 19% USt   10,00 H   90,00 H");
        BwaUpload bwa = bwa();

        service.lies(bwa, PDF, true);

        BwaPosition kfz = bwa.getPositionen().stream().filter(p -> "8921".equals(p.getKontonummer())).findFirst()
                .orElseThrow();
        assertThat(kfz.getKostengruppe()).isEqualTo(BwaKostengruppe.FAHRZEUG);
        assertThat(kfz.getBetragMonat()).isEqualByComparingTo("-1031.02");
        assertThat(kfz.getBetragKumuliert()).isEqualByComparingTo("-3093.06");
        BwaPosition telefon = bwa.getPositionen().stream().filter(p -> "8922".equals(p.getKontonummer())).findFirst()
                .orElseThrow();
        assertThat(telefon.getKostengruppe()).isEqualTo(BwaKostengruppe.BUERO_TELEFON);
        assertThat(telefon.getBetragKumuliert()).isEqualByComparingTo("-90.00");
        // Übrige Erlöse bleiben draußen.
        assertThat(bwa.getPositionen()).extracting(BwaPosition::getKontonummer).doesNotContain("8400");
    }

    @Test
    void ohneLokaleZeilenUndOhneZustimmungKeineKi() {
        pdfText = "Summen und Salden\nnur ein Bild, kein Text";
        when(kiDienst.verfuegbar(KiFunktion.BWA_AUSLESEN)).thenReturn(false);
        BwaUpload bwa = bwa();

        service.lies(bwa, PDF, true);

        assertThat(bwa.getPositionen()).isEmpty();
        assertThat(bwa.getLeseStatus()).isEqualTo(BwaLeseStatus.NICHT_GELESEN);
        assertThat(bwa.getLeseQuelle()).isNull();
        verify(kiLeser, never()).lies(any());
    }

    @Test
    void ohneLokaleZeilenMitZustimmungLiestDieKiUndVerwirftLohnzeilen() {
        pdfText = "Summen und Salden\nnur ein Bild";
        when(kiDienst.verfuegbar(KiFunktion.BWA_AUSLESEN)).thenReturn(true);
        when(kiLeser.lies(PDF)).thenReturn(Optional.of(new Ergebnis(BwaDokumentArt.SUMMEN_SALDEN,
                BwaKontenrahmen.SKR04, 2026, 8, false, List.of(
                new Zeile("6020", "Gehälter", new BigDecimal("5000"), new BigDecimal("40000")),
                new Zeile("2100", "Privatentnahmen", null, new BigDecimal("100")),
                new Zeile("4400", "Erlöse", null, new BigDecimal("-90000")),
                new Zeile("5900", "Fremdleistungen", null, new BigDecimal("700")),
                new Zeile("6400", "Versicherungen", null, new BigDecimal("1200")),
                new Zeile("", "ohne Konto", null, new BigDecimal("50"))))));
        BwaUpload bwa = bwa();

        BwaLeseService.Kopfdaten kopf = service.lies(bwa, PDF, true);

        assertThat(bwa.getPositionen()).extracting(BwaPosition::getKontonummer).containsExactly("6400");
        assertThat(bwa.getPositionen().getFirst().getQuelle()).isEqualTo(BwaLeseQuelle.KI);
        assertThat(bwa.getLeseQuelle()).isEqualTo(BwaLeseQuelle.KI);
        assertThat(bwa.getLeseStatus()).isEqualTo(BwaLeseStatus.GELESEN);
        assertThat(bwa.getKontenrahmen()).isEqualTo(BwaKontenrahmen.SKR04);
        assertThat(kopf.monat()).isEqualTo(8);
    }

    @Test
    void ohneKiErlaubnisFragtDerNachlaufNieDieKi() {
        pdfText = "";
        BwaUpload bwa = bwa();

        service.lies(bwa, PDF, false);

        verify(kiDienst, never()).verfuegbar(any());
        verify(kiLeser, never()).lies(any());
        // Ohne Text entscheidet der Dateiname über die Art.
        assertThat(bwa.getDokumentArt()).isEqualTo(BwaDokumentArt.SUMMEN_SALDEN);
        assertThat(bwa.getLeseStatus()).isEqualTo(BwaLeseStatus.NICHT_GELESEN);
    }

    @Test
    void auswertungWirdNichtZeilenweiseGelesenUndNieAnDieKiGeschickt() {
        pdfText = "Muster Metallbau GmbH   Vorjahresvergleich Juni 2026\n  SKR 03  BWA-Nr. 1\n"
                + "  4360 Versicherungen   350,00   3.150,00";
        when(kiDienst.verfuegbar(KiFunktion.BWA_AUSLESEN)).thenReturn(true);
        BwaUpload bwa = bwa();
        bwa.setOriginalDateiname("1_2026_Vorjahresvergleich.pdf");

        service.lies(bwa, PDF, true);

        assertThat(bwa.getDokumentArt()).isEqualTo(BwaDokumentArt.AUSWERTUNG);
        assertThat(bwa.getPositionen()).isEmpty();
        assertThat(bwa.getLeseStatus()).isEqualTo(BwaLeseStatus.GELESEN);
        assertThat(bwa.getLeseQuelle()).isEqualTo(BwaLeseQuelle.LOKAL);
        verify(kiLeser, never()).lies(any());
    }

    @Test
    void auswertungSpeichertDasErgebnisVorSteuernSeitJahresbeginn() {
        pdfText = "Muster Metallbau GmbH   Vorjahresvergleich November 2026\n  SKR 03  BWA-Nr. 1\n"
                + "Ergebnis vor Steuern 19.991,30 8.480,63 11.510,67 135,73 91.463,19 92.533,90 -1.070,71 -1,16";
        BwaUpload bwa = bwa();
        bwa.setOriginalDateiname("11_2026_Vorjahresvergleich.pdf");

        service.lies(bwa, PDF, false);

        assertThat(bwa.getErgebnisVorSteuernKumuliert()).isEqualByComparingTo("91463.19");
        assertThat(bwa.getPositionen()).isEmpty();
        verify(kiLeser, never()).lies(any());
    }

    @Test
    void auswertungOhneLesbaresErgebnisBleibtLeer() {
        pdfText = "Muster Metallbau GmbH   Vorjahresvergleich November 2026\n"
                + "Ergebnis vor Steuern 19.991,30 91.463,19";
        BwaUpload bwa = bwa();
        bwa.setErgebnisVorSteuernKumuliert(new BigDecimal("1.00"));

        service.lies(bwa, PDF, false);

        assertThat(bwa.getDokumentArt()).isEqualTo(BwaDokumentArt.AUSWERTUNG);
        assertThat(bwa.getErgebnisVorSteuernKumuliert()).isNull();
    }

    @Test
    void summenUndSaldenlisteHatKeinErgebnis() {
        BwaUpload bwa = bwa();

        service.lies(bwa, PDF, false);

        assertThat(bwa.getDokumentArt()).isEqualTo(BwaDokumentArt.SUMMEN_SALDEN);
        assertThat(bwa.getErgebnisVorSteuernKumuliert()).isNull();
    }

    @Test
    void vonHandGesetzteArtBleibtBeimNeuLesen() {
        BwaUpload bwa = bwa();
        bwa.setDokumentArt(BwaDokumentArt.AUSWERTUNG);

        service.lies(bwa, PDF, true);

        assertThat(bwa.getDokumentArt()).isEqualTo(BwaDokumentArt.AUSWERTUNG);
        assertThat(bwa.getPositionen()).isEmpty();
    }

    @Test
    void neuLesenErsetztGeleseneZeilenUndLaesstHandzeilenStehen() {
        BwaUpload bwa = bwa();
        position(bwa, "4950", BwaLeseQuelle.LOKAL, false);              // gelesen, fällt weg
        BwaPosition hand = position(bwa, "", BwaLeseQuelle.HAND, true);   // von Hand angelegt
        BwaPosition geaendert = position(bwa, "4360", BwaLeseQuelle.LOKAL, true); // gelesen, dann geändert

        service.lies(bwa, PDF, true);

        assertThat(bwa.getPositionen()).contains(hand, geaendert);
        // 4360 kommt nicht doppelt: Die geänderte Zeile gewinnt.
        assertThat(bwa.getPositionen()).extracting(BwaPosition::getKontonummer)
                .containsExactlyInAnyOrder("", "4360", "4510");
        assertThat(geaendert.getBetragKumuliert()).isEqualByComparingTo("1.00");
    }

    @Test
    void handBwaOhneDateiBleibtHand() {
        BwaUpload bwa = bwa();
        bwa.setHerkunft(BwaHerkunft.HAND);
        pdfText = "";

        service.lies(bwa, null, true);

        assertThat(bwa.getLeseQuelle()).isEqualTo(BwaLeseQuelle.HAND);
        assertThat(bwa.getLeseStatus()).isEqualTo(BwaLeseStatus.NICHT_GELESEN);
        verify(kiLeser, never()).lies(any());
    }

    @Test
    void ohneBekanntenKontenrahmenWirdNichtsGespeichert() {
        pdfText = "Summen und Salden\n  4360 Versicherungen   350,00   3.150,00";
        when(kiDienst.verfuegbar(KiFunktion.BWA_AUSLESEN)).thenReturn(false);
        BwaUpload bwa = bwa();

        service.lies(bwa, PDF, true);

        assertThat(bwa.getPositionen()).isEmpty();
        assertThat(bwa.getKontenrahmen()).isEqualTo(BwaKontenrahmen.UNBEKANNT);
    }

    @Test
    void kiFehlerFuehrtZuNichtGelesen() {
        pdfText = "";
        when(kiDienst.verfuegbar(KiFunktion.BWA_AUSLESEN)).thenReturn(true);
        when(kiLeser.lies(PDF)).thenReturn(Optional.empty());
        BwaUpload bwa = bwa();

        service.lies(bwa, PDF, true);

        assertThat(bwa.getLeseStatus()).isEqualTo(BwaLeseStatus.NICHT_GELESEN);
        assertThat(bwa.getPositionen()).isEmpty();
    }

    @Test
    void ueberlangeBezeichnungWirdGekuerzt() {
        pdfText = "Summen und Salden SKR 03\n  4360 " + "V".repeat(300) + "   350,00   3.150,00";
        BwaUpload bwa = bwa();

        service.lies(bwa, PDF, true);

        assertThat(bwa.getPositionen().getFirst().getBezeichnung()).hasSize(200);
    }
}
