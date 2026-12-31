package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.dto.BelegDto.KostenZuordnung;
import org.example.kalkulationsprogramm.dto.Bestellung.ProjektAnteil;
import org.example.kalkulationsprogramm.dto.Bestellung.ZuordnungDto;
import org.example.kalkulationsprogramm.dto.Projekt.ProjektEingangsrechnungDto;
import org.example.kalkulationsprogramm.repository.BelegKostenstellenAnteilRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentProjektAnteilRepository;
import org.example.kalkulationsprogramm.repository.LieferantenanteilZeile;
import org.example.kalkulationsprogramm.service.beleg.BelegAnteilWunsch;
import org.example.kalkulationsprogramm.service.beleg.BelegListe;
import org.example.kalkulationsprogramm.service.beleg.BelegPlatz;
import org.example.kalkulationsprogramm.service.beleg.BelegZugriff;
import org.example.kalkulationsprogramm.service.beleg.BelegkostenZuordnung;
import org.example.kalkulationsprogramm.service.beleg.KostenstellenVorschlag;
import org.example.kalkulationsprogramm.service.beleg.ProjektBelegkosten;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.web.server.ResponseStatusException;

/**
 * Der Weg eines gescannten Belegs über die Seiten „Kasse“ und „Belege“ gegen eine echte Datenbank: Er steht immer an
 * genau einer Stelle, und seine Kosten zählen genau einmal. Nur Dummy-Daten.
 */
@Import({BelegListe.class, BelegkostenZuordnung.class, BelegAnteilWunsch.class, ProjektBelegkosten.class})
class KasseUndBelegeAblaufTest extends BelegKettenTestBasis {

    @Autowired private BelegListe liste;
    @Autowired private BelegkostenZuordnung belegkosten;
    @Autowired private ProjektBelegkosten projektBelegkosten;
    @Autowired private BelegKostenstellenAnteilRepository belegAnteile;
    @Autowired private LieferantDokumentProjektAnteilRepository dokumentAnteile;
    @MockitoSpyBean private BelegZugriff zugriff;
    @MockitoBean private KostenstellenVorschlag vorschlag;

    @BeforeEach
    void ohneVorschlag() {
        when(vorschlag.fuer(any(List.class))).thenReturn(Map.of());
    }

    @AfterEach
    void projekteWeg() {
        tx.executeWithoutResult(s -> {
            em.createQuery("DELETE FROM BelegKostenstellenAnteil").executeUpdate();
            em.createQuery("DELETE FROM LieferantDokumentProjektAnteil").executeUpdate();
            em.createQuery("DELETE FROM Projekt").executeUpdate();
        });
    }

    // ---------- (a) Rechnung: vor dem Prüfen nur unter „Belege“, danach nur in Rechnungen und Offene Posten ----------

    @Test
    void offeneRechnung_erstNachDemPruefenInRechnungenUndOffenePosten_undDannNichtMehrUnterBelege() {
        Long id = rechnungVom(lieferant("Stadtwerke Muster"));

        assertThat(dokumentRepository.count()).isZero();
        assertThat(offenePosten()).isEmpty();
        assertThat(ansichtenMit(id)).containsExactly("rechnungen");

        BelegDto.Response antwort = aendern(id, r -> r.setZahlungsstatus("OFFEN"));

        assertThat(antwort.getPlatz()).hasToString("RECHNUNGEN_UND_OFFENE_POSTEN");
        assertThat(dokumentRepository.count()).isEqualTo(1);
        assertThat(offenePosten()).containsExactly("RE-1");
        assertThat(ansichtenMit(id)).isEmpty();
        // Noch einmal speichern legt nichts Zweites an.
        aendern(id, r -> r.setNotiz("Strom"));
        assertThat(offenePosten()).containsExactly("RE-1");
    }

    // ---------- (b) Tankbon mit EC-Karte ----------

