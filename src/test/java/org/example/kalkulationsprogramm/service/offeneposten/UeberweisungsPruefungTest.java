package org.example.kalkulationsprogramm.service.offeneposten;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.example.kalkulationsprogramm.domain.BankverbindungQuelle;
import org.example.kalkulationsprogramm.domain.LieferantBankverbindung;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.junit.jupiter.api.Test;

/** Sperrgründe der Sammelüberweisung in fester Reihenfolge und die Wahl des Empfängerkontos. */
class UeberweisungsPruefungTest {

    private static final String IBAN_A = "DE02120300000000202051";
    private static final String IBAN_B = "DE89370400440532013000";

    private static LieferantGeschaeftsdokument rechnung() {
        var gd = new LieferantGeschaeftsdokument();
        gd.setId(1L);
        var dokument = new LieferantDokument();
        dokument.setTyp(LieferantDokumentTyp.RECHNUNG);
        gd.setDokument(dokument);
        gd.setGenehmigt(true);
        gd.setBetragBrutto(new BigDecimal("1190.00"));
        gd.setDokumentDatum(LocalDate.of(2026, 12, 1));
        return gd;
    }

    private static LieferantBankverbindung konto(long id, String iban, boolean bestaetigt, boolean standard) {
        var b = new LieferantBankverbindung();
        b.setId(id);
        b.setIban(iban);
        b.setBestaetigt(bestaetigt);
        b.setStandard(standard);
        b.setAktiv(true);
        b.setQuelle(BankverbindungQuelle.HAND);
        return b;
    }

    @Test
    void ueberweisbarMitBestaetigterStandardVerbindung() {
        var standard = konto(5, IBAN_A, true, true);
        var ergebnis = pruefe(rechnung(), List.of(konto(4, IBAN_B, true, false), standard));

        assertThat(ergebnis.sperrgrund()).isNull();
        assertThat(ergebnis.konto()).isSameAs(standard);
    }

    @Test
    void ohneStandardDieEinzigeBestaetigte() {
        var einzige = konto(4, IBAN_B, true, false);
        var ergebnis = pruefe(rechnung(), List.of(konto(5, IBAN_A, false, false), einzige));

        assertThat(ergebnis.konto()).isSameAs(einzige);
    }

    @Test
    void verbindungDerRechnungHatVorrang() {
        var gd = rechnung();
        var aufRechnung = konto(4, IBAN_B, true, false);
        gd.setBankverbindung(aufRechnung);

        var ergebnis = pruefe(gd, List.of(konto(5, IBAN_A, true, true), aufRechnung));

        assertThat(ergebnis.konto()).isSameAs(aufRechnung);
    }

    @Test
    void unbestaetigteVerbindungDerRechnungSperrt() {
        var gd = rechnung();
        var neu = konto(4, IBAN_B, false, false);
        gd.setBankverbindung(neu);

        var ergebnis = pruefe(gd, List.of(konto(5, IBAN_A, true, true), neu));

        assertThat(ergebnis.sperrgrund()).isEqualTo(UeberweisungsPruefung.NICHT_BESTAETIGT);
        assertThat(ergebnis.konto()).isNull();
    }

    @Test
    void deaktivierteVerbindungDerRechnungSperrtOhneAufStandardAuszuweichen() {
        var gd = rechnung();
        var alt = konto(4, IBAN_B, true, false);
        alt.setAktiv(false);
        gd.setBankverbindung(alt);
        var standard = konto(5, IBAN_A, true, true);

        var ergebnis = pruefe(gd, List.of(standard));

        assertThat(ergebnis.sperrgrund()).isEqualTo("Rechnung nennt eine deaktivierte Bankverbindung");
        assertThat(ergebnis.konto()).isNull();
        assertThat(pruefe(gd, List.of()).sperrgrund())
                .isEqualTo(UeberweisungsPruefung.DEAKTIVIERT);
    }

