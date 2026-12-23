package org.example.kalkulationsprogramm.service.projektpreis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG;
import static org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp.ANGEBOT;
import static org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG;
import static org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp.NACHTRAGSANGEBOT;
import static org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp.RECHNUNG;
import static org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp.SCHLUSSRECHNUNG;
import static org.example.kalkulationsprogramm.domain.Steuerart.KLEINUNTERNEHMER;
import static org.example.kalkulationsprogramm.domain.Steuerart.REGEL;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.example.kalkulationsprogramm.service.steuer.SteuerRechnung;
import org.junit.jupiter.api.Test;

/** Netto zum Auftragspreis: Es zählen dieselben Dokumente, aus denen der Bruttopreis kommt. */
class NettoAusDokumentenTest {

    private static final BigDecimal MIT_STEUER = new BigDecimal("0.19");

    private final List<AusgangsGeschaeftsDokument> dokumente = new ArrayList<>();

    private AusgangsGeschaeftsDokument dokument(AusgangsGeschaeftsDokumentTyp typ, AusgangsGeschaeftsDokument vorgaenger,
                                                Steuerart art, String netto) {
        AusgangsGeschaeftsDokument dok = new AusgangsGeschaeftsDokument();
        dok.setId(dokumente.size() + 1L);
        dok.setTyp(typ);
        dok.setVorgaenger(vorgaenger);
        dok.wendeSteuerartAn(art);
        dok.setBetragNetto(new BigDecimal(netto));
        dok.setBetragBrutto(SteuerRechnung.brutto(dok.getBetragNetto(), dok.getMwstSatz()));
        dokumente.add(dok);
        return dok;
    }

    private void assertNettoProjekt(String brutto, String netto) {
        assertThat(NettoAusDokumenten.projekt(new BigDecimal(brutto), dokumente, MIT_STEUER))
                .isEqualByComparingTo(netto);
    }

    @Test
    void auftragMitSteuer_abschlagOhne_derAuftragBestimmtDenPreis() {
        var ab = dokument(AUFTRAGSBESTAETIGUNG, null, REGEL, "1000");
        dokument(ABSCHLAGSRECHNUNG, ab, KLEINUNTERNEHMER, "500").setGebucht(true);

        assertNettoProjekt("1190", "1000");
    }

    @Test
    void auftragOhneSteuer_abschlagMit() {
        var ab = dokument(AUFTRAGSBESTAETIGUNG, null, KLEINUNTERNEHMER, "1000");
        dokument(ABSCHLAGSRECHNUNG, ab, REGEL, "500").setGebucht(true);

        assertNettoProjekt("1000", "1000");
    }

    @Test
    void mehrereRechnungenMitVerschiedenenSaetzen_nettoSumme() {
        var ab = dokument(AUFTRAGSBESTAETIGUNG, null, REGEL, "900");
        var alt = dokument(ABSCHLAGSRECHNUNG, ab, REGEL, "500");
        alt.setMwstSatz(new BigDecimal("0.16"));
        alt.setBetragBrutto(new BigDecimal("580"));
        alt.setGebucht(true);
        dokument(SCHLUSSRECHNUNG, ab, REGEL, "400").setGebucht(true);

        assertNettoProjekt("1056", "900");
    }

    @Test
    void nachtragMitAndererSteuerAddiertSich_abErsetztIhrAngebot() {
        var angebot = dokument(ANGEBOT, null, REGEL, "999");
        dokument(AUFTRAGSBESTAETIGUNG, angebot, REGEL, "1000");
        dokument(NACHTRAGSANGEBOT, null, KLEINUNTERNEHMER, "200");

        assertNettoProjekt("1390", "1200");
        assertThat(NettoAusDokumenten.anfrage(new BigDecimal("1390"), dokumente, MIT_STEUER))
                .isEqualByComparingTo("1200");
    }

    @Test
    void stornierteDokumenteZaehlenNicht() {
        var ab = dokument(AUFTRAGSBESTAETIGUNG, null, REGEL, "1000");
        var falsch = dokument(RECHNUNG, ab, REGEL, "1000");
        falsch.setGebucht(true);
        falsch.setStorniert(true);
        dokument(RECHNUNG, ab, KLEINUNTERNEHMER, "1190").setGebucht(true);

        assertNettoProjekt("1190", "1190"); // Endabrechnung: die Rechnung gilt, nicht die AB
    }

    /** Von Hand beendet: Die Rechnungen gelten, obwohl die Schlussrechnung fehlt. */
    @Test
    void vonHandBeendet_derGespeichertePreisVerraetDieRechnungen() {
        var ab = dokument(AUFTRAGSBESTAETIGUNG, null, REGEL, "1000");
        dokument(ABSCHLAGSRECHNUNG, ab, KLEINUNTERNEHMER, "500").setGebucht(true);

        assertNettoProjekt("500", "500");
    }

    @Test
    void nacherfassteRechnungen_verhaeltnisDerDokumente() {
        dokument(RECHNUNG, null, REGEL, "1000").setGebucht(true);

        assertNettoProjekt("2380", "2000"); // 1190 € stammen aus einer nacherfassten Rechnung
    }

    @Test
    void ohneDokumenteOderBetraegeGiltDieFirmeneinstellung() {
        assertNettoProjekt("119", "100");
        dokument(ANGEBOT, null, KLEINUNTERNEHMER, "0");
        assertNettoProjekt("119", "100");
        assertThat(NettoAusDokumenten.projekt(null, dokumente, MIT_STEUER)).isNull();
    }

    @Test
    void ohneGespeichertesNettoZaehltDerSatzDesDokuments() {
        dokument(RECHNUNG, null, REGEL, "1").setBetragNetto(null);
        dokumente.getFirst().setMwstSatz(new BigDecimal("0.16"));
        dokumente.getFirst().setBetragBrutto(new BigDecimal("116"));

        assertNettoProjekt("116", "100");
    }
}
