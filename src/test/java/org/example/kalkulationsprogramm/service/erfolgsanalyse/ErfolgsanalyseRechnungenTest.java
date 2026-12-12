package org.example.kalkulationsprogramm.service.erfolgsanalyse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.KundeRepository;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.example.kalkulationsprogramm.service.rechnung.GestellteRechnungen;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

/**
 * Umsatz der Erfolgsanalyse aus den gestellten Rechnungen (Issue #503): jede Rechnung genau einmal,
 * netto, egal wie oft sie in der alten Tabelle {@code projekt_geschaeftsdokument} steht.
 */
@DataJpaTest
@Import({ GestellteRechnungen.class, ErfolgsanalyseRechnungen.class })
class ErfolgsanalyseRechnungenTest {

    @Autowired
    private ErfolgsanalyseRechnungen rechnungen;
    @Autowired
    private AusgangsGeschaeftsDokumentRepository ausgang;
    @Autowired
    private ProjektDokumentRepository projektDokumente;
    @Autowired
    private ProjektRepository projekte;
    @Autowired
    private KundeRepository kunden;

    @Test
    void rechnungInBeidenNummernformenZaehltEinmalUndNetto() {
        Projekt projekt = projekt("A-503");
        ausgangsrechnung("RE-2025/03/00012", AusgangsGeschaeftsDokumentTyp.RECHNUNG, projekt, "1000.00", "1190.00");
        ausgangsrechnung("RE-2025/03/00013", AusgangsGeschaeftsDokumentTyp.RECHNUNG, projekt, "1000.00", "1190.00");
        for (String nummer : List.of("RE-2025/03/00012", "2025/03/00012", "RE-2025/03/00013", "2025/03/00013")) {
            alterEintrag(nummer, projekt);
        }

        List<UmsatzRechnung> maerz = rechnungen.imJahr(2025);

        assertThat(maerz).hasSize(2);
        assertThat(maerz.stream().mapToDouble(UmsatzRechnung::netto).sum()).isEqualTo(2000.00, offset(0.001));
        assertThat(maerz).allSatisfy(r -> assertThat(r.projekt().getId()).isEqualTo(projekt.getId()));
    }

    @Test
    void entwuerfeAngeboteUndAndereJahreZaehlenNichtGutschriftMindert() {
        ausgangsrechnung("RE-2025/05/00001", AusgangsGeschaeftsDokumentTyp.RECHNUNG, null, "500.00", "595.00");
        AusgangsGeschaeftsDokument gutschrift = ausgangsrechnung("GU-2025/05/00002",
                AusgangsGeschaeftsDokumentTyp.GUTSCHRIFT, null, "-100.00", "-119.00");
        AusgangsGeschaeftsDokument entwurf = ausgangsrechnung("RE-2025/05/00003",
                AusgangsGeschaeftsDokumentTyp.RECHNUNG, null, "9999.00", "9999.00");
        entwurf.setGebucht(false);
        ausgang.saveAndFlush(entwurf);
        ausgangsrechnung("AG-2025/05/00004", AusgangsGeschaeftsDokumentTyp.ANGEBOT, null, "7777.00", "7777.00");
        AusgangsGeschaeftsDokument vorjahr = ausgangsrechnung("RE-2024/12/00005",
                AusgangsGeschaeftsDokumentTyp.RECHNUNG, null, "300.00", "357.00");
        vorjahr.setDatum(LocalDate.of(2024, 12, 31));
        ausgang.saveAndFlush(vorjahr);

        List<UmsatzRechnung> jahr = rechnungen.imJahr(2025);

        assertThat(jahr).extracting(UmsatzRechnung::netto).containsExactlyInAnyOrder(500.00, -100.00);
        assertThat(gutschrift.getId()).isNotNull();
    }

    @Test
    void rechnungUndIhrStornoImSelbenMonatErgebenNull() {
        AusgangsGeschaeftsDokument rechnung = gestellt("RE-2025/03/00020", AusgangsGeschaeftsDokumentTyp.RECHNUNG,
                "2025-03-10", "1000.00");
        rechnung.setStorniert(true);
        ausgang.saveAndFlush(rechnung);
        gestellt("ST-2025/03/00021", AusgangsGeschaeftsDokumentTyp.STORNO, "2025-03-20", "-1000.00");

        assertThat(summeImMonat(2025, 3)).isEqualTo(0.00, offset(0.001));
    }

