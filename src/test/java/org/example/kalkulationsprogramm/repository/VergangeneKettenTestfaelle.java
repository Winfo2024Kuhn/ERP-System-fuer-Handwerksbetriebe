package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailAttachment;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.KostenstellenTyp;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentPosition;
import org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentRef;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentenKette;
import org.example.kalkulationsprogramm.dto.Bestellung.KettenAbschluss;
import org.example.kalkulationsprogramm.dto.Bestellung.Verbindung;
import org.example.kalkulationsprogramm.service.BestellungsUebersichtService;
import org.example.kalkulationsprogramm.service.KettenVorschlagService;
import org.example.kalkulationsprogramm.service.RechnungsVorschlagService;
import org.example.kalkulationsprogramm.service.bestelluebersicht.BestellungsKettenSuche;
import org.example.kalkulationsprogramm.service.bestelluebersicht.KettenBau;
import org.example.kalkulationsprogramm.service.bestelluebersicht.KettenBereich;
import org.example.kalkulationsprogramm.service.bestelluebersicht.PositionenZaehler;
import org.example.kalkulationsprogramm.service.bestelluebersicht.VergangeneBestellungenService;
import org.example.kalkulationsprogramm.service.bestelluebersicht.VergangeneBestellungenService.Filter;
import org.example.kalkulationsprogramm.util.SeitenAnfrage;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;

/**
 * Der Reiter „Vergangene“ ({@link VergangeneKettenRepositoryErweiterung}, {@link VergangeneBestellungenService}) gegen
 * eine echte Datenbank – dieselben Fälle auf H2 und PostgreSQL.
 *
 * <p>Die Einordnung gibt es zweimal: in Java ({@link KettenBereich}, für die offenen Bestellungen) und in SQL.
 * {@link #beideWegeOrdnenGleichEin()} schickt gewürfelte Ketten durch beide und prüft, dass jede in genau einem Bereich
 * landet. Alle Namen und Nummern sind erfunden.</p>
 */
@Transactional
@Import({ BestellungsUebersichtService.class, VergangeneBestellungenService.class, PositionenZaehler.class })
abstract class VergangeneKettenTestfaelle {

    private static final Set<LieferantDokumentTyp> ALLE = EnumSet.allOf(LieferantDokumentTyp.class);
    private static final LieferantDokumentTyp ANGEBOT = LieferantDokumentTyp.ANGEBOT;
    private static final LieferantDokumentTyp AB = LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG;
    private static final LieferantDokumentTyp LIEFERSCHEIN = LieferantDokumentTyp.LIEFERSCHEIN;
    private static final LieferantDokumentTyp RECHNUNG = LieferantDokumentTyp.RECHNUNG;

    @Autowired EntityManager em;
    @Autowired LieferantDokumentRepository dokumentRepository;
    @Autowired BestellungsUebersichtService uebersicht;
    @Autowired VergangeneBestellungenService vergangene;
    @MockitoBean RechnungsVorschlagService rechnungsVorschlagService;
    @MockitoBean KettenVorschlagService kettenVorschlagService;

    private Lieferanten stahl;
    private Lieferanten erika;
    private Kostenstelle kostenstelle;

    @BeforeEach
    void grunddaten() {
        stahl = lieferant("Muster Stahl GmbH");
        erika = lieferant("Erika Müster KG");
        kostenstelle = new Kostenstelle();
        kostenstelle.setBezeichnung("Werkstatt " + UUID.randomUUID());
        kostenstelle.setTyp(KostenstellenTyp.values()[0]);
        em.persist(kostenstelle);
    }

    // ---------- Einordnung ----------

    @Test
    @DisplayName("Eine Rechnung mit Projekt/Kostenstelle ist zugeordnet, eine fürs Lager auch")
    void zugeordneteUndLagerrechnung() {
        LieferantDokument mitKostenstelle = dokument(RECHNUNG, "RE-1", LocalDate.of(2026, 3, 1));
        zuordnen(mitKostenstelle);
        LieferantDokument lager = dokument(RECHNUNG, "RE-2", LocalDate.of(2026, 3, 2));
        lager.getGeschaeftsdaten().setLagerbestellung(true);
        fertig();

        assertThat(alle(Filter.OHNE)).extracting(DokumentenKette::id)
                .containsExactly(id(lager), id(mitKostenstelle));
        assertThat(alle(Filter.OHNE)).allSatisfy(k -> assertThat(k.abschluesse())
                .containsExactly(KettenAbschluss.ZUGEORDNET));
        DokumentRef ref = alle(Filter.OHNE).get(1).dokumente().getFirst();
        assertThat(ref.zugeordnet).isTrue();
        assertThat(ref.lagerbestellung).isFalse();
        assertThat(alle(Filter.OHNE).get(0).dokumente().getFirst().lagerbestellung).isTrue();
    }