    @Test
    void tankbonMitKarte_nieImKassenbuch_undNimmtKeinKonto() {
        Long tankstelle = lieferant("Muster Tankstelle");
        Long konto = tx.execute(s -> konto().getId());
        Long id = rechnungsBeleg(b -> b.setDokumentTyp(LieferantDokumentTyp.BELEG));
        assertThat(ansichtenMit(id)).containsExactly("bons");

        assertThatThrownBy(() -> aendern(id, r -> {
            r.setZahlungsart("EC-Karte");
            r.setSachkontoId(konto);
        })).isInstanceOf(IllegalArgumentException.class).hasMessage("Ein Konto gibt es nur bei Bargeld.");
        BelegDto.Response antwort = aendern(id, r -> {
            r.setZahlungsart("EC-Karte");
            r.setLieferantId(tankstelle);
        });

        assertThat(antwort.getPlatz()).hasToString("KASSENBONS");
        assertThat(ansichtenMit(id)).containsExactly("kassenbons");
        assertThat(dokumentRepository.count()).isZero();
        tx.executeWithoutResult(s -> {
            assertThat(belegRepository.findById(id).orElseThrow().getSachkonto()).isNull();
            assertThat(belegRepository.findValidierteByKategorien(BelegStatus.VALIDIERT,
                    Stream.of(BelegKategorie.values()).filter(BelegKategorie::istKassenBewegung).toList())).isEmpty();
        });
    }

    // ---------- (c) In der Kasse gewählt, unter Bestellungen zu sehen, einmal gezählt ----------

    @Test
    void kostenstelleAusDerKasse_stehtUnterBestellungen_undZaehltEinmal() {
        Long fuhrpark = kostenstelle("Fuhrpark");
        Long id = barerBon();

        BelegDto.Response antwort = aendern(id, r -> r.setKostenZuordnung(new KostenZuordnung(null, fuhrpark)));

        assertThat(antwort.getZuordnung().kostenstelleName()).isEqualTo("Fuhrpark");
        assertThat(zuordnungen(id)).singleElement().returns(fuhrpark, z -> z.kostenstelleId);
        assertThat(summe(fuhrpark, 2026)).isEqualByComparingTo("100.00");
        assertThat(anzahl(fuhrpark)).isEqualTo(1);
        assertThat(offeneBelege()).isEmpty();
    }

    @Test
    void projektAusDerKasse_ziehtAnsDokumentUndZurueck_undZaehltImmerEinmal() {
        Long gelaender = projekt("Muster-Geländer");
        Long lieferantId = lieferant("Muster GmbH");
        Long id = barerBon();
        aendern(id, r -> r.setKostenZuordnung(new KostenZuordnung(gelaender, null)));

        assertThat(zuordnungen(id)).singleElement().returns(gelaender, z -> z.projektId)
                .returns("Muster-Geländer", z -> z.projektName);
        zaehltEinmal(gelaender, true);

        // Doch eine Rechnung vom Lieferanten: Das neue Dokument übernimmt die Zuordnung.
        aendern(id, r -> {
            r.setDokumentTyp("RECHNUNG");
            r.setLieferantId(lieferantId);
        });
        assertThat(dokumentRepository.count()).isEqualTo(1);
        zaehltEinmal(gelaender, false);

        // Und wieder nur ein Kassenbon.
        aendern(id, r -> r.setDokumentTyp("BELEG"));
        assertThat(dokumentRepository.count()).isZero();
        zaehltEinmal(gelaender, true);
    }

    /** „Doch nur ein Kassenbon“ und kein Lieferant in einem Schritt: Die Kosten ziehen trotzdem an den Beleg um. */
    @Test
    void rechnungWirdKassenbonOhneLieferant_kostenZiehenUm() {
        Long gelaender = projekt("Muster-Geländer");
        Long lieferantId = lieferant("Muster GmbH");
        Long id = rechnungsBeleg(b -> b.setBelegKategorie(BelegKategorie.KASSE_AUSGABE));
        aendern(id, r -> {
            r.setLieferantId(lieferantId);
            r.setKostenZuordnung(new KostenZuordnung(gelaender, null));
        });
        zaehltEinmal(gelaender, false);

        aendern(id, r -> {
            r.setDokumentTyp("BELEG");
            r.setLieferantId(0L);
        });

        assertThat(dokumentRepository.count()).isZero();
        zaehltEinmal(gelaender, true);
    }

