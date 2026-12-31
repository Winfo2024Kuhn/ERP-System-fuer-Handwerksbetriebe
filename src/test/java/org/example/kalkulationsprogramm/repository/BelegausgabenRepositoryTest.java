package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.function.Consumer;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegAufteilungsModus;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.Sachkonto;
import org.example.kalkulationsprogramm.domain.SachkontoTyp;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import jakarta.persistence.EntityManager;

/**
 * Welche Belege in der Erfolgsanalyse als „Kassenbons & Barausgaben“ zählen, je Regel mit echten Zeilen. Ausgangspunkt
 * ist immer derselbe Tankbon: 80,00 € netto, 95,20 € brutto, geprüft, März 2026.
 */
@DataJpaTest(showSql = false)
class BelegausgabenRepositoryTest {

    private static final LocalDate TAG = LocalDate.of(2026, 3, 15);

    @Autowired private EntityManager em;
    @Autowired private BelegausgabenRepository belegausgaben;

    // ---------- Was zählt ----------

    @Test
    void geprueterBonOhneRechnungZaehlt() {
        bon(b -> { });

        List<BelegausgabenJeMonat> zeilen = jahr(2026);

        assertThat(zeilen).hasSize(1);
        assertThat(zeilen.getFirst().monat()).isEqualTo(3);
        assertThat(zeilen.getFirst().netto()).isEqualByComparingTo("80.00");
        assertThat(zeilen.getFirst().brutto()).isEqualByComparingTo("95.20");
    }

    @ParameterizedTest
    @EnumSource(value = BelegStatus.class, names = "VALIDIERT", mode = EnumSource.Mode.EXCLUDE)
    void ungepruefterOderVerworfenerBonZaehltNicht(BelegStatus status) {
        bon(b -> b.setStatus(status));

        zaehltNicht();
    }

    @ParameterizedTest
    @CsvSource({"KASSE_AUSGABE, true", "BANK, true", "KREDITKARTE, true", "SONSTIGER_BELEG, true",
            "UNZUGEORDNET, true", "KASSE_EINNAHME, false", "PRIVATENTNAHME, false", "PRIVATEINLAGE, false"})
    void nurAusgabenDerFirmaZaehlen(BelegKategorie kategorie, boolean zaehlt) {
        bon(b -> b.setBelegKategorie(kategorie));

        pruefe(zaehlt);
    }

    @Test
    void stornoUndStornierterBelegZaehlenBeideNicht() {
        Beleg original = bon(b -> { });
        Beleg storno = bon(b -> {
            b.setStornoFuerBelegId(original.getId());
            b.setBelegDatum(TAG.plusMonths(1));
        });
        original.setStorniertDurchBelegId(storno.getId());

        zaehltNicht();
    }

    @Test
    void umbuchungZaehltNicht() {
        bon(b -> b.setIstUmbuchung(true));

        zaehltNicht();
    }

    // ---------- Zahlstand ----------

    /** Wie beim Einkauf zählt Offenes nicht. Ohne Wahl (alle Belege vor V492) gilt der Beleg als bezahlt. */
    @ParameterizedTest
    @CsvSource(nullValues = "-", value = {"-, true", "true, true", "false, false"})
    void rechnungOhneLieferantZaehltNurWennSieNichtOffenIst(Boolean bezahlt, boolean zaehlt) {
        bon(b -> {
            b.setDokumentTyp(LieferantDokumentTyp.RECHNUNG);
            b.setBelegKategorie(BelegKategorie.BANK);
            b.setBezahlt(bezahlt);
        });

        pruefe(zaehlt);
    }

    @ParameterizedTest
    @CsvSource(nullValues = "-", value = {"RECHNUNG, KASSE_AUSGABE", "BELEG, BANK", "-, KREDITKARTE"})
    void baresUndKassenbonsSindImmerBezahlt(LieferantDokumentTyp art, BelegKategorie kategorie) {
        bon(b -> {
            b.setDokumentTyp(art);
            b.setBelegKategorie(kategorie);
            b.setBezahlt(false);
        });

        pruefe(true);
    }

    // ---------- Konto ----------