    @Test
    @DisplayName("Erst wenn alle Teilrechnungen zugeordnet sind, ist die Kette vergangen")
    void teilrechnungen() {
        LieferantDokument ls = dokument(LIEFERSCHEIN, "LS-1", LocalDate.of(2026, 3, 1));
        LieferantDokument erste = dokument(RECHNUNG, "RE-1", LocalDate.of(2026, 3, 5), ls);
        LieferantDokument zweite = dokument(RECHNUNG, "RE-2", LocalDate.of(2026, 3, 6), ls);
        zuordnen(erste);
        fertig();
        assertThat(alle(Filter.OHNE)).isEmpty();

        zuordnen(em.find(LieferantDokument.class, zweite.getId()));
        fertig();

        assertThat(alle(Filter.OHNE)).singleElement().satisfies(k -> {
            assertThat(k.abschluesse()).containsExactly(KettenAbschluss.ZUGEORDNET);
            assertThat(k.dokumente()).extracting(d -> d.id)
                    .containsExactly(ls.getId(), erste.getId(), zweite.getId());
        });
    }

    @Test
    @DisplayName("Eine abgelegte Rechnung macht die Kette vergangen, obwohl der Lieferschein noch sichtbar ist")
    void abgelegteRechnung() {
        LieferantDokument ls = dokument(LIEFERSCHEIN, "LS-1", LocalDate.of(2026, 3, 1));
        LieferantDokument rechnung = dokument(RECHNUNG, "RE-1", LocalDate.of(2026, 3, 5), ls);
        rechnung.setAusgeblendet(true);
        fertig();

        assertThat(alle(Filter.OHNE)).singleElement().satisfies(k -> {
            assertThat(k.id()).isEqualTo(id(ls));
            assertThat(k.lieferantId()).isEqualTo(stahl.getId());
            assertThat(k.lieferantName()).isEqualTo(stahl.getLieferantenname());
            assertThat(k.abschluesse()).containsExactly(KettenAbschluss.ABGELEGT);
            assertThat(k.dokumente()).extracting(d -> d.id).containsExactly(ls.getId(), rechnung.getId());
            assertThat(k.dokumente()).extracting(d -> d.ausgeblendet).containsExactly(false, true);
            assertThat(k.verbindungen()).containsExactly(new Verbindung(rechnung.getId(), ls.getId()));
            assertThat(k.rechnungsVorschlag()).isNull();
        });
        assertThat(uebersicht.ladeUebersicht(ALLE).laufendeBestellungen()).isEmpty();
    }

    @Test
    @DisplayName("Eine offene Rechnung geht vor: Die Kette ist nicht vergangen, auch wenn eine andere abgelegt ist")
    void offeneRechnungGehtVor() {
        LieferantDokument ab = dokument(AB, "AB-1", LocalDate.of(2026, 3, 1));
        dokument(RECHNUNG, "RE-1", LocalDate.of(2026, 3, 5), ab).setAusgeblendet(true);
        dokument(RECHNUNG, "RE-2", LocalDate.of(2026, 3, 6), ab);
        fertig();

        assertThat(alle(Filter.OHNE)).isEmpty();
        assertThat(uebersicht.ladeUebersicht(ALLE).abgeschlossen()).hasSize(1);
    }

    @Test
    @DisplayName("Ohne Rechnung zählt nur, wenn alles abgelegt ist; offene Angebote und Lieferungen fehlen")
    void allesAbgelegtOhneRechnung() {
        LieferantDokument angebot = dokument(ANGEBOT, "AN-1", LocalDate.of(2026, 3, 1));
        angebot.setAusgeblendet(true);
        LieferantDokument halb = dokument(AB, "AB-1", LocalDate.of(2026, 3, 2));
        halb.setAusgeblendet(true);
        dokument(LIEFERSCHEIN, "LS-1", LocalDate.of(2026, 3, 3), halb);
        dokument(ANGEBOT, "AN-2", LocalDate.of(2026, 3, 4));
        dokument(LieferantDokumentTyp.SONSTIG, "S-1", LocalDate.of(2026, 3, 5));
        fertig();

        assertThat(alle(Filter.OHNE)).extracting(DokumentenKette::id).containsExactly(id(angebot));
    }

