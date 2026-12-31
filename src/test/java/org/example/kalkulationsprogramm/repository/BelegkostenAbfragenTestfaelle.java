package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegAufteilungsModus;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.BelegKiAnalyseStatus;
import org.example.kalkulationsprogramm.domain.BelegKostenstellenAnteil;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.KostenstellenTyp;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;

/**
 * Abfragen rund um „Kosten zuordnen“, den Nachlauf und die Vorschläge. Dieselben Fälle laufen auf H2
 * ({@link BelegkostenAbfragenTest}) und gegen PostgreSQL ({@link DatenbankKompatibilitaetBelegkostenAbfragenTest}).
 * Jeder Lauf hat eine eigene Kennung in den Nummern, damit vorhandene Daten nicht stören.
 */
@Transactional
abstract class BelegkostenAbfragenTestfaelle {

    @Autowired BelegRepository belege;
    @Autowired BelegKostenstellenAnteilRepository belegAnteile;
    @Autowired LieferantDokumentProjektAnteilRepository dokumentAnteile;
    @Autowired EntityManager em;

    private final String kennung = UUID.randomUUID().toString().substring(0, 8);
    private Lieferanten muster;
    private Kostenstelle fuhrpark;

    @BeforeEach
    void grunddaten() {
        muster = new Lieferanten();
        muster.setLieferantenname("Muster GmbH " + kennung);
        em.persist(muster);
        fuhrpark = kostenstelle("Fuhrpark", true);
    }

    // ---------- Kosten zuordnen ----------

    @Test
    void offen_istNurWasKostenHatUndNirgendsZugeordnetIst() {
        beleg("OFFEN");
        beleg("KARTENBON").setDokumentTyp(LieferantDokumentTyp.BELEG);
        Beleg geprueft = beleg("MIT-LIEFERANT");
        geprueft.setLieferant(muster);
        geprueft.setStatus(BelegStatus.VALIDIERT);
        // Eine ungeprüfte Rechnung bekommt ihre Kosten erst, wenn sie in der Kette steht.
        beleg("UNGEPRUEFT").setLieferant(muster);
        beleg("UNGEPRUEFTE-RECHNUNG").setDokumentTyp(LieferantDokumentTyp.RECHNUNG);
        beleg("EINNAHME").setBelegKategorie(BelegKategorie.KASSE_EINNAHME);
        beleg("DIREKT").setKostenstelle(fuhrpark);
        anteil(beleg("AUFGETEILT"));
        dokument(beleg("ALS-LIEFERSCHEIN"), LieferantDokumentTyp.LIEFERSCHEIN, "LS-1");
        beleg("VERWORFEN").setStatus(BelegStatus.VERWORFEN);
        beleg("PRIVAT").setBelegKategorie(BelegKategorie.PRIVATENTNAHME);
        beleg("UMBUCHUNG").setIstUmbuchung(true);
        beleg("STORNIERT").setStorniertDurchBelegId(1L);
        beleg("STORNO").setStornoFuerBelegId(1L);

        assertThat(offen(kennung)).containsExactlyInAnyOrder("OFFEN", "KARTENBON", "MIT-LIEFERANT");
    }

    @Test
    void offen_ohneDoppel_auchBeiAndererSchreibweiseUndZuLangerNummer() {
        dokument(null, LieferantDokumentTyp.RECHNUNG, (kennung + "-re-7").toLowerCase());
        String lang = kennung + "-" + "9".repeat(60);
        dokument(null, LieferantDokumentTyp.RECHNUNG, lang.substring(0, 50));
        Beleg doppel = beleg("RE-7");
        doppel.setBelegNummer(" " + (kennung + "-RE-7").toUpperCase() + " ");
        doppel.setLieferant(muster);
        doppel.setStatus(BelegStatus.VALIDIERT);
        Beleg zuLang = beleg("LANG");
        zuLang.setBelegNummer(lang);
        zuLang.setLieferant(muster);
        zuLang.setStatus(BelegStatus.VALIDIERT);
        // Dieselbe Nummer ohne oder bei einem anderen Lieferanten ist kein Doppel.
        beleg("RE-7");
        Beleg ohneNummer = beleg("OHNE");
        ohneNummer.setBelegNummer(null);
        ohneNummer.setBeschreibung(kennung + "-OHNE");
        ohneNummer.setLieferant(muster);
        ohneNummer.setStatus(BelegStatus.VALIDIERT);

        assertThat(seite(kennung, 0, 20).getContent()).hasSize(2).doesNotContain(doppel, zuLang);
    }