    /** Der Bon ist noch ungeprüft, die Rechnung kommt per E-Mail und wird dort zugeordnet: Nur eine von beiden zählt. */
    @Test
    void ungeprueferBonUndSpaetereMail_kostenZaehlenNurEinmal() {
        Long gelaender = projekt("Muster-Geländer");
        Long fuhrpark = kostenstelle("Fuhrpark");
        Long werkstatt = kostenstelle("Werkstatt");
        Long lieferantId = lieferant("Muster GmbH");
        Long amProjekt = bonVom(lieferantId, "RE-1");
        Long direkt = bonVom(lieferantId, "RE-2");
        Long geteilt = bonVom(lieferantId, "RE-3");
        belegkosten.ordneZu(amProjekt, List.of(anteil(gelaender, null, 100)), null);
        belegkosten.ordneZu(direkt, List.of(anteil(null, fuhrpark, 100)), null);
        belegkosten.ordneZu(geteilt, List.of(anteil(null, werkstatt, 40)), null);
        Long ersteMail = mail(lieferantId, "RE-1");
        Long zweiteMail = mail(lieferantId, "RE-2");
        Long dritteMail = mail(lieferantId, "RE-3");

        // Solange an der Rechnung nichts steht, zählt der Bon.
        assertThat(projektZeilen(gelaender)).singleElement().returns(amProjekt, LieferantenanteilZeile::belegId);
        assertThat(summe(fuhrpark, 2026)).isEqualByComparingTo("100.00");
        assertThat(summe(werkstatt, 2026)).isEqualByComparingTo("40.00");

        tx.executeWithoutResult(s -> {
            LieferantDokumentProjektAnteil a = new LieferantDokumentProjektAnteil();
            a.setDokument(dokumentRepository.findById(ersteMail).orElseThrow());
            a.setProjekt(em.find(Projekt.class, gelaender));
            a.setProzent(100);
            a.setBerechneterBetrag(new BigDecimal("119.00"));
            em.persist(a);
        });
        ordneDokumentZu(zweiteMail, fuhrpark, 100, null);
        ordneDokumentZu(dritteMail, werkstatt, 100, null);

        assertThat(projektZeilen(gelaender)).singleElement().returns(null, LieferantenanteilZeile::belegId);
        assertThat(projektBelegkosten.zeilen(gelaender, null, null)).isEmpty();
        assertThat(summe(fuhrpark, 2026)).isEqualByComparingTo("100.00");
        assertThat(anzahl(fuhrpark)).isEqualTo(1);
        assertThat(summe(werkstatt, 2026)).isEqualByComparingTo("100.00");

        // Nach dem Prüfen bleibt es dabei.
        List.of(amProjekt, direkt, geteilt).forEach(id -> aendern(id, r -> { }));
        assertThat(projektZeilen(gelaender)).hasSize(1);
        assertThat(anzahl(fuhrpark)).isEqualTo(1);
        assertThat(summe(werkstatt, 2026)).isEqualByComparingTo("100.00");
    }

    private Long bonVom(Long lieferantId, String nummer) {
        return rechnungsBeleg(b -> {
            b.setDokumentTyp(LieferantDokumentTyp.BELEG);
            b.setBelegNummer(nummer);
            b.setLieferant(lieferantenRepository.findById(lieferantId).orElseThrow());
        });
    }

    private Long mail(Long lieferantId, String nummer) {
        return dokument(lieferantId, LieferantDokumentTyp.RECHNUNG, nummer, LocalDate.of(2026, 6, 10), "100.00", "119.00");
    }