    @Test
    @DisplayName("Bezahlt gilt erst, wenn alle Rechnungen bezahlt sind, und kann mit „zugeordnet“ zusammen gelten")
    void bezahlt() {
        LieferantDokument beides = dokument(RECHNUNG, "RE-1", LocalDate.of(2026, 3, 9));
        beides.getGeschaeftsdaten().setBezahlt(true);
        zuordnen(beides);
        LieferantDokument nurBezahlt = dokument(RECHNUNG, "RE-2", LocalDate.of(2026, 3, 8));
        nurBezahlt.getGeschaeftsdaten().setBezahlt(true);
        nurBezahlt.setAusgeblendet(true);
        LieferantDokument teil = dokument(RECHNUNG, "RE-3", LocalDate.of(2026, 3, 7));
        teil.getGeschaeftsdaten().setBezahlt(true);
        zuordnen(teil);
        zuordnen(dokument(RECHNUNG, "RE-4", LocalDate.of(2026, 3, 6), teil));
        LieferantDokument bezahltAberOffen = dokument(RECHNUNG, "RE-5", LocalDate.of(2026, 3, 5));
        bezahltAberOffen.getGeschaeftsdaten().setBezahlt(true);
        fertig();

        List<DokumentenKette> ketten = alle(Filter.OHNE);
        assertThat(ketten).extracting(DokumentenKette::abschluesse).containsExactly(
                List.of(KettenAbschluss.BEZAHLT, KettenAbschluss.ZUGEORDNET), List.of(KettenAbschluss.BEZAHLT),
                List.of(KettenAbschluss.ZUGEORDNET));
        assertThat(ketten.get(2).dokumente()).extracting(d -> d.bezahlt).containsExactly(false, true);
        assertThat(alle(nur(KettenAbschluss.BEZAHLT))).extracting(DokumentenKette::id)
                .containsExactly(id(beides), id(nurBezahlt));
        assertThat(alle(nur(KettenAbschluss.ZUGEORDNET))).extracting(DokumentenKette::id)
                .containsExactly(id(beides), id(teil));
        assertThat(alle(nur(KettenAbschluss.ABGELEGT))).isEmpty();
    }

    @Test
    @DisplayName("Zurückholen (ausgeblendet = false) nimmt die Kette aus „Vergangene“ und ordnet sie neu ein")
    void zurueckholen() {
        LieferantDokument angebot = dokument(ANGEBOT, "AN-1", LocalDate.of(2026, 3, 1));
        angebot.setAusgeblendet(true);
        fertig();
        assertThat(alle(Filter.OHNE)).hasSize(1);
        assertThat(uebersicht.ladeUebersicht(ALLE).offeneAnfragen()).isEmpty();

        em.find(LieferantDokument.class, angebot.getId()).setAusgeblendet(false);
        fertig();

        assertThat(alle(Filter.OHNE)).isEmpty();
        assertThat(uebersicht.ladeUebersicht(ALLE).offeneAnfragen()).extracting(DokumentenKette::id)
                .containsExactly(id(angebot));
    }

    // ---------- Ketten und Sichtbarkeit ----------

    @Test
    @DisplayName("Kreise, doppelte Kanten und Selbstverweise enden und ergeben eine Kette")
    void kreiseEnden() {
        LieferantDokument a = dokument(LIEFERSCHEIN, "LS-1", LocalDate.of(2026, 3, 1));
        LieferantDokument b = dokument(LIEFERSCHEIN, "LS-2", LocalDate.of(2026, 3, 2), a);
        LieferantDokument c = dokument(RECHNUNG, "RE-1", LocalDate.of(2026, 3, 3), b, a);
        a.getVerknuepfteDokumente().addAll(List.of(a, b, c));
        c.setAusgeblendet(true);
        fertig();

        assertThat(alle(Filter.OHNE)).singleElement().satisfies(k -> {
            assertThat(k.dokumente()).hasSize(3);
            assertThat(k.verbindungen()).hasSize(3);
        });
    }

    @Test
    @DisplayName("Verbindungen laufen auch über nicht sichtbare Dokumente; ID, Lieferant und Einordnung nur über sichtbare")
    void nichtSichtbareArten() {
        LieferantDokument ab = dokument(AB, "AB-1", LocalDate.of(2026, 9, 1));
        LieferantDokument ls1 = dokument(LIEFERSCHEIN, "LS-1", LocalDate.of(2026, 3, 1), ab);
        LieferantDokument ls2 = dokument(LIEFERSCHEIN, "LS-2", LocalDate.of(2026, 3, 2), ab);
        ls1.setLieferant(erika);
        ls1.setAusgeblendet(true);
        ls2.setAusgeblendet(true);
        LieferantDokument geheim = dokument(RECHNUNG, "RE-GEHEIM", LocalDate.of(2026, 9, 2), ls1);
        fertig();

        assertThat(seite(ALLE, Filter.OHNE, 0, 25).eintraege()).isEmpty();
        Set<LieferantDokumentTyp> nurLieferscheine = EnumSet.of(LIEFERSCHEIN);
        assertThat(seite(nurLieferscheine, Filter.OHNE, 0, 25).eintraege()).singleElement().satisfies(k -> {
            assertThat(k.id()).isEqualTo(id(ls1));
            assertThat(k.lieferantId()).isEqualTo(erika.getId());
            assertThat(k.dokumente()).extracting(d -> d.id).containsExactly(ls1.getId(), ls2.getId());
            assertThat(k.verbindungen()).isEmpty();
        });
        // Das neueste Datum und die Suche dürfen das unsichtbare Dokument nicht verraten
        assertThat(seite(nurLieferscheine, zeitraum(LocalDate.of(2026, 4, 1), null), 0, 25).eintraege()).isEmpty();
        assertThat(seite(nurLieferscheine, suche("geheim"), 0, 25).eintraege()).isEmpty();
        assertThat(geheim.getId()).isNotNull();
        assertThat(seite(EnumSet.noneOf(LieferantDokumentTyp.class), Filter.OHNE, 0, 25).gesamt()).isZero();
    }