    @ParameterizedTest
    @CsvSource({"4120, KASSE_AUSGABE", "4120, BANK", "4130, KASSE_AUSGABE", "4130, BANK", "4140, KASSE_AUSGABE",
            "4140, BANK", "4150, KASSE_AUSGABE", "4150, BANK"})
    void lohnkontenZaehlenNie(String nummer, BelegKategorie kategorie) {
        bon(b -> {
            b.setBelegKategorie(kategorie);
            b.setSachkonto(konto(nummer, SachkontoTyp.AUFWAND));
        });

        zaehltNicht();
    }

    @ParameterizedTest
    @EnumSource(SachkontoTyp.class)
    void nurAufwandskontenZaehlen(SachkontoTyp typ) {
        bon(b -> b.setSachkonto(konto("4530", typ)));

        pruefe(typ == SachkontoTyp.AUFWAND);
    }

    /** Selbst angelegte Konten haben oft keine Nummer; ein Vergleich mit NULL darf den Bon nicht verschlucken. */
    @ParameterizedTest
    @ValueSource(strings = {"KASSE_AUSGABE", "BANK"})
    void aufwandskontoOhneNummerZaehlt(BelegKategorie kategorie) {
        bon(b -> {
            b.setBelegKategorie(kategorie);
            b.setSachkonto(konto(null, SachkontoTyp.AUFWAND));
        });

        pruefe(true);
    }

    // ---------- Keine Doppelzählung mit dem Einkauf ----------

    @ParameterizedTest
    @CsvSource({"RECHNUNG, false", "GUTSCHRIFT, false", "SONSTIG, true", "BELEG, true", "LIEFERSCHEIN, true"})
    void dokumentAmBelegSchliesstNurAlsRechnungOderGutschriftAus(LieferantDokumentTyp typ, boolean zaehlt) {
        Lieferanten lieferant = lieferant("Muster GmbH");
        Beleg beleg = bon(b -> b.setLieferant(lieferant));
        dokument(lieferant, typ, null, null).setBeleg(beleg);

        pruefe(zaehlt);
    }

    /** Dieselbe Rechnung kam per E-Mail, ohne Verknüpfung zum Bon. SONSTIG und BELEG zählt der Einkauf nicht. */
    @ParameterizedTest
    @CsvSource({"RECHNUNG, false", "SONSTIG, true", "BELEG, true"})
    void gleichesPapierOhneVerknuepfungSchliesstNurAlsRechnungAus(LieferantDokumentTyp typ, boolean zaehlt) {
        Lieferanten lieferant = lieferant("Muster GmbH");
        bon(b -> {
            b.setLieferant(lieferant);
            b.setBelegNummer(" re-1 ");
        });
        dokument(lieferant, typ, "RE-1", "95.20");

        pruefe(zaehlt);
    }

    /** Für den Beleg gelten Gutschrift und Rechnung mit gleicher Nummer als verschiedene Papiere. */
    @ParameterizedTest
    @CsvSource({"GUTSCHRIFT, false", "RECHNUNG, true"})
    void gleicheGutschriftOhneVerknuepfungSchliesstAus(LieferantDokumentTyp amLieferanten, boolean zaehlt) {
        Lieferanten lieferant = lieferant("Muster GmbH");
        bon(b -> {
            b.setLieferant(lieferant);
            b.setBelegNummer("GS-1");
            b.setDokumentTyp(LieferantDokumentTyp.GUTSCHRIFT);
        });
        dokument(lieferant, amLieferanten, "GS-1", "-95.20");

        if (zaehlt) {
            summen("-80.00", "-95.20");
        } else {
            zaehltNicht();
        }
    }

    /** Fehlt ein Betrag, entscheidet das Datum, ob es dasselbe Papier ist. */
    @ParameterizedTest
    @CsvSource({"0, false", "1, true"})
    void ohneBetragEntscheidetDasDatum(int tageSpaeter, boolean zaehlt) {
        Lieferanten lieferant = lieferant("Muster GmbH");
        bon(b -> {
            b.setLieferant(lieferant);
            b.setBelegNummer("RE-1");
        });
        dokument(lieferant, LieferantDokumentTyp.RECHNUNG, "RE-1", null)
                .getGeschaeftsdaten().setDokumentDatum(TAG.plusDays(tageSpaeter));

        pruefe(zaehlt);
    }

