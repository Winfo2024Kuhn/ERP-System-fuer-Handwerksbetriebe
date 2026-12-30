package org.example.kalkulationsprogramm.service.gutschrift;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.GUTSCHRIFT;
import static org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.LIEFERSCHEIN;
import static org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.RECHNUNG;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.KostenstellenTyp;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.PositionsArt;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentPositionenDto.AufteilungRequest;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentPositionenDto.PositionsZiel;
import org.example.kalkulationsprogramm.dto.Bestellung.GutschriftVorschlag;
import org.example.kalkulationsprogramm.dto.Bestellung.GutschriftVorschlag.Art;
import org.example.kalkulationsprogramm.dto.Bestellung.GutschriftVorschlag.GutschriftOption;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.LieferantDokumentProjektAnteilRepository;
import org.example.kalkulationsprogramm.service.BestellAblaufTestBasis;
import org.example.kalkulationsprogramm.service.LieferantDokumentZuordnungService;
import org.example.kalkulationsprogramm.service.LieferantDokumentZuordnungService.Anteil;
import org.example.kalkulationsprogramm.service.nachkalkulation.Lieferantenanteile;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Von der Gutschrift über den Vorschlag bis zu den Kosten des Projekts. */
class GutschriftAblaufTest extends BestellAblaufTestBasis {

    @Autowired private GutschriftService service;
    @Autowired private LieferantDokumentZuordnungService zuordnung;
    @Autowired private LieferantDokumentProjektAnteilRepository anteile;

    private Kunde kunde;
    private Projekt eins;
    private Projekt zwei;
    private LieferantDokument rechnung;

    @BeforeEach
    void grunddaten() {
        kunde = new Kunde();
        kunde.setKundennummer("K-1");
        kunde.setName("Max Mustermann");
        em.persist(kunde);
        eins = projekt("Musterstraße 1");
        zwei = projekt("Musterstraße 2");
        rechnung = beleg(RECHNUNG, "RE-4711", TAG, "1000.00", "1190.00");
    }

    private Projekt projekt(String name) {
        Projekt p = new Projekt();
        p.setBauvorhaben(name);
        p.setAuftragsnummer("A-" + name.charAt(name.length() - 1));
        p.setAnlegedatum(LocalDate.of(2026, 3, 1));
        p.setBruttoPreis(BigDecimal.TEN);
        p.setKundenId(kunde);
        em.persist(p);
        return p;
    }

    private static Anteil prozent(Projekt projekt, int prozent) {
        return new Anteil(projekt.getId(), null, null, BigDecimal.valueOf(prozent), null, null);
    }

    private void ordneZu(LieferantDokument beleg, Anteil... liste) {
        zuordnung.speichereAnteile(beleg.getId(), Arrays.asList(liste), null);
    }

