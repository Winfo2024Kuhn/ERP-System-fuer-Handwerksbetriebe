package org.example.kalkulationsprogramm.service.beleg;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.SachkontoRepository;
import org.example.kalkulationsprogramm.domain.Sachkonto;
import org.example.kalkulationsprogramm.domain.SachkontoTyp;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.mapper.BelegMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Belege & Kasse seitenweise auf H2: Ansichten (Eingang, Alle), Suche über alle bisher im Browser
 * durchsuchten Felder, Seitenschnitt, Obergrenze und Eingangs-Zähler. Das Umwandeln
 * ins DTO ist hier eine Attrappe (geprüft in {@code BelegMapperTest}); geprüft wird,
 * dass Eingangsrechnungen und Bezeichnungen der KI-Vorschläge der ganzen Seite in einem Rutsch übergeben werden.
 */
@DataJpaTest
@Import(BelegListe.class)
class BelegListeTest {

    @Autowired BelegListe liste;
    @Autowired BelegRepository belege;
    @Autowired LieferantenRepository lieferanten;
    @Autowired LieferantDokumentRepository lieferantDokumente;
    @Autowired SachkontoRepository sachkonten;
    @MockitoBean BelegMapper mapper;

    private Lieferanten stahl;
    private int minute;

    @BeforeEach
    void setUp() {
        when(mapper.toListenDto(any(Beleg.class), any(BelegListenZusatz.class))).thenAnswer(i -> {
            Beleg b = i.getArgument(0);
            BelegListenZusatz zusatz = i.getArgument(1);
            LieferantGeschaeftsdokument r = zusatz.eingangsrechnungen().get(b.getId());
            return BelegDto.Response.builder().id(b.getId()).belegNummer(b.getBelegNummer())
                    .status(b.getStatus().name())
                    .lieferantName(b.getLieferant() != null ? b.getLieferant().getLieferantenname() : null)
                    .eingangsrechnungId(r != null ? r.getId() : null)
                    .kiVorgeschlagenerSachkontoBezeichnung(b.getKiVorgeschlagenerSachkontoId() != null
                            ? zusatz.sachkonten().get(b.getKiVorgeschlagenerSachkontoId()) : null)
                    .build();
        });
        Lieferanten l = new Lieferanten();
        l.setLieferantenname("Stahl Mustermann KG");
        stahl = lieferanten.save(l);
    }

    private Beleg beleg(String nummer, BelegStatus status, BelegKategorie kategorie) {
        Beleg b = new Beleg();
        b.setBelegNummer(nummer);
        b.setStatus(status);
        b.setBelegKategorie(kategorie);
        b.setUploadDatum(LocalDateTime.of(2026, 11, 1, 8, 0).plusMinutes(minute++));
        return belege.save(b);
    }

    private List<String> nummern(Seite<BelegDto.Response> seite) {
        return seite.eintraege().stream().map(BelegDto.Response::getBelegNummer).toList();
    }

    @Test
    @DisplayName("Ansichten: eingang = NEU, alle = ohne VERWORFEN (auch Kassenbelege), Groß-/Kleinschreibung egal")
    void ansichten() {
        beleg("neu", BelegStatus.NEU, BelegKategorie.UNZUGEORDNET);
        beleg("geprueft", BelegStatus.VALIDIERT, BelegKategorie.BANK);
        beleg("verworfen", BelegStatus.VERWORFEN, BelegKategorie.UNZUGEORDNET);
        beleg("kasse-ein", BelegStatus.VALIDIERT, BelegKategorie.KASSE_EINNAHME);
        beleg("kasse-aus-neu", BelegStatus.NEU, BelegKategorie.KASSE_AUSGABE);
        beleg("kasse-verworfen", BelegStatus.VERWORFEN, BelegKategorie.KASSE_AUSGABE);

        assertThat(nummern(liste.seite("eingang", null, 0, 50))).containsExactly("kasse-aus-neu", "neu");
        assertThat(nummern(liste.seite("EINGANG", null, 0, 50))).containsExactly("kasse-aus-neu", "neu");
        assertThat(nummern(liste.seite("alle", null, 0, 50)))
                .containsExactly("kasse-aus-neu", "kasse-ein", "geprueft", "neu");
        assertThat(nummern(liste.seite(null, null, 0, 50))).hasSize(4);
        assertThat(nummern(liste.seite("  ", null, 0, 50))).hasSize(4);
        assertThat(liste.anzahlEingang()).isEqualTo(2);
    }