    @ParameterizedTest
    @CsvSource({"RE-2, 95.20, Muster GmbH", "RE-1, 50.00, Muster GmbH", "RE-1, 95.20, Beispiel AG"})
    void anderesPapierSchliesstNichtAus(String nummer, String brutto, String von) {
        Lieferanten lieferant = lieferant("Muster GmbH");
        Lieferanten absender = "Muster GmbH".equals(von) ? lieferant : lieferant(von);
        bon(b -> {
            b.setLieferant(lieferant);
            b.setBelegNummer("RE-1");
        });
        dokument(absender, LieferantDokumentTyp.RECHNUNG, nummer, brutto);

        pruefe(true);
    }

    // ---------- Papiere ohne Zahlung ----------

    @ParameterizedTest
    @CsvSource({"ANGEBOT, BANK, false", "ANGEBOT, KASSE_AUSGABE, false", "AUFTRAGSBESTAETIGUNG, KASSE_AUSGABE, false",
            "WERKSTOFFZEUGNIS, KASSE_AUSGABE, false", "LIEFERSCHEIN, KASSE_AUSGABE, true",
            "LIEFERSCHEIN, BANK, false", "LIEFERSCHEIN, UNZUGEORDNET, false", "RECHNUNG, BANK, true",
            "SONSTIG, BANK, true", "BELEG, BANK, true"})
    void papiereOhneZahlungZaehlenNicht(LieferantDokumentTyp art, BelegKategorie kategorie, boolean zaehlt) {
        bon(b -> {
            b.setDokumentTyp(art);
            b.setBelegKategorie(kategorie);
        });

        pruefe(zaehlt);
    }

    // ---------- Betrag ----------

    @ParameterizedTest
    @ValueSource(strings = {"1", "-1"})
    void gutschriftZiehtImmerAb(String vorzeichen) {
        BigDecimal faktor = new BigDecimal(vorzeichen);
        bon(b -> {
            b.setDokumentTyp(LieferantDokumentTyp.GUTSCHRIFT);
            b.setBetragNetto(new BigDecimal("20.00").multiply(faktor));
            b.setBetragBrutto(new BigDecimal("23.80").multiply(faktor));
        });
        bon(b -> { });

        summen("60.00", "71.40");
    }

    @Test
    void gemischterBonZaehltNurMitDemFirmenanteil() {
        bon(b -> {
            b.setAufteilungsModus(BelegAufteilungsModus.TEILWEISE);
            b.setBetragFirmaNetto(new BigDecimal("10.00"));
            b.setBetragFirmaBrutto(new BigDecimal("11.90"));
        });

        summen("10.00", "11.90");
    }

    /** Dieselbe Rechnung wie {@code Beleg.getBuchungsbetragNetto()} bzw. {@code …Brutto()}, sonst laufen sie auseinander. */
    @Test
    void betragIstDerselbeWieAmBeleg() {
        BigDecimal[] betraege = {null, new BigDecimal("7.00")};
        for (BelegAufteilungsModus modus : BelegAufteilungsModus.values()) {
            for (BigDecimal firmaNetto : betraege) {
                for (BigDecimal firmaBrutto : new BigDecimal[] {null, new BigDecimal("8.33")}) {
                    for (BigDecimal netto : new BigDecimal[] {null, new BigDecimal("80.00")}) {
                        Beleg beleg = bon(b -> {
                            b.setAufteilungsModus(modus);
                            b.setBetragFirmaNetto(firmaNetto);
                            b.setBetragFirmaBrutto(firmaBrutto);
                            b.setBetragNetto(netto);
                        });

                        summen(beleg.getBuchungsbetragNetto().toPlainString(),
                                beleg.getBuchungsbetragBrutto().toPlainString());
                        em.remove(beleg);
                    }
                }
            }
        }
    }