    @Test
    void stornoEinerGutschriftStehtPositivUndHebtSieAuf() {
        AusgangsGeschaeftsDokument gutschrift = gestellt("GU-2025/03/00030", AusgangsGeschaeftsDokumentTyp.GUTSCHRIFT,
                "2025-03-05", "-100.00");
        gutschrift.setStorniert(true);
        ausgang.saveAndFlush(gutschrift);
        gestellt("ST-2025/03/00031", AusgangsGeschaeftsDokumentTyp.STORNO, "2025-03-06", "100.00");

        assertThat(rechnungen.imJahr(2025)).extracting(UmsatzRechnung::netto).containsExactlyInAnyOrder(-100.00, 100.00);
        assertThat(summeImMonat(2025, 3)).isEqualTo(0.00, offset(0.001));
    }

    @Test
    void abschlagUndSchlussrechnungZaehlenZusammenGenauDenAuftragswert() {
        // Auftrag 10.000 € netto: Abschlag 3.000 €, die Schlussrechnung speichert nur den Rest (7.000 €).
        gestellt("AR-2025/03/00040", AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG, "2025-03-01", "3000.00");
        gestellt("SR-2025/03/00041", AusgangsGeschaeftsDokumentTyp.SCHLUSSRECHNUNG, "2025-03-28", "7000.00");

        assertThat(summeImMonat(2025, 3)).isEqualTo(10000.00, offset(0.001));
    }

    @Test
    void stornoImFolgemonatMindertDenMonatDesStornoDatums() {
        AusgangsGeschaeftsDokument rechnung = gestellt("RE-2025/03/00050", AusgangsGeschaeftsDokumentTyp.RECHNUNG,
                "2025-03-10", "1000.00");
        rechnung.setStorniert(true);
        ausgang.saveAndFlush(rechnung);
        gestellt("ST-2025/04/00001", AusgangsGeschaeftsDokumentTyp.STORNO, "2025-04-02", "-1000.00");

        assertThat(summeImMonat(2025, 3)).isEqualTo(1000.00, offset(0.001));
        assertThat(summeImMonat(2025, 4)).isEqualTo(-1000.00, offset(0.001));
    }

    private double summeImMonat(int jahr, int monat) {
        return rechnungen.imJahr(jahr).stream().filter(r -> r.imMonat(monat)).mapToDouble(UmsatzRechnung::netto).sum();
    }

    private AusgangsGeschaeftsDokument gestellt(String nummer, AusgangsGeschaeftsDokumentTyp typ, String datum,
            String netto) {
        AusgangsGeschaeftsDokument d = ausgangsrechnung(nummer, typ, null, netto, netto);
        d.setDatum(LocalDate.parse(datum));
        return ausgang.saveAndFlush(d);
    }

    private Projekt projekt(String auftragsnummer) {
        Kunde kunde = new Kunde();
        kunde.setName("Max Mustermann");
        kunde.setKundennummer("KN-" + auftragsnummer);
        kunde = kunden.save(kunde);
        Projekt projekt = new Projekt();
        projekt.setBauvorhaben("Geländer");
        projekt.setKundenId(kunde);
        projekt.setAuftragsnummer(auftragsnummer);
        projekt.setAnlegedatum(LocalDate.of(2025, 1, 10));
        projekt.setBruttoPreis(BigDecimal.ZERO);
        projekt.setBezahlt(false);
        return projekte.saveAndFlush(projekt);
    }

    private AusgangsGeschaeftsDokument ausgangsrechnung(String nummer, AusgangsGeschaeftsDokumentTyp typ,
            Projekt projekt, String netto, String brutto) {
        AusgangsGeschaeftsDokument d = new AusgangsGeschaeftsDokument();
        d.setDokumentNummer(nummer);
        d.setTyp(typ);
        d.setDatum(LocalDate.of(2025, 3, 10));
        d.setBetragNetto(new BigDecimal(netto));
        d.setBetragBrutto(new BigDecimal(brutto));
        d.setGebucht(true);
        d.setProjekt(projekt);
        return ausgang.saveAndFlush(d);
    }

    private void alterEintrag(String nummer, Projekt projekt) {
        ProjektGeschaeftsdokument alt = new ProjektGeschaeftsdokument();
        alt.setProjekt(projekt);
        alt.setDokumentid(nummer);
        alt.setGeschaeftsdokumentart("Rechnung");
        alt.setOriginalDateiname(nummer + ".pdf");
        alt.setGespeicherterDateiname(nummer.replace('/', '_') + ".pdf");
        alt.setRechnungsdatum(LocalDate.of(2025, 3, 10));
        alt.setBruttoBetrag(new BigDecimal("1190.00"));
        alt.setBezahlt(true);
        projektDokumente.saveAndFlush(alt);
    }
}