    @Test
    void nurUnbestaetigteVerbindungen() {
        assertThat(pruefe(rechnung(), List.of(konto(5, IBAN_A, false, true))).sperrgrund())
                .isEqualTo(UeberweisungsPruefung.NICHT_BESTAETIGT);
    }

    @Test
    void keineVerbindung() {
        assertThat(pruefe(rechnung(), List.of()).sperrgrund())
                .isEqualTo(UeberweisungsPruefung.KEINE_VERBINDUNG);
    }

    @Test
    void mehrereBestaetigteOhneStandardVerlangenEinenStandard() {
        var ergebnis = pruefe(rechnung(),
                List.of(konto(4, IBAN_A, true, false), konto(5, IBAN_B, true, false)));

        assertThat(ergebnis.sperrgrund()).isEqualTo("Mehrere Bankverbindungen – bitte eine als Standard festlegen");
        assertThat(ergebnis.konto()).isNull();
    }

    @Test
    void sperrgruendeInFesterReihenfolge() {
        var gd = rechnung();
        gd.setBezahlt(true);
        gd.setGenehmigt(false);
        gd.getDokument().setTyp(LieferantDokumentTyp.GUTSCHRIFT);
        assertThat(pruefe(gd, List.of()).sperrgrund()).isEqualTo("Schon bezahlt");

        gd.setBezahlt(false);
        assertThat(pruefe(gd, List.of()).sperrgrund())
                .isEqualTo("Gutschrift – wird nicht überwiesen");

        gd.getDokument().setTyp(LieferantDokumentTyp.RECHNUNG);
        assertThat(pruefe(gd, List.of()).sperrgrund()).isEqualTo("Noch nicht genehmigt");

        gd.setGenehmigt(true);
        gd.setZahlungsart("SEPA_LASTSCHRIFT");
        assertThat(pruefe(gd, List.of()).sperrgrund())
                .isEqualTo("Wird per Lastschrift, Vorauskasse oder Karte bezahlt");

        gd.setZahlungsart("UEBERWEISUNG");
        gd.setBetragBrutto(BigDecimal.ZERO);
        assertThat(pruefe(gd, List.of()).sperrgrund()).isEqualTo("Betrag fehlt");

        gd.setBetragBrutto(null);
        assertThat(pruefe(gd, List.of()).sperrgrund()).isEqualTo("Betrag fehlt");

        gd.setBetragBrutto(new BigDecimal("10.00"));
        gd.setZahlungsart(" ");
        assertThat(pruefe(gd, List.of()).sperrgrund())
                .isEqualTo("Keine Bankverbindung beim Lieferanten");
    }

    @Test
    void nurRechnungenKoennenUeberwiesenWerden() {
        var gd = rechnung();
        gd.getDokument().setTyp(LieferantDokumentTyp.LIEFERSCHEIN);
        assertThat(pruefe(gd, List.of(konto(1, IBAN_A, true, true))).sperrgrund())
                .isEqualTo("Nur Rechnungen können überwiesen werden");

        gd.setDokument(null);
        assertThat(pruefe(gd, List.of(konto(1, IBAN_A, true, true))).sperrgrund())
                .isEqualTo(UeberweisungsPruefung.NUR_RECHNUNGEN);
    }

    @Test
    void zurueckgestelltSperrtNachDenGruendenDerRechnungUndVorDemKonto() {
        var gd = rechnung();
        assertThat(UeberweisungsPruefung.pruefe(gd, List.of(), true).sperrgrund())
                .isEqualTo("Zurückgestellt – Ware noch klären");
        assertThat(UeberweisungsPruefung.pruefe(gd, List.of(konto(1, IBAN_A, true, true)), true).konto()).isNull();

        gd.setGenehmigt(false);
        assertThat(UeberweisungsPruefung.pruefe(gd, List.of(), true).sperrgrund()).isEqualTo("Noch nicht genehmigt");
    }

    private static UeberweisungsPruefung.Ergebnis pruefe(LieferantGeschaeftsdokument gd,
            List<LieferantBankverbindung> aktive) {
        return UeberweisungsPruefung.pruefe(gd, aktive, false);
    }
}