    @Test
    void ohneNettoZaehltBruttoUndUmgekehrt() {
        bon(b -> b.setBetragNetto(null));
        summen("95.20", "95.20");

        bon(b -> {
            b.setBetragNetto(new BigDecimal("10.00"));
            b.setBetragBrutto(null);
        });
        summen("105.20", "105.20");
    }

    @Test
    void bonGanzOhneBetragStoertNicht() {
        bon(b -> {
            b.setBetragNetto(null);
            b.setBetragBrutto(null);
        });
        bon(b -> { });

        summen("80.00", "95.20");
    }

    // ---------- Zeitraum ----------

    @Test
    void summiertJeMonatUndTrenntDieJahre() {
        bon(b -> { });
        bon(b -> b.setBelegDatum(TAG.withDayOfMonth(31)));
        bon(b -> b.setBelegDatum(LocalDate.of(2026, 1, 1)));
        bon(b -> b.setBelegDatum(LocalDate.of(2026, 12, 31)));
        bon(b -> b.setBelegDatum(LocalDate.of(2025, 12, 31)));
        bon(b -> b.setBelegDatum(LocalDate.of(2027, 1, 1)));
        bon(b -> b.setBelegDatum(null));

        assertThat(jahr(2026)).extracting(BelegausgabenJeMonat::monat).containsExactlyInAnyOrder(1, 3, 12);
        assertThat(jahr(2026)).filteredOn(z -> z.monat() == 3).singleElement()
                .satisfies(z -> assertThat(z.netto()).isEqualByComparingTo("160.00"));
        assertThat(jahr(2025)).extracting(BelegausgabenJeMonat::monat).containsExactly(12);
    }

    // ---------- Hilfen ----------

    private List<BelegausgabenJeMonat> jahr(int jahr) {
        em.flush();
        return belegausgaben.summeJeMonat(LocalDate.of(jahr, 1, 1), LocalDate.of(jahr, 12, 31));
    }

    private void pruefe(boolean zaehlt) {
        if (zaehlt) {
            summen("80.00", "95.20");
        } else {
            zaehltNicht();
        }
    }

    private void zaehltNicht() {
        assertThat(jahr(2026)).isEmpty();
    }

    private void summen(String netto, String brutto) {
        assertThat(jahr(2026)).singleElement().satisfies(z -> {
            assertThat(z.netto()).isEqualByComparingTo(netto);
            assertThat(z.brutto()).isEqualByComparingTo(brutto);
        });
    }

    private Beleg bon(Consumer<Beleg> anpassen) {
        Beleg b = new Beleg();
        b.setStatus(BelegStatus.VALIDIERT);
        b.setBelegKategorie(BelegKategorie.KASSE_AUSGABE);
        b.setBelegDatum(TAG);
        b.setBetragNetto(new BigDecimal("80.00"));
        b.setBetragBrutto(new BigDecimal("95.20"));
        b.setUploadDatum(LocalDateTime.of(2026, 3, 16, 8, 0));
        anpassen.accept(b);
        em.persist(b);
        return b;
    }

    private Lieferanten lieferant(String name) {
        Lieferanten l = new Lieferanten();
        l.setLieferantenname(name);
        em.persist(l);
        return l;
    }

    private Sachkonto konto(String nummer, SachkontoTyp typ) {
        Sachkonto k = new Sachkonto();
        k.setNummer(nummer);
        k.setBezeichnung("Konto " + nummer);
        k.setKontoTyp(typ);
        em.persist(k);
        return k;
    }

    private LieferantDokument dokument(Lieferanten von, LieferantDokumentTyp typ, String nummer, String brutto) {
        LieferantDokument d = new LieferantDokument();
        d.setLieferant(von);
        d.setTyp(typ);
        d.setUploadDatum(LocalDateTime.of(2026, 3, 16, 8, 0));
        LieferantGeschaeftsdokument g = new LieferantGeschaeftsdokument();
        g.setDokument(d);
        g.setDokumentNummer(nummer);
        g.setDokumentDatum(TAG);
        g.setBetragBrutto(brutto == null ? null : new BigDecimal(brutto));
        d.setGeschaeftsdaten(g);
        em.persist(d);
        return d;
    }
}