    /** Ein Doppel hat auch die gleiche Art und den gleichen Betrag, ohne Betrag das gleiche Datum. */
    @Test
    void offen_doppelNurBeiGleicherArtUndGleichemBetrag() {
        betrag(dokument(null, LieferantDokumentTyp.RECHNUNG, kennung + "-GLEICH"), "119.00");
        betrag(dokument(null, LieferantDokumentTyp.RECHNUNG, kennung + "-BETRAG"), "50.00");
        betrag(dokument(null, LieferantDokumentTyp.LIEFERSCHEIN, kennung + "-ART"), "119.00");
        betrag(dokument(null, LieferantDokumentTyp.GUTSCHRIFT, kennung + "-GUTSCHRIFT"), "-119.00");
        dokument(null, LieferantDokumentTyp.LIEFERSCHEIN, kennung + "-DATUM");
        dokument(null, LieferantDokumentTyp.LIEFERSCHEIN, kennung + "-ANDERES-DATUM");
        for (String nummer : List.of("GLEICH", "BETRAG", "ART")) {
            mitBetrag(nummer, null);
        }
        mitBetrag("GUTSCHRIFT", LieferantDokumentTyp.GUTSCHRIFT);
        mitBetrag("DATUM", LieferantDokumentTyp.LIEFERSCHEIN);
        mitBetrag("ANDERES-DATUM", LieferantDokumentTyp.LIEFERSCHEIN).setBelegDatum(LocalDate.of(2026, 6, 9));

        assertThat(offen(kennung)).containsExactlyInAnyOrder("BETRAG", "ART", "ANDERES-DATUM");
    }

    @Test
    void offen_doppelBeimMischbonNachFirmenanteilOderVollemBetrag() {
        betrag(dokument(null, LieferantDokumentTyp.RECHNUNG, kennung + "-MISCH"), "40.00");
        betrag(dokument(null, LieferantDokumentTyp.RECHNUNG, kennung + "-OHNE-ANTEIL"), "119.00");
        Beleg misch = mitBetrag("MISCH", null);
        misch.setAufteilungsModus(BelegAufteilungsModus.TEILWEISE);
        misch.setBetragFirmaBrutto(new BigDecimal("40.00"));
        mitBetrag("OHNE-ANTEIL", null).setAufteilungsModus(BelegAufteilungsModus.TEILWEISE);
        for (String nummer : List.of("VOLL", "WEDER-NOCH")) {
            Beleg b = mitBetrag(nummer, null);
            b.setAufteilungsModus(BelegAufteilungsModus.TEILWEISE);
            b.setBetragFirmaBrutto(new BigDecimal("40.00"));
        }
        betrag(dokument(null, LieferantDokumentTyp.RECHNUNG, kennung + "-VOLL"), "119.00");
        betrag(dokument(null, LieferantDokumentTyp.RECHNUNG, kennung + "-WEDER-NOCH"), "79.00");

        assertThat(offen(kennung)).containsExactly("WEDER-NOCH");
    }

    // ---------- Sperre beim Ändern ----------

    @Test
    void zumAendernGesperrt_liefertDenBeleg() {
        Beleg b = beleg("SPERRE");
        em.flush();

        assertThat(belege.findByIdZumAendern(b.getId())).containsSame(b);
        assertThat(belege.findByIdZumAendern(-1L)).isEmpty();
    }

    @Test
    void offen_neuesteZuerst_seitenweise() {
        beleg("A").setBelegDatum(LocalDate.of(2026, 1, 1));
        beleg("B").setBelegDatum(LocalDate.of(2026, 3, 1));
        beleg("OHNE-DATUM").setBelegDatum(null);

        assertThat(offen(kennung)).containsExactly("B", "A", "OHNE-DATUM");
        Page<Beleg> zweite = seite(kennung, 1, 2);
        assertThat(zweite.getTotalElements()).isEqualTo(3);
        assertThat(zweite.getContent()).hasSize(1);
    }

    @Test
    void suche_nummerBeschreibungDateiname_sonderzeichenSindWoertlich() {
        beleg("NUMMER");
        beleg("X1").setBeschreibung("Parkschein 100% " + kennung);
        beleg("X2").setOriginalDateiname("tank_" + kennung + ".jpg");
        beleg("X3").setOriginalDateiname("tankx" + kennung + ".jpg");

        assertThat(offen("NUMMER")).contains("NUMMER");
        assertThat(offen("100% " + kennung)).containsExactly("X1");
        assertThat(offen("tank_" + kennung)).containsExactly("X2");
        assertThat(offen("' OR 1=1 --" + kennung)).isEmpty();
        assertThat(seite(null, 0, 1).getTotalElements()).isGreaterThanOrEqualTo(4);
    }

