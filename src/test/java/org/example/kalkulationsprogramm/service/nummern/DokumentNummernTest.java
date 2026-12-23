package org.example.kalkulationsprogramm.service.nummern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.NummernBereich;
import org.example.kalkulationsprogramm.domain.NummernFormat;
import org.example.kalkulationsprogramm.domain.NummernZaehlbereich;
import org.example.kalkulationsprogramm.domain.NummernZeitraum;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class DokumentNummernTest {

    private final TestNummern t = new TestNummern();
    private final List<AusgangsGeschaeftsDokument> gespeichert = new ArrayList<>();
    /** Nummern im Prüfprotokoll, auch von gelöschten Entwürfen. */
    private final Set<String> audit = new HashSet<>();

    @BeforeEach
    void tabellen() {
        when(t.dokumentRepository.existsByDokumentNummerIn(anyCollection())).thenAnswer(i -> gespeichert.stream()
                .anyMatch(d -> i.<Collection<String>>getArgument(0).contains(d.getDokumentNummer())));
        when(t.dokumentRepository.existsByNummerBasis(anyString())).thenAnswer(i -> gespeichert.stream()
                .anyMatch(d -> i.getArgument(0).equals(d.getNummerBasis())));
        when(t.auditRepository.existsByDokumentNummerIn(anyCollection())).thenAnswer(i ->
                i.<Collection<String>>getArgument(0).stream().anyMatch(audit::contains));
    }

    private static NummernRegelWerte regel(String muster, NummernZeitraum neu, NummernZaehlbereich je, boolean uebernehmen) {
        return new NummernRegelWerte(NummernBereich.DOKUMENT, NummernFormat.MUSTER, muster, "", "", neu, je, 1, uebernehmen,
                NummernRegelWerte.auslieferung(NummernBereich.DOKUMENT).dokumentPraefixe());
    }

    private AusgangsGeschaeftsDokument lege(AusgangsGeschaeftsDokumentTyp typ, AusgangsGeschaeftsDokument vorgaenger) {
        AusgangsGeschaeftsDokument d = new AusgangsGeschaeftsDokument();
        d.setTyp(typ);
        Kunde kunde = new Kunde();
        kunde.setId(1L);
        kunde.setKundennummer("1042");
        d.setKunde(kunde);
        d.setVorgaenger(vorgaenger);
        t.dokumentNummern.vergib(d);
        gespeichert.add(d);
        return d;
    }

    private void loesche(AusgangsGeschaeftsDokument d) {
        gespeichert.remove(d);
        audit.add(d.getDokumentNummer());
    }

    @Test
    void ausgeliefertGenauDasBisherigeFormatMitGemeinsamemMonatszaehler() {
        assertThat(lege(AusgangsGeschaeftsDokumentTyp.ANGEBOT, null).getDokumentNummer()).isEqualTo("AG-2026/12/00001");
        AusgangsGeschaeftsDokument ab = lege(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, gespeichert.getFirst());
        assertThat(ab.getDokumentNummer()).isEqualTo("AB-2026/12/00002");
        assertThat(ab.getNummerBasis()).isNull();
        assertThat(lege(AusgangsGeschaeftsDokumentTyp.RECHNUNG, ab).getDokumentNummer()).isEqualTo("RE-2026/12/00003");
        assertThat(lege(AusgangsGeschaeftsDokumentTyp.NACHTRAGSANGEBOT, null).getDokumentNummer()).isEqualTo("NA-2026/12/00004");
        t.heute(LocalDate.of(2027, 1, 1));
        assertThat(lege(AusgangsGeschaeftsDokumentTyp.STORNO, null).getDokumentNummer()).isEqualTo("ST-2027/01/00001");
    }

    @Test
    void beispielAusDemVertragMitUebernahmeUndEndung() {
        t.regel(regel("{JJJJ}-{KN}-{NR}", NummernZeitraum.JAHR, NummernZaehlbereich.KUNDE, true));
        lege(AusgangsGeschaeftsDokumentTyp.ANGEBOT, null);
        AusgangsGeschaeftsDokument ag = lege(AusgangsGeschaeftsDokumentTyp.ANGEBOT, null);
        assertThat(ag.getDokumentNummer()).isEqualTo("AG-2026-1042-2");
        AusgangsGeschaeftsDokument ab = lege(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, ag);
        assertThat(ab.getDokumentNummer()).isEqualTo("AB-2026-1042-2");
        assertThat(lege(AusgangsGeschaeftsDokumentTyp.TEILRECHNUNG, ab).getDokumentNummer()).isEqualTo("TR-2026-1042-2");
        AusgangsGeschaeftsDokument zweite = lege(AusgangsGeschaeftsDokumentTyp.TEILRECHNUNG, ab);
        assertThat(zweite.getDokumentNummer()).isEqualTo("TR-2026-1042-2-2");
        assertThat(lege(AusgangsGeschaeftsDokumentTyp.TEILRECHNUNG, ab).getDokumentNummer()).isEqualTo("TR-2026-1042-2-3");
        assertThat(lege(AusgangsGeschaeftsDokumentTyp.STORNO, zweite).getDokumentNummer()).isEqualTo("ST-2026-1042-2");
        assertThat(lege(AusgangsGeschaeftsDokumentTyp.GUTSCHRIFT, zweite).getDokumentNummer()).isEqualTo("GU-2026-1042-2");
        // Übernahmen haben nichts verbraucht
        assertThat(lege(AusgangsGeschaeftsDokumentTyp.ANGEBOT, null).getDokumentNummer()).isEqualTo("AG-2026-1042-3");
    }

    /** Steuerprüfung (a): Die Nummer eines gelöschten Entwurfs kommt nie wieder. */
    @Test
    void geloeschterEntwurfMitUebernommenerNummerBekommtDieNaechsteEndung() {
        t.regel(regel("{JJJJ}-{NR}", NummernZeitraum.JAHR, NummernZaehlbereich.BETRIEB, true));
        AusgangsGeschaeftsDokument ag = lege(AusgangsGeschaeftsDokumentTyp.ANGEBOT, null);
        AusgangsGeschaeftsDokument re = lege(AusgangsGeschaeftsDokumentTyp.RECHNUNG, ag);
        assertThat(re.getDokumentNummer()).isEqualTo("RE-2026-1");
        loesche(re);
        AusgangsGeschaeftsDokument zweite = lege(AusgangsGeschaeftsDokumentTyp.RECHNUNG, ag);
        assertThat(zweite.getDokumentNummer()).isEqualTo("RE-2026-1-2");
        loesche(zweite);
        assertThat(lege(AusgangsGeschaeftsDokumentTyp.RECHNUNG, ag).getDokumentNummer()).isEqualTo("RE-2026-1-3");
    }

    /** Steuerprüfung (b): auch nicht, wenn der Zähler zurückgestellt wird. */
    @Test
    void geloeschterEntwurfBleibtVergebenAuchWennDerZaehlerTieferSteht() {
        AusgangsGeschaeftsDokument erstes = lege(AusgangsGeschaeftsDokumentTyp.RECHNUNG, null);
        loesche(erstes);
        var zaehler = t.zaehlerRepository.sperreOderLegeAn(NummernBereich.DOKUMENT, "2026/12", 0, 1);
        zaehler.setNaechste(1);
        assertThat(lege(AusgangsGeschaeftsDokumentTyp.RECHNUNG, null).getDokumentNummer()).isEqualTo("RE-2026/12/00002");
        zaehler.setNaechste(1);
        // Auch ein anderer Typ nimmt die Zahl nicht: Alle Dokumente zählen gemeinsam
        assertThat(lege(AusgangsGeschaeftsDokumentTyp.ANGEBOT, null).getDokumentNummer()).isEqualTo("AG-2026/12/00003");
    }

    @Test
    void altbestandOhneBasisZaehltNeuUndVererbtDannWeiter() {
        AusgangsGeschaeftsDokument altesAngebot = lege(AusgangsGeschaeftsDokumentTyp.ANGEBOT, null);
        t.regel(regel("{JJJJ}-{NR}", NummernZeitraum.JAHR, NummernZaehlbereich.BETRIEB, true));
        AusgangsGeschaeftsDokument ab = lege(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, altesAngebot);
        assertThat(ab.getDokumentNummer()).isEqualTo("AB-2026-1");
        assertThat(lege(AusgangsGeschaeftsDokumentTyp.RECHNUNG, ab).getDokumentNummer()).isEqualTo("RE-2026-1");
    }

    @Test
    void basisKommtVomNaechstenVorfahrenDerEineHat() {
        t.regel(regel("{JJJJ}-{NR}", NummernZeitraum.JAHR, NummernZaehlbereich.BETRIEB, true));
        AusgangsGeschaeftsDokument ag = lege(AusgangsGeschaeftsDokumentTyp.ANGEBOT, null);
        t.regel(NummernRegelWerte.auslieferung(NummernBereich.DOKUMENT));
        AusgangsGeschaeftsDokument ab = lege(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, ag);
        assertThat(ab.getNummerBasis()).isNull();
        t.regel(regel("{JJJJ}-{NR}", NummernZeitraum.JAHR, NummernZaehlbereich.BETRIEB, true));
        assertThat(lege(AusgangsGeschaeftsDokumentTyp.RECHNUNG, ab).getDokumentNummer()).isEqualTo("RE-2026-1");
    }

    @Test
    void ersatzEinerStorniertenRechnungUebernimmtDerenZahlAuchOhneVorgaenger() {
        t.regel(regel("{JJJJ}-{NR}", NummernZeitraum.JAHR, NummernZaehlbereich.BETRIEB, true));
        AusgangsGeschaeftsDokument storniert = lege(AusgangsGeschaeftsDokumentTyp.RECHNUNG, null);
        AusgangsGeschaeftsDokument ersatz = new AusgangsGeschaeftsDokument();
        ersatz.setTyp(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
        ersatz.setErsatzFuer(storniert);
        t.dokumentNummern.vergib(ersatz);
        assertThat(ersatz.getDokumentNummer()).isEqualTo("RE-2026-1-2");
    }

    @Test
    void neueZahlGreiftNieEineSchonUebernehmbareBasisAuf() {
        t.regel(regel("{JJJJ}-{NR}", NummernZeitraum.JAHR, NummernZaehlbereich.BETRIEB, true));
        lege(AusgangsGeschaeftsDokumentTyp.ANGEBOT, null);
        t.regel(new NummernRegelWerte(NummernBereich.DOKUMENT, NummernFormat.MUSTER, "{JJJJ}-{NR}", "", "", NummernZeitraum.JAHR,
                NummernZaehlbereich.BETRIEB, 1, true, Map.of(AusgangsGeschaeftsDokumentTyp.ANGEBOT, "ANG-")));
        t.zaehlerRepository.sperreOderLegeAn(NummernBereich.DOKUMENT, "2026", 0, 1).setNaechste(1);
        assertThat(lege(AusgangsGeschaeftsDokumentTyp.ANGEBOT, null).getDokumentNummer()).isEqualTo("ANG-2026-2");
    }

    @Test
    void ohneKundenKlareMeldungUndMahnungenBekommenKeineNummer() {
        t.regel(regel("{JJJJ}-{KN}-{NR}", NummernZeitraum.JAHR, NummernZaehlbereich.KUNDE, false));
        AusgangsGeschaeftsDokument d = new AusgangsGeschaeftsDokument();
        d.setTyp(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
        assertThatThrownBy(() -> t.dokumentNummern.vergib(d)).isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Bitte zuerst einen Kunden auswählen.");
        d.setTyp(AusgangsGeschaeftsDokumentTyp.ERSTE_MAHNUNG);
        assertThatThrownBy(() -> t.dokumentNummern.vergib(d)).isInstanceOf(IllegalStateException.class);
    }

    /** Gleiches Muster, aber neuer Zähler ab 1: Die Nummern des laufenden Monats sind schon weg. */
    @Test
    void wechselVonMonatAufJahrUeberspringtBelegteZahlen() {
        for (int i = 0; i < 3; i++) {
            lege(AusgangsGeschaeftsDokumentTyp.RECHNUNG, null);
        }
        loesche(gespeichert.get(1));
        t.regel(regel("{JJJJ}/{MM}/{NR:5}", NummernZeitraum.JAHR, NummernZaehlbereich.BETRIEB, false));

        assertThat(lege(AusgangsGeschaeftsDokumentTyp.ANGEBOT, null).getDokumentNummer()).isEqualTo("AG-2026/12/00004");
        assertThat(lege(AusgangsGeschaeftsDokumentTyp.RECHNUNG, null).getDokumentNummer()).isEqualTo("RE-2026/12/00005");
        t.heute(LocalDate.of(2027, 1, 2));
        assertThat(lege(AusgangsGeschaeftsDokumentTyp.RECHNUNG, null).getDokumentNummer()).isEqualTo("RE-2027/01/00001");
        t.heute(LocalDate.of(2027, 2, 2));
        assertThat(lege(AusgangsGeschaeftsDokumentTyp.RECHNUNG, null).getDokumentNummer()).isEqualTo("RE-2027/02/00002");
    }
}