    // ---------- Seiten, Sortierung, Filter ----------

    @Test
    @DisplayName("25 je Seite, neueste zuerst, bei gleichem Datum die höhere ID; gesamt zählt alle Treffer")
    void seiten() {
        List<LieferantDokument> angelegt = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            LieferantDokument r = dokument(RECHNUNG, "RE-" + i, LocalDate.of(2026, 3, 1).plusDays(i / 2));
            zuordnen(r);
            angelegt.add(r);
        }
        fertig();
        List<String> erwartet = angelegt.reversed().stream().map(VergangeneKettenTestfaelle::id).toList();

        Seite<DokumentenKette> erste = seite(ALLE, Filter.OHNE, 0, 25);
        Seite<DokumentenKette> zweite = seite(ALLE, Filter.OHNE, 1, 25);

        assertThat(erste.eintraege()).extracting(DokumentenKette::id).isEqualTo(erwartet.subList(0, 25));
        assertThat(zweite.eintraege()).extracting(DokumentenKette::id).isEqualTo(erwartet.subList(25, 30));
        assertThat(List.of(erste.gesamt(), zweite.gesamt())).containsOnly(30L);
        assertThat(erste.seite()).isZero();
        assertThat(zweite.seite()).isEqualTo(1);
        assertThat(erste.seitenGroesse()).isEqualTo(25);
        Seite<DokumentenKette> dahinter = seite(ALLE, Filter.OHNE, 7, 25);
        assertThat(dahinter.eintraege()).isEmpty();
        assertThat(dahinter.gesamt()).isEqualTo(30);
    }

    @Test
    @DisplayName("Der Zeitraum gilt einschließlich und für das neueste Datum der Kette; ohne Belegdatum zählt der Eingang")
    void zeitraum() {
        LieferantDokument ls = dokument(LIEFERSCHEIN, "LS-1", LocalDate.of(2026, 9, 30));
        zuordnen(dokument(RECHNUNG, "RE-1", LocalDate.of(2026, 10, 1), ls));
        LieferantDokument letzterTag = dokument(RECHNUNG, "RE-2", LocalDate.of(2026, 12, 31));
        zuordnen(letzterTag);
        LieferantDokument danach = dokument(RECHNUNG, "RE-3", LocalDate.of(2027, 1, 1));
        zuordnen(danach);
        LieferantDokument ohneBelegdatum = dokument(RECHNUNG, null, null);
        ohneBelegdatum.setUploadDatum(LocalDateTime.of(2026, 11, 15, 23, 59));
        zuordnen(ohneBelegdatum);
        fertig();

        assertThat(alle(zeitraum(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 12, 31))))
                .extracting(DokumentenKette::id).containsExactly(id(letzterTag), id(ohneBelegdatum), id(ls));
        assertThat(alle(zeitraum(null, LocalDate.of(2026, 9, 30)))).isEmpty();
        assertThat(alle(zeitraum(LocalDate.of(2027, 1, 1), null))).extracting(DokumentenKette::id)
                .containsExactly(id(danach));
    }

    @Test
    @DisplayName("Alle Filter gelten zusammen: Lieferant, Zeitraum, Abschluss und Suche")
    void filterZusammen() {
        LieferantDokument treffer = dokument(RECHNUNG, "RE-4711", LocalDate.of(2026, 11, 5));
        LieferantDokument andererLieferant = dokument(RECHNUNG, "RE-4711", LocalDate.of(2026, 11, 5));
        andererLieferant.setLieferant(erika);
        LieferantDokument zuAlt = dokument(RECHNUNG, "RE-4711", LocalDate.of(2026, 9, 5));
        LieferantDokument andereNummer = dokument(RECHNUNG, "RE-99", LocalDate.of(2026, 11, 5));
        LieferantDokument unbezahlt = dokument(RECHNUNG, "RE-4711", LocalDate.of(2026, 11, 5));
        for (LieferantDokument d : List.of(treffer, andererLieferant, zuAlt, andereNummer, unbezahlt)) {
            zuordnen(d);
            d.getGeschaeftsdaten().setBezahlt(d != unbezahlt);
        }
        fertig();

        Filter filter = new Filter("4711 stahl", LocalDate.of(2026, 10, 1), LocalDate.of(2026, 12, 31), stahl.getId(),
                KettenAbschluss.BEZAHLT);

        assertThat(alle(filter)).extracting(DokumentenKette::id).containsExactly(id(treffer));
        assertThat(seite(ALLE, filter, 0, 25).gesamt()).isEqualTo(1);
        assertThat(alle(new Filter(null, null, null, Long.MAX_VALUE, null))).isEmpty();
    }

    // ---------- Suche ----------

    @Test
    @DisplayName("Die Suche findet Lieferant, Art, Nummer, Dateiname, Betrag und Datum – verteilt über die ganze Kette")
    void sucheFelder() {
        LieferantDokument ls = dokument(LIEFERSCHEIN, "LS-81551", LocalDate.of(2026, 3, 1));
        LieferantDokument rechnung = dokument(RECHNUNG, "RE-7", LocalDate.of(2026, 3, 5), ls);
        rechnung.setOriginalDateiname("Träger_100%.pdf");
        rechnung.getGeschaeftsdaten().setBetragBrutto(new BigDecimal("1234.50"));
        zuordnen(rechnung);
        fertig();

        for (String treffer : List.of("muster stahl", "LIEFERSCHEIN", "81551 re-7", "träger", "TRÄGER", "1.234,50",
                "1234,50 €", "05.03.2026", "01.03. rechnung", "100%", "r_100", "€€", "  ", "re\u0000-7")) {
            assertThat(alle(suche(treffer))).as(treffer).hasSize(1);
        }
        for (String daneben : List.of("angebot", "1,234.50", "06.03.2026", "81551 gibtsnicht", "l%s", "re_7", "100\\%",
                "' OR '1'='1", "'; DROP TABLE lieferant_dokument; --", "<script>alert(1)</script>")) {
            assertThat(alle(suche(daneben))).as(daneben).isEmpty();
        }
    }

    @Test
    @DisplayName("Hängt eine Mail am Dokument, zählt der Name des Anhangs, nicht der eigene")
    void sucheAnhangname() {
        LieferantDokument rechnung = dokument(RECHNUNG, "RE-1", LocalDate.of(2026, 3, 5));
        rechnung.setOriginalDateiname("alt.pdf");
        rechnung.setAttachment(anhang("Mailanhang.pdf"));
        zuordnen(rechnung);
        fertig();

        assertThat(alle(suche("mailanhang"))).singleElement().satisfies(k -> {
            DokumentRef ref = k.dokumente().getFirst();
            assertThat(ref.dateiname).isEqualTo("Mailanhang.pdf");
            assertThat(ref.pdfUrl).startsWith("/api/emails/").contains("/attachments/");
        });
        assertThat(alle(suche("alt.pdf"))).isEmpty();
    }

    // ---------- Artikelzahl und Ladeaufwand ----------

    @Test
    @DisplayName("Jeder Beleg nennt seine Artikelzahl, ohne Positionen 0 – in beiden Endpunkten")
    void positionenAnzahl() {
        LieferantDokument ls = dokument(LIEFERSCHEIN, "LS-1", LocalDate.of(2026, 3, 1));
        LieferantDokument rechnung = dokument(RECHNUNG, "RE-1", LocalDate.of(2026, 3, 5), ls);
        positionen(rechnung, 4);
        zuordnen(rechnung);
        LieferantDokument laufend = dokument(LIEFERSCHEIN, "LS-2", LocalDate.of(2026, 3, 6));
        positionen(laufend, 2);
        fertig();

        assertThat(alle(Filter.OHNE)).singleElement().satisfies(k -> assertThat(k.dokumente())
                .extracting(d -> d.positionenAnzahl).containsExactly(0, 4));
        assertThat(uebersicht.ladeUebersicht(ALLE).laufendeBestellungen()).singleElement()
                .satisfies(k -> assertThat(k.dokumente()).extracting(d -> d.positionenAnzahl).containsExactly(2));
    }

    @Test
    @DisplayName("Die Zahl der Abfragen hängt nicht von der Zahl der Ketten ab")
    void keineAbfrageJeKette() {
        for (int i = 0; i < 12; i++) {
            LieferantDokument ls = dokument(LIEFERSCHEIN, "LS-" + i, LocalDate.of(2026, 3, 1).plusDays(i));
            LieferantDokument r = dokument(RECHNUNG, "RE-" + i, LocalDate.of(2026, 4, 1).plusDays(i), ls);
            r.setAttachment(anhang("re" + i + ".pdf"));
            r.setLieferant(lieferant("Lieferant " + i));
            positionen(r, 1);
            zuordnen(r);
        }
        fertig();

        long eine = abfragen(1);
        em.clear();
        long zwoelf = abfragen(12);

        assertThat(zwoelf).isEqualTo(eine).isLessThanOrEqualTo(7);
    }

    private long abfragen(int groesse) {
        Statistics statistik = em.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        statistik.setStatisticsEnabled(true);
        try {
            long vorher = statistik.getPrepareStatementCount();
            assertThat(seite(ALLE, Filter.OHNE, 0, groesse).eintraege()).hasSize(groesse);
            return statistik.getPrepareStatementCount() - vorher;
        } finally {
            statistik.setStatisticsEnabled(false);
        }
    }

    // ---------- Beide Wege gegeneinander ----------

    @Test
    @DisplayName("Java-Regel und SQL-Regel ordnen dieselben Ketten gleich ein; jede landet in genau einem Bereich")
    void beideWegeOrdnenGleichEin() {
        List<LieferantDokument> dokumente = wuerfeln(new Random(633), 220);
        fertig();
        List<Set<LieferantDokumentTyp>> sichten = List.of(ALLE, EnumSet.of(LIEFERSCHEIN), EnumSet.of(RECHNUNG),
                EnumSet.complementOf(EnumSet.of(RECHNUNG)), EnumSet.of(ANGEBOT, AB, RECHNUNG));

        for (Set<LieferantDokumentTyp> sicht : sichten) {
            List<DokumentenKette> javaKetten = javaKetten(sicht);
            var offen = uebersicht.ladeUebersicht(sicht);
            List<DokumentenKette> sql = alle(sicht, Filter.OHNE);

            assertThat(ids(sql)).as("vergangen für %s", sicht).isEqualTo(ids(imBereich(javaKetten, KettenBereich.VERGANGEN)));
            assertThat(ids(offen.offeneAnfragen())).isEqualTo(ids(imBereich(javaKetten, KettenBereich.ANFRAGE)));
            assertThat(ids(offen.laufendeBestellungen())).isEqualTo(ids(imBereich(javaKetten, KettenBereich.LAUFEND)));
            assertThat(ids(offen.abgeschlossen()))
                    .isEqualTo(ids(imBereich(javaKetten, KettenBereich.RECHNUNG_ZUORDNEN)));
            // Zusammen mit den Ketten, die nirgends hingehören, ist jede genau einmal vergeben
            assertThat(Stream.of(sql, offen.offeneAnfragen(), offen.laufendeBestellungen(), offen.abgeschlossen(),
                    imBereich(javaKetten, KettenBereich.KEINE)).flatMap(List::stream).map(DokumentenKette::id).toList())
                    .doesNotHaveDuplicates().containsExactlyInAnyOrderElementsOf(ids(javaKetten));
            // Gleiche Dokumente, Verbindungen und derselbe Lieferant wie beim Weg über Java
            for (DokumentenKette k : sql) {
                DokumentenKette java = javaKetten.stream().filter(j -> j.id().equals(k.id())).findFirst().orElseThrow();
                assertThat(k.dokumente()).extracting(d -> d.id)
                        .isEqualTo(java.dokumente().stream().map(d -> d.id).toList());
                assertThat(k.verbindungen()).extracting(v -> Set.of(v.vonId(), v.zuId()))
                        .containsExactlyInAnyOrderElementsOf(java.verbindungen().stream()
                                .map(v -> Set.of(v.vonId(), v.zuId())).toList());
                assertThat(k.lieferantId()).isEqualTo(java.lieferantId());
                assertThat(k.abschluesse()).isEqualTo(abschluesse(java));
            }
        }
        assertThat(ids(alle(Filter.OHNE))).as("Testdaten müssen vergangene Ketten enthalten").hasSizeGreaterThan(20);
        assertThat(dokumente).hasSize(220);
    }

    @Test
    @DisplayName("Ketten ohne Lieferant: Java und SQL zeigen, suchen und filtern sie gleich")
    void ketteOhneLieferant() {
        LieferantDokument ohne = dokument(LIEFERSCHEIN, "LS-1", LocalDate.of(2026, 3, 1));
        LieferantDokument mit = dokument(RECHNUNG, "RE-1", LocalDate.of(2026, 3, 2), ohne);
        LieferantDokument einzeln = dokument(RECHNUNG, "RE-2", LocalDate.of(2026, 3, 3));
        zuordnen(mit);
        zuordnen(einzeln);
        em.flush();
        em.createNativeQuery("UPDATE lieferant_dokument SET lieferant_id = NULL WHERE id IN (:ids)")
                .setParameter("ids", List.of(ohne.getId(), einzeln.getId())).executeUpdate();
        em.clear();

        List<DokumentenKette> java = imBereich(javaKetten(ALLE), KettenBereich.VERGANGEN);
        List<DokumentenKette> sql = alle(Filter.OHNE);

        // Es zählt das Dokument mit der kleinsten ID, auch wenn ein späteres einen Lieferanten hat
        assertThat(ids(sql)).containsExactly(id(einzeln), id(ohne)).isEqualTo(ids(java));
        assertThat(Stream.concat(sql.stream(), java.stream())).allSatisfy(k -> {
            assertThat(k.lieferantId()).isNull();
            assertThat(k.lieferantName()).isNull();
        });
        for (String begriff : List.of("stahl", "re-1", "re-2", "rechnung", "stahl re-1")) {
            assertThat(ids(alle(suche(begriff)))).as(begriff).isEqualTo(ids(java.stream()
                    .filter(k -> BestellungsKettenSuche.passt(k, begriff)).toList()));
        }
        assertThat(alle(new Filter(null, null, null, stahl.getId(), null))).isEmpty();
    }

    @Test
    @DisplayName("Java-Suche und SQL-Suche finden dieselben Ketten")
    void beideSuchenFindenDasselbe() {
        wuerfeln(new Random(4711), 160);
        fertig();
        List<DokumentenKette> java = imBereich(javaKetten(ALLE), KettenBereich.VERGANGEN);

        for (String begriff : List.of("stahl", "müster", "MÜSTER rechnung", "ab", "sonstiges", "re-1", "12", "1.0", "0,00",
                "-", ".03.2026", "beleg 7", "beleg_", "%", "gutschrift lieferschein", "zeugnis", ",50 stahl")) {
            assertThat(ids(alle(suche(begriff)))).as(begriff).isEqualTo(ids(java.stream()
                    .filter(k -> BestellungsKettenSuche.passt(k, begriff)).toList()));
        }
    }

    /** Dokumente mit gewürfelter Art, Verknüpfung, Zuordnung, Zahlung und Ablage. */
    private List<LieferantDokument> wuerfeln(Random zufall, int anzahl) {
        LieferantDokumentTyp[] typen = LieferantDokumentTyp.values();
        List<LieferantDokument> liste = new ArrayList<>();
        for (int i = 0; i < anzahl; i++) {
            LieferantDokumentTyp typ = zufall.nextInt(3) == 0 ? RECHNUNG : typen[zufall.nextInt(typen.length)];
            LocalDate datum = zufall.nextInt(5) == 0 ? null : LocalDate.of(2026, 1, 1).plusDays(zufall.nextInt(300));
            LieferantDokument d = dokument(typ, typ.name().substring(0, 2) + "-" + i, datum);
            d.setUploadDatum(LocalDateTime.of(2026, 5, 1, 12, 0).plusDays(zufall.nextInt(100)));
            d.setOriginalDateiname("Beleg " + i + ".pdf");
            if (zufall.nextBoolean()) {
                d.setLieferant(erika);
            }
            // Wenig mehr als eine halbe Kante je Dokument: Einzelstücke, kurze und auch längere Ketten mit Kreisen
            for (int k = zufall.nextInt(3); k > 0 && !liste.isEmpty() && zufall.nextInt(3) > 0; k--) {
                LieferantDokument anderes = liste.get(Math.max(0, liste.size() - 1 - zufall.nextInt(12)));
                (zufall.nextBoolean() ? d : anderes).getVerknuepfteDokumente()
                        .add(zufall.nextBoolean() ? anderes : d);
            }
            d.setAusgeblendet(zufall.nextInt(3) == 0);
            if (d.getGeschaeftsdaten() != null) {
                d.getGeschaeftsdaten().setBezahlt(zufall.nextBoolean());
                d.getGeschaeftsdaten().setLagerbestellung(zufall.nextInt(5) == 0);
                d.getGeschaeftsdaten().setBetragBrutto(zufall.nextInt(4) == 0 ? null
                        : BigDecimal.valueOf(zufall.nextInt(400_000_000) - 1000L, 2));
            }
            if (zufall.nextInt(2) == 0) {
                zuordnen(d);
            }
            liste.add(d);
        }
        return liste;
    }

    /** Die Ketten auf dem Java-Weg, neueste zuerst, mit gesetztem Status je Dokument. */
    private List<DokumentenKette> javaKetten(Set<LieferantDokumentTyp> sicht) {
        List<LieferantDokument> dokumente = dokumentRepository.findAll().stream()
                .filter(d -> sicht.contains(d.getTyp())).toList();
        Set<Long> zugeordnet = new TreeSet<>(em.createQuery(
                "SELECT a.dokument.id FROM LieferantDokumentProjektAnteil a", Long.class).getResultList());
        Set<Long> lager = new TreeSet<>(em.createQuery(
                "SELECT g.id FROM LieferantGeschaeftsdokument g WHERE g.lagerbestellung = true", Long.class)
                .getResultList());
        List<DokumentenKette> ketten = KettenBau.buildKetten(dokumente);
        ketten.forEach(k -> k.dokumente().forEach(d -> {
            d.zugeordnet = zugeordnet.contains(d.id);
            d.lagerbestellung = lager.contains(d.id);
        }));
        return ketten.stream().sorted(KettenBau.NEUESTE_ZUERST).toList();
    }

    private static List<DokumentenKette> imBereich(List<DokumentenKette> ketten, KettenBereich bereich) {
        return ketten.stream().filter(k -> KettenBereich.von(k.dokumente()) == bereich).toList();
    }

    /** Die Definition aus der Schnittstelle, unabhängig vom SQL nachgerechnet. */
    private static List<KettenAbschluss> abschluesse(DokumentenKette kette) {
        List<DokumentRef> rechnungen = kette.dokumente().stream().filter(d -> d.typ == RECHNUNG).toList();
        List<KettenAbschluss> ergebnis = new ArrayList<>();
        if (!rechnungen.isEmpty() && rechnungen.stream().allMatch(d -> d.bezahlt)) {
            ergebnis.add(KettenAbschluss.BEZAHLT);
        }
        if (!rechnungen.isEmpty() && rechnungen.stream().allMatch(d -> d.zugeordnet || d.lagerbestellung)) {
            ergebnis.add(KettenAbschluss.ZUGEORDNET);
        }
        return ergebnis.isEmpty() ? List.of(KettenAbschluss.ABGELEGT) : ergebnis;
    }

    private static List<String> ids(List<DokumentenKette> ketten) {
        return ketten.stream().map(DokumentenKette::id).toList();
    }

    // ---------- Hilfen ----------

    /** Alle Treffer über alle Seiten. */
    private List<DokumentenKette> alle(Set<LieferantDokumentTyp> sicht, Filter filter) {
        List<DokumentenKette> alle = new ArrayList<>();
        Seite<DokumentenKette> seite;
        int nummer = 0;
        do {
            seite = seite(sicht, filter, nummer++, 100);
            alle.addAll(seite.eintraege());
        } while (alle.size() < seite.gesamt());
        return alle;
    }

    private List<DokumentenKette> alle(Filter filter) {
        return alle(ALLE, filter);
    }

    private Seite<DokumentenKette> seite(Set<LieferantDokumentTyp> sicht, Filter filter, int seite, int groesse) {
        return vergangene.lade(sicht, filter, SeitenAnfrage.von(seite, groesse, 100, null));
    }

    private static Filter suche(String text) {
        return new Filter(text, null, null, null, null);
    }

    private static Filter zeitraum(LocalDate von, LocalDate bis) {
        return new Filter(null, von, bis, null, null);
    }

    private static Filter nur(KettenAbschluss abschluss) {
        return new Filter(null, null, null, null, abschluss);
    }

    private static String id(LieferantDokument dokument) {
        return String.valueOf(dokument.getId());
    }

    private void fertig() {
        em.flush();
        em.clear();
    }

    private Lieferanten lieferant(String name) {
        Lieferanten l = new Lieferanten();
        l.setLieferantenname(name + " " + UUID.randomUUID());
        em.persist(l);
        return l;
    }

    /** @param vorgaenger Dokumente, auf die das neue verweist */
    private LieferantDokument dokument(LieferantDokumentTyp typ, String nummer, LocalDate datum,
            LieferantDokument... vorgaenger) {
        LieferantDokument d = new LieferantDokument();
        d.setLieferant(stahl);
        d.setTyp(typ);
        d.setOriginalDateiname("dokument.pdf");
        d.setUploadDatum(LocalDateTime.of(2026, 1, 2, 8, 0));
        d.getVerknuepfteDokumente().addAll(Arrays.asList(vorgaenger));
        if (nummer != null) {
            LieferantGeschaeftsdokument gd = new LieferantGeschaeftsdokument();
            gd.setDokument(d);
            gd.setDokumentNummer(nummer);
            gd.setDokumentDatum(datum);
            d.setGeschaeftsdaten(gd);
        }
        em.persist(d);
        return d;
    }

    private void zuordnen(LieferantDokument dokument) {
        LieferantDokumentProjektAnteil anteil = new LieferantDokumentProjektAnteil();
        anteil.setDokument(dokument);
        anteil.setKostenstelle(kostenstelle);
        em.persist(anteil);
    }

    private void positionen(LieferantDokument dokument, int anzahl) {
        if (dokument.getGeschaeftsdaten().getId() == null) {
            em.flush();
        }
        for (int i = 1; i <= anzahl; i++) {
            LieferantDokumentPosition p = new LieferantDokumentPosition();
            p.setGeschaeftsdokument(dokument.getGeschaeftsdaten());
            p.setPositionNr(i);
            p.setBezeichnung("Flachstahl " + i);
            em.persist(p);
        }
    }

    private EmailAttachment anhang(String name) {
        Email mail = new Email();
        mail.setMessageId(UUID.randomUUID() + "@beispiel.invalid");
        mail.setDirection(EmailDirection.IN);
        em.persist(mail);
        EmailAttachment a = new EmailAttachment();
        a.setEmail(mail);
        a.setOriginalFilename(name);
        em.persist(a);
        return a;
    }
}