    private Beleg lieferschein(String nummer, Lieferanten lieferant) {
        Beleg b = beleg(nummer, BelegStatus.NEU, BelegKategorie.UNZUGEORDNET);
        b.setDokumentTyp(LieferantDokumentTyp.LIEFERSCHEIN);
        b.setLieferant(lieferant);
        return belege.save(b);
    }

    private void dokument(Beleg beleg, LieferantDokumentTyp typ, String nummer, LocalDate datum) {
        LieferantDokument d = new LieferantDokument();
        d.setLieferant(stahl);
        d.setTyp(typ);
        d.setUploadDatum(LocalDateTime.of(2026, 11, 1, 9, 0));
        d.setBeleg(beleg);
        LieferantGeschaeftsdokument g = new LieferantGeschaeftsdokument();
        g.setDokument(d);
        g.setDokumentNummer(nummer);
        g.setDokumentDatum(datum);
        d.setGeschaeftsdaten(g);
        lieferantDokumente.save(d);
    }

    @Test
    @DisplayName("Abgelegter Lieferschein mit Nummer: nicht im Eingang und Zähler, aber unter „Alle“ und nicht im Weg beim Abschluss")
    void abgelegterLieferscheinNichtImEingang() {
        LocalDate datum = LocalDate.of(2026, 10, 5);
        Beleg abgelegt = lieferschein("LS-1", stahl);
        abgelegt.setBelegDatum(datum);
        dokument(abgelegt, LieferantDokumentTyp.LIEFERSCHEIN, "LS-1", datum);
        Beleg doppel = lieferschein("LS-2", stahl);
        doppel.setBelegDatum(datum);
        dokument(null, LieferantDokumentTyp.LIEFERSCHEIN, "ls-2", datum);
        Beleg ohneDatum = lieferschein("LS-3", stahl);
        dokument(ohneDatum, LieferantDokumentTyp.LIEFERSCHEIN, "LS-3", null);

        assertThat(nummern(liste.seite("eingang", null, 0, 50))).isEmpty();
        assertThat(liste.seite("eingang", null, 0, 50).gesamt()).isZero();
        assertThat(liste.anzahlEingang()).isZero();
        assertThat(nummern(liste.seite("alle", null, 0, 50))).containsExactly("LS-3", "LS-2", "LS-1");
        assertThat(belege.countUngeprueftImZeitraum(datum, datum)).isZero();
        assertThat(belege.countOhneBelegdatum()).isZero();
    }

    @Test
    @DisplayName("Unklares bleibt im Eingang: ohne Nummer, ohne Ablage, bar bezahlt oder andere Art")
    void unklaresBleibtImEingang() {
        LocalDate datum = LocalDate.of(2026, 10, 5);
        for (String nummer : new String[] {null, "  "}) {
            dokument(lieferschein(nummer, stahl), LieferantDokumentTyp.LIEFERSCHEIN, null, datum);
        }
        lieferschein("LS-ohne-Lieferant", null);
        lieferschein("LS-nicht-abgelegt", stahl);
        Beleg bar = lieferschein("LS-bar", stahl);
        bar.setBelegKategorie(BelegKategorie.KASSE_AUSGABE);
        dokument(bar, LieferantDokumentTyp.LIEFERSCHEIN, "LS-bar", datum);
        Beleg rechnung = beleg("RE-1", BelegStatus.NEU, BelegKategorie.UNZUGEORDNET);
        rechnung.setDokumentTyp(LieferantDokumentTyp.RECHNUNG);
        rechnung.setLieferant(stahl);
        dokument(rechnung, LieferantDokumentTyp.RECHNUNG, "RE-1", datum);
        beleg("ohne-Art", BelegStatus.NEU, BelegKategorie.UNZUGEORDNET);

        assertThat(liste.seite("eingang", null, 0, 50).gesamt()).isEqualTo(7);
        assertThat(liste.anzahlEingang()).isEqualTo(7);
        assertThat(belege.countOhneBelegdatum()).isEqualTo(7);
    }