    // ---------- Nachlauf ----------

    @Test
    void nachlauf_findetNurAlteMitLieferantOhneZuordnung_blockweise() {
        Beleg erster = beleg("1");
        Beleg zweiter = beleg("2");
        Beleg laeuft = beleg("3");
        laeuft.setKiAnalyseStatus(BelegKiAnalyseStatus.PENDING);
        Beleg einnahme = beleg("4");
        einnahme.setBelegKategorie(BelegKategorie.KASSE_EINNAHME);
        Beleg zugeordnet = beleg("5");
        zugeordnet.setKostenstelle(fuhrpark);
        Beleg bon = beleg("6");
        bon.setDokumentTyp(LieferantDokumentTyp.BELEG);
        Beleg ungeprueft = beleg("7");
        List.of(erster, zweiter, laeuft, einnahme, zugeordnet, bon, ungeprueft).forEach(b -> b.setLieferant(muster));
        List.of(erster, zweiter, laeuft, einnahme, zugeordnet, bon).forEach(b -> b.setStatus(BelegStatus.VALIDIERT));
        beleg("OHNE");
        em.flush();

        long vor = erster.getId() - 1;
        long bis = belege.findeHoechsteId();
        assertThat(bis).isGreaterThan(ungeprueft.getId());
        assertThat(belege.findIdsMitLieferantOhneDokument(vor, bis, PageRequest.of(0, 200)))
                .containsExactly(erster.getId(), zweiter.getId());
        assertThat(belege.findIdsMitLieferantOhneDokument(vor, bis, PageRequest.of(0, 1)))
                .containsExactly(erster.getId());
        assertThat(belege.findIdsMitLieferantOhneDokument(vor, erster.getId(), PageRequest.of(0, 200)))
                .containsExactly(erster.getId());
    }

    // ---------- Vorschläge ----------

    @Test
    void haeufigsteKostenstelle_ausBelegAufteilungUndDokument_nurAktiveUndNeue() {
        Kostenstelle alt = kostenstelle("Stillgelegt", false);
        for (String nummer : List.of("1", "2")) {
            Beleg b = beleg(nummer);
            b.setLieferant(muster);
            b.setKostenstelle(fuhrpark);
        }
        Beleg stillgelegt = beleg("3");
        stillgelegt.setLieferant(muster);
        stillgelegt.setKostenstelle(alt);
        Beleg zuAlt = beleg("4");
        zuAlt.setLieferant(muster);
        zuAlt.setKostenstelle(fuhrpark);
        zuAlt.setBelegDatum(LocalDate.of(2020, 1, 1));
        Beleg aufgeteilt = beleg("5");
        aufgeteilt.setLieferant(muster);
        anteil(aufgeteilt);
        amDokument(dokument(null, LieferantDokumentTyp.RECHNUNG, "D-1"));
        em.flush();

        var ids = List.of(muster.getId());
        LocalDate ab = LocalDate.of(2025, 1, 1);
        assertThat(belege.zaehleKostenstellenJeLieferant(ids, ab)).singleElement().satisfies(h -> {
            assertThat(h.lieferantId()).isEqualTo(muster.getId());
            assertThat(h.kostenstelleId()).isEqualTo(fuhrpark.getId());
            assertThat(h.anzahl()).isEqualTo(2);
            assertThat(h.zuletzt()).isEqualTo(LocalDate.of(2026, 6, 10));
        });
        assertThat(belegAnteile.zaehleKostenstellenJeLieferant(ids, ab)).singleElement()
                .satisfies(h -> assertThat(h.anzahl()).isEqualTo(1));
        assertThat(dokumentAnteile.zaehleKostenstellenJeLieferant(ids, ab)).singleElement()
                .satisfies(h -> assertThat(h.kostenstelleId()).isEqualTo(fuhrpark.getId()));
    }