    /** Alte Zuordnungen an Bareinnahmen bleiben gespeichert, zählen aber nirgends als Kosten. */
    @Test
    void bareinnahmeMitAlterZuordnung_zaehltNichtAlsKosten() {
        Long gelaender = projekt("Muster-Geländer");
        Long fuhrpark = kostenstelle("Fuhrpark");
        Long amProjekt = barerBon();
        Long direkt = barerBon();
        aendern(amProjekt, r -> r.setKostenZuordnung(new KostenZuordnung(gelaender, null)));
        aendern(direkt, r -> r.setKostenZuordnung(new KostenZuordnung(null, fuhrpark)));
        tx.executeWithoutResult(s -> belegRepository.findAll()
                .forEach(b -> b.setBelegKategorie(BelegKategorie.KASSE_EINNAHME)));

        assertThat(projektZeilen(gelaender)).isEmpty();
        assertThat(projektBelegkosten.zeilen(gelaender, null, null)).isEmpty();
        assertThat(summe(fuhrpark, 2026)).isEqualByComparingTo("0");
        assertThat(tx.<Integer>execute(s -> belegRepository.findValidierteFixkostenBelegeImZeitraum(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)).size())).isZero();
        assertThat(zuordnungen(amProjekt)).hasSize(1);
        assertThat(zuordnungen(direkt)).hasSize(1);
        assertThatThrownBy(() -> belegkosten.ordneZu(direkt, List.of(anteil(gelaender, null, 100)), null))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Dieser Kassenvorgang trägt keine Kosten.");
    }

    @Test
    void projektMitBelegkosten_laesstSichErstNachDemUmhaengenLoeschen() {
        Long gelaender = projekt("Muster-Geländer");
        projektBelegkosten.pruefeLoeschbar(gelaender);
        Long id = barerBon();
        aendern(id, r -> r.setKostenZuordnung(new KostenZuordnung(gelaender, null)));

        assertThatThrownBy(() -> projektBelegkosten.pruefeLoeschbar(gelaender))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode().value()).isEqualTo(409);
                    assertThat(e.getReason()).isEqualTo("An diesem Projekt hängen noch Kosten aus 1 Beleg. "
                            + "Ordne ihn zuerst einem anderen Projekt oder einer Kostenstelle zu.");
                });

        aendern(id, r -> r.setKostenZuordnung(new KostenZuordnung(null, null)));
        projektBelegkosten.pruefeLoeschbar(gelaender);
    }

    /** Verworfenes und Bareinnahmen lassen sich nicht umordnen; die Meldung verlangt es deshalb auch nicht. */
    @Test
    void projektMitBelegenOhneKosten_meldungVerlangtNichtsUnmoegliches() {
        Long gelaender = projekt("Muster-Geländer");
        Long verworfen = barerBon();
        Long einnahme = barerBon();
        Long zaehlt = barerBon();
        List.of(verworfen, einnahme, zaehlt).forEach(id ->
                aendern(id, r -> r.setKostenZuordnung(new KostenZuordnung(gelaender, null))));
        tx.executeWithoutResult(s -> {
            belegRepository.findById(verworfen).orElseThrow().setStatus(BelegStatus.VERWORFEN);
            belegRepository.findById(einnahme).orElseThrow().setBelegKategorie(BelegKategorie.KASSE_EINNAHME);
        });

        assertThatThrownBy(() -> projektBelegkosten.pruefeLoeschbar(gelaender))
                .hasMessageContaining("Kosten aus 1 Beleg. Ordne ihn zuerst");

        aendern(zaehlt, r -> r.setKostenZuordnung(new KostenZuordnung(null, null)));
        assertThatThrownBy(() -> projektBelegkosten.pruefeLoeschbar(gelaender))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode().value()).isEqualTo(409);
                    assertThat(e.getReason()).isEqualTo("Zu diesem Projekt gehören noch 2 alte Belege, deren Kosten "
                            + "nicht mehr zählen. Damit sie nachvollziehbar bleiben, lässt es sich nicht löschen.");
                });
    }

    @Test
    void stehtDerBelegSchonInDerKette_aendertDieKasseDortDieZuordnung() {
        Long gelaender = projekt("Muster-Geländer");
        Long werkstatt = kostenstelle("Werkstatt");
        Long lieferantId = lieferant("Muster GmbH");
        Long id = rechnungsBeleg(b -> b.setBelegKategorie(BelegKategorie.KASSE_AUSGABE));

        // Das Dokument entsteht im selben Speichern.
        BelegDto.Response antwort = aendern(id, r -> {
            r.setLieferantId(lieferantId);
            r.setKostenZuordnung(new KostenZuordnung(gelaender, null));
        });
        assertThat(antwort.getPlatz()).hasToString("KASSE_UND_RECHNUNGEN");
        zaehltEinmal(gelaender, false);

        aendern(id, r -> r.setKostenZuordnung(new KostenZuordnung(null, werkstatt)));
        assertThat(projektZeilen(gelaender)).isEmpty();
        assertThat(summe(werkstatt, 2026)).isEqualByComparingTo("100.00");

        // Nicht gesendet lässt sie stehen, leer gesendet nimmt sie weg.
        aendern(id, r -> r.setNotiz("ok"));
        assertThat(summe(werkstatt, 2026)).isEqualByComparingTo("100.00");
        assertThat(aendern(id, r -> r.setKostenZuordnung(new KostenZuordnung(null, null))).getZuordnung()).isNull();
        assertThat(summe(werkstatt, 2026)).isEqualByComparingTo("0");
    }

    @Test
    void kostenZuordnung_nurBeiBargeld_undNurEinsVonBeiden() {
        Long gelaender = projekt("Muster-Geländer");
        Long werkstatt = kostenstelle("Werkstatt");
        Long bar = barerBon();
        Long karte = rechnungsBeleg(b -> b.setDokumentTyp(LieferantDokumentTyp.BELEG));

        abgelehnt(karte, new KostenZuordnung(gelaender, null),
                "Projekt oder Kostenstelle wählst du hier nur bei Bargeld.");
        abgelehnt(bar, new KostenZuordnung(gelaender, werkstatt), "Wähl entweder ein Projekt oder eine Kostenstelle.");
        abgelehnt(bar, new KostenZuordnung(Long.MAX_VALUE, null), "Dieses Projekt gibt es nicht mehr. Wähl es neu aus.");
        tx.executeWithoutResult(s -> kostenstellenRepository.findById(werkstatt).orElseThrow().setAktiv(false));
        abgelehnt(bar, new KostenZuordnung(null, werkstatt), "Diese Kostenstelle gibt es nicht mehr. Wähl sie neu aus.");
        tx.executeWithoutResult(s -> assertThat(belegRepository.findById(bar).orElseThrow().getStatus())
                .isEqualTo(BelegStatus.NEU));
    }

    /** Auf mehrere aufgeteilt wird unter Bestellungen; am Projekt steht der Beleg dann mit seinem Anteil. */
    @Test
    void aufgeteilterBon_stehtAmProjekt_dieDateiNurMitBelegrecht() {
        Long gelaender = projekt("Muster-Geländer");
        Long werkstatt = kostenstelle("Werkstatt");
        Long id = barerBon();
        aendern(id, r -> { });
        tx.executeWithoutResult(s -> belegkosten.ordneZu(id, List.of(anteil(gelaender, null, 60),
                anteil(null, werkstatt, 40)), null));

        ProjektEingangsrechnungDto ohneRecht = projektZeile(gelaender);
        assertThat(ohneRecht.belegId).isEqualTo(id);
        assertThat(ohneRecht.dokumentId).isNull();
        assertThat(ohneRecht.berechneterBetrag).isEqualByComparingTo("60.00");
        assertThat(ohneRecht.alleZuordnungen).hasSize(2);
        assertThat(ohneRecht.pdfUrl).isNull();

        doReturn(true).when(zugriff).darfSehen(any());
        assertThat(projektZeile(gelaender).pdfUrl).isEqualTo("/api/buchhaltung/belege/" + id + "/datei");
        assertThat(aendern(id, r -> r.setNotiz("ok")).getZuordnung())
                .returns(2, BelegDto.Zuordnung::anzahl).returns(null, BelegDto.Zuordnung::projektId);
    }

    // ---------- (d) Ohne Zuordnung: jeder Beleg genau einmal, als Beleg oder in der Kette ----------

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void nichtZugeordnet_jederBelegGenauEinmal(boolean geprueft) {
        Long lieferantId = lieferant("Muster GmbH");
        List<Long> alle = new ArrayList<>();
        int nummer = 0;
        for (LieferantDokumentTyp art : new LieferantDokumentTyp[] {null, LieferantDokumentTyp.SONSTIG,
                LieferantDokumentTyp.BELEG, LieferantDokumentTyp.RECHNUNG, LieferantDokumentTyp.GUTSCHRIFT}) {
            for (BelegKategorie kategorie : List.of(BelegKategorie.KASSE_AUSGABE, BelegKategorie.BANK,
                    BelegKategorie.UNZUGEORDNET)) {
                for (Long von : new Long[] {null, lieferantId}) {
                    String belegnummer = "X-" + nummer++;
                    Long id = rechnungsBeleg(b -> {
                        b.setDokumentTyp(art);
                        b.setBelegKategorie(kategorie);
                        b.setBelegNummer(belegnummer);
                    });
                    Consumer<BelegDto.UpdateRequest> angaben = r -> r.setLieferantId(von);
                    if (geprueft) {
                        aendern(id, angaben);
                    } else {
                        speichern(id, angaben);
                    }
                    alle.add(id);
                }
            }
        }

        List<Long> alsBeleg = offeneBelege();
        List<Long> inDerKette = tx.execute(s -> dokumentRepository.findAll().stream()
                .filter(d -> d.getProjektAnteile().isEmpty()).map(LieferantDokument::getBeleg).map(Beleg::getId).toList());

        // Ungeprüfte Rechnungen warten noch unter Belege, bis dahin gibt es dort nichts zuzuordnen.
        List<Long> wartet = tx.execute(s -> belegRepository.findAll().stream()
                .filter(BelegPlatz::istUngepruefteRechnung).map(Beleg::getId).toList());
        assertThat(Stream.of(alsBeleg, inDerKette, wartet).flatMap(List::stream))
                .containsExactlyInAnyOrderElementsOf(alle);
        assertThat(wartet.isEmpty()).isEqualTo(geprueft);
        assertThat(inDerKette.isEmpty()).isEqualTo(!geprueft);
    }

    // ---------- Zähler ----------

    @Test
    void zaehlerTrenntBarRechnungenUndBons() {
        barerBon();
        rechnungVom(lieferant("Muster GmbH"));
        rechnungsBeleg(b -> b.setDokumentTyp(LieferantDokumentTyp.BELEG));
        rechnungsBeleg(b -> b.setDokumentTyp(LieferantDokumentTyp.BELEG));

        assertThat(liste.anzahlEingang()).returns(1L, BelegDto.AnzahlEingang::bar)
                .returns(1L, BelegDto.AnzahlEingang::rechnungen).returns(2L, BelegDto.AnzahlEingang::bons)
                .satisfies(a -> assertThat(a.barSumme()).isEqualByComparingTo("119.00"));
        // Derselbe Monat im Abschluss: vier ungeprüft, davon einer bar.
        LocalDate von = LocalDate.of(2026, 6, 1);
        assertThat(belegRepository.countUngeprueftImZeitraum(von, von.plusDays(29))).isEqualTo(4);
        assertThat(belegRepository.countUngeprueftBarImZeitraum(von, von.plusDays(29))).isEqualTo(1);
    }

    private Long rechnungVom(Long lieferantId) {
        return rechnungsBeleg(b -> b.setLieferant(lieferantenRepository.findById(lieferantId).orElseThrow()));
    }

    private Long barerBon() {
        return rechnungsBeleg(b -> {
            b.setDokumentTyp(LieferantDokumentTyp.BELEG);
            b.setBelegKategorie(BelegKategorie.KASSE_AUSGABE);
        });
    }

    private Long projekt(String name) {
        return tx.execute(s -> {
            Projekt projekt = new Projekt();
            projekt.setBauvorhaben(name);
            projekt.setAuftragsnummer("2026/06/0001");
            projekt.setBruttoPreis(BigDecimal.ONE);
            projekt.setAnlegedatum(LocalDate.of(2026, 6, 1));
            em.persist(projekt);
            return projekt.getId();
        });
    }

    private static ProjektAnteil anteil(Long projektId, Long kostenstelleId, int prozent) {
        ProjektAnteil anteil = new ProjektAnteil();
        anteil.projektId = projektId;
        anteil.kostenstelleId = kostenstelleId;
        anteil.prozentanteil = BigDecimal.valueOf(prozent);
        return anteil;
    }

    private List<String> ansichtenMit(Long belegId) {
        return Stream.of("bar", "rechnungen", "bons", "kassenbons")
                .filter(a -> liste.seite(a, null, 0, 100).eintraege().stream().anyMatch(b -> b.getId().equals(belegId)))
                .toList();
    }

    private List<Long> offeneBelege() {
        return belegkosten.offene(0, 100, null).eintraege().stream().map(z -> z.id).toList();
    }

    private List<ZuordnungDto> zuordnungen(Long belegId) {
        return tx.execute(s -> belegkosten.zuordnungen(belegId));
    }

    /** Was Nachkalkulation und Projektseite lesen: Zeilen aus Lieferanten-Dokumenten und aus Belegen. */
    private List<LieferantenanteilZeile> projektZeilen(Long projektId) {
        return tx.execute(s -> Stream.concat(dokumentAnteile.findLieferantenanteileJeProjekt(List.of(projektId)).stream(),
                belegAnteile.findBeleganteileJeProjekt(List.of(projektId)).stream()).toList());
    }

    private void zaehltEinmal(Long projektId, boolean amBeleg) {
        assertThat(projektZeilen(projektId)).singleElement().satisfies(z -> {
            assertThat(z.belegId() != null).isEqualTo(amBeleg);
            assertThat(z.prozent()).isEqualTo(100);
            assertThat(z.gespeicherterBetrag()).isEqualByComparingTo("119.00");
            assertThat(z.betragNetto()).isEqualByComparingTo("100.00");
        });
        assertThat(projektBelegkosten.zeilen(projektId, null, null)).hasSize(amBeleg ? 1 : 0);
        assertThat(offeneBelege()).isEmpty();
    }

    private ProjektEingangsrechnungDto projektZeile(Long projektId) {
        return projektBelegkosten.zeilen(projektId, null, null).getFirst();
    }

    private void abgelehnt(Long belegId, KostenZuordnung zuordnung, String meldung) {
        assertThatThrownBy(() -> aendern(belegId, r -> r.setKostenZuordnung(zuordnung)))
                .isInstanceOf(IllegalArgumentException.class).hasMessage(meldung);
    }
}