    @Test
    @DisplayName("Unbekannte Ansicht (auch das frühere „kasse“) → verständliche Meldung")
    void unbekannteAnsicht() {
        for (String ansicht : new String[] {"kasse", "'; DROP TABLE beleg; --", "<script>alert(1)</script>"}) {
            assertThatThrownBy(() -> liste.seite(ansicht, null, 0, 50))
                    .isInstanceOf(UngueltigeEingabeException.class)
                    .hasMessage("Unbekannte Ansicht. Erlaubt sind eingang und alle.");
        }
    }

    @Test
    @DisplayName("Suche: Belegnummer, Beschreibung, Lieferant, KI-Lieferant, Dateiname – ohne Groß-/Kleinschreibung")
    void sucheFelder() {
        Beleg nummer = beleg("RE-4711", BelegStatus.NEU, BelegKategorie.UNZUGEORDNET);
        Beleg beschreibung = beleg("b", BelegStatus.NEU, BelegKategorie.UNZUGEORDNET);
        beschreibung.setBeschreibung("Schweißdraht für Max Mustermann");
        Beleg lieferant = beleg("c", BelegStatus.NEU, BelegKategorie.UNZUGEORDNET);
        lieferant.setLieferant(stahl);
        Beleg ki = beleg("d", BelegStatus.NEU, BelegKategorie.UNZUGEORDNET);
        ki.setKiVorgeschlagenerLieferant("Würth Musterfiliale");
        Beleg datei = beleg("e", BelegStatus.NEU, BelegKategorie.UNZUGEORDNET);
        datei.setOriginalDateiname("Tankquittung_November.pdf");
        belege.saveAll(List.of(beschreibung, lieferant, ki, datei));
        beleg("anderes", BelegStatus.NEU, BelegKategorie.UNZUGEORDNET);

        assertThat(nummern(liste.seite("alle", "re-47", 0, 50))).containsExactly("RE-4711");
        assertThat(nummern(liste.seite("alle", "schweißdraht", 0, 50))).containsExactly("b");
        assertThat(nummern(liste.seite("alle", "  stahl mustermann  ", 0, 50))).containsExactly("c");
        assertThat(nummern(liste.seite("alle", "würth", 0, 50))).containsExactly("d");
        assertThat(nummern(liste.seite("alle", "tankquittung", 0, 50))).containsExactly("e");
        assertThat(liste.seite("alle", "", 0, 50).gesamt()).isEqualTo(6);
        assertThat(liste.seite("alle", "   ", 0, 50).gesamt()).isEqualTo(6);
        assertThat(nummer.getId()).isNotNull();
    }

    @Test
    @DisplayName("Suche: %, _ und SQL/HTML werden wörtlich gesucht")
    void sucheSonderzeichen() {
        beleg("50% Rabatt", BelegStatus.NEU, BelegKategorie.UNZUGEORDNET);
        beleg("A_B", BelegStatus.NEU, BelegKategorie.UNZUGEORDNET);
        beleg("AXB", BelegStatus.NEU, BelegKategorie.UNZUGEORDNET);
        beleg("<script>alert(1)</script>", BelegStatus.NEU, BelegKategorie.UNZUGEORDNET);

        assertThat(nummern(liste.seite("alle", "%", 0, 50))).containsExactly("50% Rabatt");
        assertThat(nummern(liste.seite("alle", "_", 0, 50))).containsExactly("A_B");
        assertThat(nummern(liste.seite("alle", "a_b", 0, 50))).containsExactly("A_B");
        assertThat(nummern(liste.seite("alle", "<script>", 0, 50))).containsExactly("<script>alert(1)</script>");
        assertThat(liste.seite("alle", "'; DROP TABLE beleg; --", 0, 50).gesamt()).isZero();
        assertThat(belege.count()).isEqualTo(4);
    }

    @Test
    @DisplayName("Suchbegriff über 100 Zeichen → verständliche Meldung, genau 100 geht")
    void sucheZuLang() {
        assertThatThrownBy(() -> liste.seite("alle", "x".repeat(101), 0, 50))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Der Suchbegriff ist zu lang (höchstens 100 Zeichen).");
        assertThat(liste.seite("alle", "x".repeat(100), 0, 50).gesamt()).isZero();
        assertThat(liste.seite("alle", " ".repeat(150), 0, 50).gesamt()).isZero();
    }