    @Test
    void aehnlicheBelege_kostenstelleKommtVomBelegOderVomDokument() {
        Beleg direkt = beleg("1");
        direkt.setLieferant(muster);
        direkt.setKostenstelle(fuhrpark);
        Beleg inDerKette = beleg("2");
        inDerKette.setLieferant(muster);
        inDerKette.setBelegDatum(LocalDate.of(2026, 7, 1));
        amDokument(dokument(inDerKette, LieferantDokumentTyp.RECHNUNG, "D-2"));
        Beleg offen = beleg("3");
        offen.setLieferant(muster);
        em.flush();

        assertThat(belege.findAehnlicheBelegeByLieferant(muster.getId(), offen.getId(), PageRequest.of(0, 10)))
                .extracting(AehnlicherBeleg::belegId, AehnlicherBeleg::kostenstelleId)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(inDerKette.getId(), fuhrpark.getId()),
                        org.assertj.core.groups.Tuple.tuple(direkt.getId(), fuhrpark.getId()));
    }

    // ---------- Hilfen ----------

    /** Vor dem Löschen eines Projekts: Umordnen lässt sich nur, was noch Kosten trägt. */
    @Test
    void belegeAmProjekt_gesamtUndMitKosten() {
        Projekt projekt = projekt();
        amProjekt(beleg("zaehlt"), projekt);
        Beleg verworfen = beleg("verworfen");
        verworfen.setStatus(BelegStatus.VERWORFEN);
        amProjekt(verworfen, projekt);
        Beleg einnahme = beleg("einnahme");
        einnahme.setBelegKategorie(BelegKategorie.KASSE_EINNAHME);
        amProjekt(einnahme, projekt);
        em.flush();

        assertThat(belegAnteile.zaehleBelegeAmProjekt(projekt.getId())).isEqualTo(3);
        assertThat(belegAnteile.zaehleBelegeMitKostenAmProjekt(projekt.getId())).isEqualTo(1);
    }

    /** Erst nach dem Prüfen steht fest, was eine Rechnung kostet; Kassenbons zählen gleich. */
    @Test
    void kostenAmProjekt_ohneUngepruefteRechnungen() {
        Projekt projekt = projekt();
        Beleg bon = beleg("bon");
        bon.setDokumentTyp(LieferantDokumentTyp.BELEG);
        Beleg ohneArt = beleg("ohne-art");
        Beleg geprueft = mitBetrag("geprueft", LieferantDokumentTyp.RECHNUNG);
        Beleg lieferschein = beleg("lieferschein");
        lieferschein.setDokumentTyp(LieferantDokumentTyp.LIEFERSCHEIN);
        Beleg rechnung = beleg("rechnung");
        rechnung.setDokumentTyp(LieferantDokumentTyp.RECHNUNG);
        Beleg gutschrift = beleg("gutschrift");
        gutschrift.setDokumentTyp(LieferantDokumentTyp.GUTSCHRIFT);
        Beleg mitLieferant = beleg("mit-lieferant");
        mitLieferant.setLieferant(muster);
        for (Beleg b : List.of(bon, ohneArt, geprueft, lieferschein, rechnung, gutschrift, mitLieferant)) {
            amProjekt(b, projekt);
        }
        em.flush();

        Long[] zaehlen = {bon.getId(), ohneArt.getId(), geprueft.getId(), lieferschein.getId()};
        assertThat(belegAnteile.findBeleganteileJeProjekt(List.of(projekt.getId())))
                .extracting(LieferantenanteilZeile::belegId).containsExactlyInAnyOrder(zaehlen);
        assertThat(belegAnteile.findZuProjekt(projekt.getId()))
                .extracting(a -> a.getBeleg().getId()).containsExactlyInAnyOrder(zaehlen);
        // Die Zuordnung selbst bleibt: Vor dem Löschen des Projekts muss auch sie weg.
        assertThat(belegAnteile.zaehleBelegeMitKostenAmProjekt(projekt.getId())).isEqualTo(7);
    }

    // ---------- Monatsabschluss ----------

    /** Eine Rechnung aus einem schon abgeschlossenen Monat nimmt der nächste Abschluss mit, Bargeld hält ihn auf. */
    @Test
    void abschluss_nimmtNachgereichtesMit_nurNichtBares() {
        LocalDate von = LocalDate.of(2026, 7, 1);
        LocalDate bis = LocalDate.of(2026, 7, 31);
        long vorher = belege.countNichtFestgeschriebenVor(von);
        Beleg nachgereicht = mitBetrag("nachgereicht", LieferantDokumentTyp.RECHNUNG);
        nachgereicht.setBelegKategorie(BelegKategorie.BANK);
        Beleg fest = mitBetrag("fest", LieferantDokumentTyp.RECHNUNG);
        fest.setFestgeschrieben(true);
        Beleg bar = mitBetrag("bar", LieferantDokumentTyp.BELEG);
        bar.setBelegKategorie(BelegKategorie.KASSE_AUSGABE);
        beleg("ungeprueft");
        Beleg imJuli = mitBetrag("juli", LieferantDokumentTyp.BELEG);
        imJuli.setBelegKategorie(BelegKategorie.KASSE_AUSGABE);
        imJuli.setBelegDatum(von);
        Beleg imAugust = mitBetrag("august", LieferantDokumentTyp.RECHNUNG);
        imAugust.setBelegDatum(LocalDate.of(2026, 8, 1));
        em.flush();

        assertThat(belege.findFestzuschreibendeImZeitraum(von, bis)).filteredOn(b -> b.getBelegNummer()
                .startsWith(kennung)).containsExactly(nachgereicht, imJuli);
        assertThat(belege.countNichtFestgeschriebenVor(von)).isEqualTo(vorher + 1);
    }

    private Projekt projekt() {
        Projekt projekt = new Projekt();
        projekt.setBauvorhaben("Muster-Geländer");
        projekt.setAuftragsnummer("T-" + kennung);
        projekt.setAnlegedatum(LocalDate.of(2026, 6, 1));
        projekt.setBruttoPreis(BigDecimal.TEN);
        projekt.setBezahlt(false);
        em.persist(projekt);
        return projekt;
    }

    private void amProjekt(Beleg beleg, Projekt projekt) {
        BelegKostenstellenAnteil a = new BelegKostenstellenAnteil();
        a.setBeleg(beleg);
        a.setProjekt(projekt);
        a.setProzent(100);
        em.persist(a);
    }

    /** Nummern der Treffer ohne die Kennung. */
    private List<String> offen(String suche) {
        return seite(suche, 0, 50).getContent().stream().filter(b -> b.getBelegNummer().startsWith(kennung))
                .map(b -> b.getBelegNummer().substring(kennung.length() + 1)).toList();
    }

    private Page<Beleg> seite(String suche, int seite, int groesse) {
        em.flush();
        String muster = suche == null ? null : "%" + suche.toLowerCase().replace("\\", "\\\\")
                .replace("%", "\\%").replace("_", "\\_") + "%";
        return belege.findeOhneKostenzuordnung(muster, PageRequest.of(seite, groesse));
    }

    private Beleg beleg(String nummer) {
        Beleg b = new Beleg();
        b.setBelegNummer(kennung + "-" + nummer);
        b.setBelegDatum(LocalDate.of(2026, 6, 10));
        b.setBetragNetto(new BigDecimal("100.00"));
        b.setKiAnalyseStatus(BelegKiAnalyseStatus.DONE);
        b.setOriginalDateiname("scan.jpg");
        b.setGespeicherterDateiname(UUID.randomUUID() + ".jpg");
        b.setMimeType("image/jpeg");
        b.setUploadDatum(LocalDateTime.of(2026, 6, 12, 9, 0));
        em.persist(b);
        return b;
    }

    /** Geprüfter Beleg beim Musterlieferanten über 119 Euro brutto. */
    private Beleg mitBetrag(String nummer, LieferantDokumentTyp art) {
        Beleg b = beleg(nummer);
        b.setLieferant(muster);
        b.setStatus(BelegStatus.VALIDIERT);
        b.setDokumentTyp(art);
        b.setBetragBrutto(new BigDecimal("119.00"));
        return b;
    }

    private void betrag(LieferantDokument dokument, String brutto) {
        em.flush();
        em.find(LieferantGeschaeftsdokument.class, dokument.getId()).setBetragBrutto(new BigDecimal(brutto));
    }

    private Kostenstelle kostenstelle(String name, boolean aktiv) {
        Kostenstelle k = new Kostenstelle();
        k.setBezeichnung(name + " " + kennung);
        k.setTyp(KostenstellenTyp.GEMEINKOSTEN);
        k.setAktiv(aktiv);
        em.persist(k);
        return k;
    }

    private void anteil(Beleg beleg) {
        BelegKostenstellenAnteil a = new BelegKostenstellenAnteil();
        a.setBeleg(beleg);
        a.setKostenstelle(fuhrpark);
        a.setProzent(50);
        em.persist(a);
    }

    private LieferantDokument dokument(Beleg beleg, LieferantDokumentTyp typ, String nummer) {
        LieferantDokument d = new LieferantDokument();
        d.setLieferant(muster);
        d.setTyp(typ);
        d.setBeleg(beleg);
        em.persist(d);
        LieferantGeschaeftsdokument g = new LieferantGeschaeftsdokument();
        g.setDokument(d);
        g.setDokumentNummer(nummer);
        g.setDokumentDatum(LocalDate.of(2026, 6, 10));
        em.persist(g);
        return d;
    }

    private void amDokument(LieferantDokument dokument) {
        LieferantDokumentProjektAnteil a = new LieferantDokumentProjektAnteil();
        a.setDokument(dokument);
        a.setKostenstelle(fuhrpark);
        a.setProzent(100);
        em.persist(a);
    }
}