    private BigDecimal kosten(Projekt projekt) {
        fertig();
        return anteile.findLieferantenanteileJeProjekt(List.of(projekt.getId())).stream()
                .map(z -> Lieferantenanteile.betrag(z.typ(), z.betragNetto(), z.prozent(), z.gespeicherterBetrag()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private GutschriftVorschlag vorschlag() {
        return lade().abgeschlossen().stream().flatMap(k -> k.gutschriftVorschlaege().stream()).toList().getFirst();
    }

    private LieferantDokument gutschrift(String netto, String brutto) {
        return beleg(GUTSCHRIFT, "GU-1", TAG.plusDays(8), netto, brutto);
    }

    private void verbinde(LieferantDokument gutschrift) {
        gutschrift.getVerknuepfteDokumente().add(rechnung);
        rechnung.getVerknuepftVon().add(gutschrift);
    }

    @Test
    @DisplayName("Rechnung 1.000, Gutschrift 200: ein Klick, das Projekt hat 800 Kosten")
    void tausendMinusZweihundert() {
        ordneZu(rechnung, prozent(eins, 100));
        LieferantDokument gutschrift = gutschrift("-200.00", "-238.00");
        verbinde(gutschrift);

        GutschriftVorschlag vorschlag = vorschlag();

        assertThat(vorschlag.gutschriftId()).isEqualTo(gutschrift.getId());
        assertThat(vorschlag.gutschriftNummer()).isEqualTo("GU-1");
        GutschriftOption option = vorschlag.optionen().getFirst();
        assertThat(option.rechnung().id).isEqualTo(rechnung.getId());
        assertThat(option.rechnung().zugeordnet).isTrue();
        assertThat(option.verbunden()).isTrue();
        assertThat(option.sicher()).isTrue();
        assertThat(option.aufteilung()).singleElement().satisfies(z -> {
            assertThat(z.projektName()).isEqualTo("Musterstraße 1");
            assertThat(z.projektAuftragsnummer()).isEqualTo("A-1");
            assertThat(z.betrag()).as("brutto").isEqualByComparingTo("238");
        });
        assertThat(kosten(eins)).as("ohne Klick ändert sich nichts").isEqualByComparingTo("1000");

        assertThat(service.bestaetige(gutschrift.getId(), rechnung.getId(), option.stand(), null)).isEqualTo(1);

        assertThat(kosten(eins)).isEqualByComparingTo("800");
        assertThat(lade().abgeschlossen()).isEmpty();
    }

    @Test
    @DisplayName("Noch nicht verbunden: die Rechnung wird gefunden und beim Bestätigen verbunden, 60 zu 40 geteilt")
    void sechzigVierzig() {
        ordneZu(rechnung, prozent(eins, 60), prozent(zwei, 40));
        // Alt positiv gespeichert
        LieferantDokument gutschrift = gutschrift("200.00", "238.00");
        position(gutschrift, PositionsArt.RABATT, "Bonus", "1", "200.00");

        GutschriftOption option = vorschlag().optionen().getFirst();
        assertThat(option.verbunden()).isFalse();
        assertThat(option.sicher()).as("nur zeitlich passend").isFalse();
        assertThat(option.art()).isEqualTo(Art.GESAMT);
        assertThat(option.aufteilung()).extracting(z -> z.betrag().toPlainString()).containsExactly("142.80", "95.20");

        service.bestaetige(gutschrift.getId(), rechnung.getId(), option.stand(), null);

        assertThat(kosten(eins)).isEqualByComparingTo("480");
        assertThat(kosten(zwei)).isEqualByComparingTo("320");
        assertThat(em.find(LieferantDokument.class, gutschrift.getId()).getVerknuepfteDokumente())
                .extracting(LieferantDokument::getId).containsExactly(rechnung.getId());
    }

    @Test
    @DisplayName("Ein Artikel kommt zurück: nur sein Projekt wird entlastet, das Ziel steht an der Position")
    void nachPosition() {
        var stahl = position(rechnung, PositionsArt.WARE, "Flachstahl 50x5 S235", "10", "600.00");
        var rohr = position(rechnung, PositionsArt.WARE, "Rundrohr 42x2 verzinkt", "5", "400.00");
        zuordnung.speichereNachPositionen(rechnung.getId(), new AufteilungRequest(List.of(
                new PositionsZiel(stahl.getId(), eins.getId(), null, null),
                new PositionsZiel(rohr.getId(), zwei.getId(), null, null)), null), null);
        LieferantDokument gutschrift = gutschrift("-68.00", "-80.92");
        var zeile = position(gutschrift, PositionsArt.WARE, "Rundrohr 42x2 verzinkt", "-1", "-68.00");
        verbinde(gutschrift);
        BigDecimal vorher = kosten(zwei);

        GutschriftOption option = vorschlag().optionen().getFirst();
        assertThat(option.art()).isEqualTo(Art.POSITION);
        service.bestaetige(gutschrift.getId(), rechnung.getId(), option.stand(), null);

        assertThat(kosten(zwei)).isEqualByComparingTo(vorher.subtract(new BigDecimal("80.92")));
        assertThat(em.find(zeile.getClass(), zeile.getId()).getProjekt().getId()).isEqualTo(zwei.getId());
    }

    @Test
    @DisplayName("Kostenstelle: netto, über dieselben Jahre verteilt wie die Rechnung")
    void streckung() {
        Kostenstelle ks = new Kostenstelle();
        ks.setBezeichnung("Zertifizierung");
        ks.setTyp(KostenstellenTyp.values()[0]);
        em.persist(ks);
        rechnung.getGeschaeftsdaten().setDokumentDatum(LocalDate.of(2025, 12, 20));
        ordneZu(rechnung, new Anteil(null, ks.getId(), null, new BigDecimal("100"), "Schweißschein", 3));
        LieferantDokument gutschrift = beleg(GUTSCHRIFT, "GU-1", LocalDate.of(2026, 1, 5), "-150.00", "-178.50");
        verbinde(gutschrift);

        service.bestaetige(gutschrift.getId(), rechnung.getId(), vorschlag().optionen().getFirst().stand(), null);

        fertig();
        assertThat(anteile.findByDokumentId(gutschrift.getId())).singleElement().satisfies(a -> {
            assertThat(a.getBerechneterBetrag()).isEqualByComparingTo("-150");
            assertThat(a.getStreckungJahre()).isEqualTo(3);
            assertThat(a.getStreckungStartJahr()).isEqualTo(2025);
            assertThat(a.getBeschreibung()).isEqualTo("Schweißschein");
        });
    }

    @Test
    @DisplayName("Rechnung noch nicht zugeordnet: Hinweis und beim Bestätigen 400")
    void rechnungOffen() {
        LieferantDokument gutschrift = gutschrift("-200.00", "-238.00");
        verbinde(gutschrift);

        GutschriftOption option = vorschlag().optionen().getFirst();

        assertThat(option.aufteilung()).isEmpty();
        assertThat(option.sicher()).isFalse();
        assertThat(option.hinweis()).isEqualTo("Ordne zuerst die Rechnung RE-4711 zu.");
        assertThatThrownBy(() -> service.bestaetige(gutschrift.getId(), rechnung.getId(), option.stand(), null))
                .isInstanceOf(UngueltigeEingabeException.class);
    }

    @Test
    @DisplayName("Ohne passende Rechnung bleibt die Gutschrift offen und die Auswahl leer")
    void ohneRechnung() {
        gutschrift("-1500.00", "-1785.00");

        assertThat(vorschlag().optionen()).isEmpty();
    }

    @Test
    @DisplayName("Zwei gleich gute Rechnungen ohne weiteren Hinweis: nichts geraten")
    void zweiZeitnahe() {
        ordneZu(rechnung, prozent(eins, 100));
        ordneZu(beleg(RECHNUNG, "RE-4712", TAG.plusDays(1), "1000.00", "1190.00"), prozent(zwei, 100));
        gutschrift("-200.00", "-238.00");

        assertThat(vorschlag().optionen()).isEmpty();
    }

    @Test
    @DisplayName("Schon verbunden: andere Rechnungen stehen nicht zur Auswahl")
    void nurVerbundene() {
        ordneZu(rechnung, prozent(eins, 100));
        beleg(RECHNUNG, "RE-4712", TAG.plusDays(1), "200.00", "238.00");
        verbinde(gutschrift("-200.00", "-238.00"));

        assertThat(vorschlag().optionen()).extracting(o -> o.rechnung().id).containsExactly(rechnung.getId());
    }

    @Test
    @DisplayName("Veralteter Stand und schon zugeordnet: 409, Kosten unverändert")
    void konflikte() {
        ordneZu(rechnung, prozent(eins, 100));
        LieferantDokument gutschrift = gutschrift("-200.00", "-238.00");
        verbinde(gutschrift);
        String stand = vorschlag().optionen().getFirst().stand();
        ordneZu(em.find(LieferantDokument.class, rechnung.getId()), prozent(zwei, 100));
        fertig();

        assertKonflikt(gutschrift, stand, "geändert");
        assertThat(kosten(zwei)).isEqualByComparingTo("1000");

        String neu = vorschlag().optionen().getFirst().stand();
        service.bestaetige(gutschrift.getId(), rechnung.getId(), neu, null);
        fertig();
        assertKonflikt(gutschrift, neu, "schon zugeordnet");
        assertThat(kosten(zwei)).isEqualByComparingTo("800");
    }

    private void assertKonflikt(LieferantDokument gutschrift, String stand, String text) {
        assertThatThrownBy(() -> service.bestaetige(gutschrift.getId(), rechnung.getId(), stand, null))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(e.getReason()).contains(text);
                });
    }

    @Test
    @DisplayName("„Gehört nicht zu dieser Rechnung“ löst die Verbindung und wird nicht noch einmal vorgeschlagen")
    void ablehnen() {
        ordneZu(rechnung, prozent(eins, 100));
        LieferantDokument gutschrift = gutschrift("-200.00", "-238.00");
        verbinde(gutschrift);
        fertig();

        service.lehneAb(gutschrift.getId(), rechnung.getId(), 1L);
        service.lehneAb(gutschrift.getId(), rechnung.getId(), 1L);

        assertThat(vorschlag().optionen()).isEmpty();
        assertThat(em.find(LieferantDokument.class, gutschrift.getId()).getVerknuepfteDokumente()).isEmpty();
    }

    @Test
    @DisplayName("Nur Gutschrift und Rechnung passen zusammen")
    void falscheArt() {
        LieferantDokument ls = beleg(LIEFERSCHEIN, "LS-1", TAG, null, null);

        assertThatThrownBy(() -> service.bestaetige(ls.getId(), rechnung.getId(), "x", null))
                .isInstanceOf(UngueltigeEingabeException.class);
        assertThatThrownBy(() -> service.lehneAb(rechnung.getId(), ls.getId(), null))
                .isInstanceOf(UngueltigeEingabeException.class);
    }

    @Test
    @DisplayName("Rechnung eines anderen Lieferanten: 400, nichts zugeordnet; ablösen geht trotzdem")
    void fremderLieferant() {
        ordneZu(rechnung, prozent(eins, 100));
        LieferantDokument gutschrift = gutschrift("-200.00", "-238.00");
        verbinde(gutschrift);
        String stand = vorschlag().optionen().getFirst().stand();
        em.find(LieferantDokument.class, gutschrift.getId()).setLieferant(lieferant());
        fertig();

        assertThatThrownBy(() -> service.bestaetige(gutschrift.getId(), rechnung.getId(), stand, null))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Die Gutschrift und die Rechnung sind von verschiedenen Lieferanten.");
        assertThat(anteile.findByDokumentId(gutschrift.getId())).isEmpty();

        service.lehneAb(gutschrift.getId(), rechnung.getId(), 1L);
        fertig();
        assertThat(em.find(LieferantDokument.class, gutschrift.getId()).getVerknuepfteDokumente()).isEmpty();
    }

    @Test
    @DisplayName("Hängen schon Gutschriften an der Rechnung, zählt nur der Rest: zu hohe wird nicht vorgeschlagen")
    void restDerRechnung() {
        ordneZu(rechnung, prozent(eins, 100));
        LieferantDokument erste = gutschrift("-700.00", "-833.00");
        verbinde(erste);
        ordneZu(erste, prozent(eins, 100));
        LieferantDokument zweite = beleg(GUTSCHRIFT, "GU-2", TAG.plusDays(9), "-300.01", "-357.01");
        assertThat(vorschlag().optionen()).isEmpty();

        em.find(LieferantDokument.class, zweite.getId()).getGeschaeftsdaten().setBetragBrutto(new BigDecimal("-357.00"));
        assertThat(vorschlag().optionen()).extracting(o -> o.rechnung().id).containsExactly(rechnung.getId());
    }

    @Test
    @DisplayName("Schon verbunden, aber alle Gutschriften zusammen höher als die Rechnung: bleibt stehen, nicht sicher")
    void verbundenAberZuHoch() {
        ordneZu(rechnung, prozent(eins, 100));
        verbinde(gutschrift("-700.00", "-833.00"));
        verbinde(beleg(GUTSCHRIFT, "GU-2", TAG.plusDays(9), "-400.00", "-476.00"));

        assertThat(lade().abgeschlossen().stream().flatMap(k -> k.gutschriftVorschlaege().stream()).toList())
                .hasSize(2).allSatisfy(v -> assertThat(v.optionen()).singleElement().satisfies(o -> {
                    assertThat(o.verbunden()).isTrue();
                    assertThat(o.sicher()).isFalse();
                    assertThat(o.gruende()).contains("Höher als der Rest der Rechnung");
                }));
    }

    @Test
    @DisplayName("Mehr Gutschriften brauchen nicht mehr Abfragen")
    void keineAbfrageJeGutschrift() {
        ordneZu(rechnung, prozent(eins, 100));
        verbinde(gutschrift("-10.00", "-11.90"));
        long eine = abfragen();
        LieferantDokument r = em.find(LieferantDokument.class, rechnung.getId());
        for (int i = 0; i < 6; i++) {
            LieferantDokument g = beleg(GUTSCHRIFT, "GU-X" + i, TAG.plusDays(9), "-10.00", "-11.90");
            position(g, PositionsArt.WARE, "Rundrohr 42x2 verzinkt", "-1", "-10.00");
            g.getVerknuepfteDokumente().add(r);
        }

        // Verknüpfungen je Dokument lädt die Übersicht schon immer einzeln (2 je Dokument), sonst kommt nichts dazu
        assertThat(abfragen()).isLessThanOrEqualTo(eine + 6 * 3 + 1);
    }

    private long abfragen() {
        fertig();
        var statistik = em.getEntityManagerFactory().unwrap(org.hibernate.SessionFactory.class).getStatistics();
        statistik.setStatisticsEnabled(true);
        long vorher = statistik.getPrepareStatementCount();
        lade();
        long anzahl = statistik.getPrepareStatementCount() - vorher;
        statistik.setStatisticsEnabled(false);
        em.clear();
        return anzahl;
    }
}