    @Test
    @DisplayName("Seitenweise: neueste zuerst, zweite Seite andere Einträge, gesamt stimmt, Obergrenze 100")
    void seitenweise() {
        for (int i = 0; i < 5; i++) {
            beleg("B" + i, BelegStatus.NEU, BelegKategorie.UNZUGEORDNET);
        }
        Seite<BelegDto.Response> erste = liste.seite("alle", null, 0, 2);
        Seite<BelegDto.Response> zweite = liste.seite("alle", null, 1, 2);
        Seite<BelegDto.Response> dritte = liste.seite("alle", null, 2, 2);

        assertThat(nummern(erste)).containsExactly("B4", "B3");
        assertThat(nummern(zweite)).containsExactly("B2", "B1");
        assertThat(nummern(dritte)).containsExactly("B0");
        assertThat(erste.gesamt()).isEqualTo(5);
        assertThat(zweite.seite()).isEqualTo(1);
        assertThat(erste.seitenGroesse()).isEqualTo(2);

        Seite<BelegDto.Response> begrenzt = liste.seite("alle", null, -1, 100_000);
        assertThat(begrenzt.seite()).isZero();
        assertThat(begrenzt.seitenGroesse()).isEqualTo(100);
        assertThat(begrenzt.eintraege()).hasSize(5);
        assertThat(liste.seite("alle", null, Integer.MAX_VALUE, 100).eintraege()).isEmpty();
    }

    @Test
    @DisplayName("Gleiche Hochladezeit: stabile Reihenfolge nach ID")
    void gleicheZeitStabil() {
        Beleg a = beleg("A", BelegStatus.NEU, BelegKategorie.UNZUGEORDNET);
        Beleg b = beleg("B", BelegStatus.NEU, BelegKategorie.UNZUGEORDNET);
        b.setUploadDatum(a.getUploadDatum());
        belege.save(b);
        assertThat(nummern(liste.seite("alle", null, 0, 1))).containsExactly("B");
        assertThat(nummern(liste.seite("alle", null, 1, 1))).containsExactly("A");
    }

    @Test
    @DisplayName("Eingangsrechnungen der Seite kommen gesammelt an die Umwandlung")
    void eingangsrechnungenGesammelt() {
        Beleg rechnung = beleg("R1", BelegStatus.VALIDIERT, BelegKategorie.BANK);
        LieferantDokument d = new LieferantDokument();
        d.setLieferant(stahl);
        d.setTyp(LieferantDokumentTyp.RECHNUNG);
        d.setUploadDatum(LocalDateTime.of(2026, 11, 1, 9, 0));
        d.setBeleg(rechnung);
        LieferantGeschaeftsdokument g = new LieferantGeschaeftsdokument();
        g.setDokument(d);
        g.setDokumentNummer("RE-1");
        d.setGeschaeftsdaten(g);
        lieferantDokumente.save(d);

        BelegDto.Response r = liste.seite("alle", null, 0, 50).eintraege().getFirst();
        assertThat(r.getEingangsrechnungId()).isNotNull();
    }

    @Test
    @DisplayName("Bezeichnungen der KI-Vorschläge fürs Sachkonto kommen gesammelt an die Umwandlung")
    void kiVorschlaegeGesammelt() {
        Sachkonto s = new Sachkonto();
        s.setBezeichnung("Material Mustermann");
        s.setKontoTyp(SachkontoTyp.AUFWAND);
        s = sachkonten.save(s);
        Beleg mitVorschlag = beleg("K1", BelegStatus.NEU, BelegKategorie.UNZUGEORDNET);
        mitVorschlag.setKiVorgeschlagenerSachkontoId(s.getId());
        Beleg geloescht = beleg("K2", BelegStatus.NEU, BelegKategorie.UNZUGEORDNET);
        geloescht.setKiVorgeschlagenerSachkontoId(999_999L);
        belege.saveAll(List.of(mitVorschlag, geloescht));

        List<BelegDto.Response> zeilen = liste.seite("alle", null, 0, 50).eintraege();

        assertThat(zeilen).extracting(BelegDto.Response::getBelegNummer).containsExactly("K2", "K1");
        assertThat(zeilen.get(1).getKiVorgeschlagenerSachkontoBezeichnung()).isEqualTo("Material Mustermann");
        assertThat(zeilen.get(0).getKiVorgeschlagenerSachkontoBezeichnung()).isNull();
    }
}
