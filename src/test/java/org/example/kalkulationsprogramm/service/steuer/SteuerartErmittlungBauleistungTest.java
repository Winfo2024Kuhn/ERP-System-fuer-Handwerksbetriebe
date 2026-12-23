package org.example.kalkulationsprogramm.service.steuer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG;
import static org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp.ANGEBOT;
import static org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG;
import static org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp.GUTSCHRIFT;
import static org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp.RECHNUNG;
import static org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp.SCHLUSSRECHNUNG;
import static org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp.STORNO;
import static org.example.kalkulationsprogramm.domain.Steuerart.BAULEISTUNG_13B;
import static org.example.kalkulationsprogramm.domain.Steuerart.KLEINUNTERNEHMER;
import static org.example.kalkulationsprogramm.domain.Steuerart.REGEL;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;

import java.util.ArrayList;
import java.util.List;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.KundenArt;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.example.kalkulationsprogramm.domain.SteuerartVorschlagGrund;
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.BauleistungDto;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.service.steuer.SteuerartErmittlung.Umstellung;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

/** § 13b UStG in der Steuer-Ermittlung: Vererbung, Bindung, Schalter und Buchen (Issue #566). */
class SteuerartErmittlungBauleistungTest {

    private static final String ANDERE_RECHNUNG = "In diesem Auftrag gibt es schon eine Rechnung mit anderer "
            + "Umsatzsteuer. Klär das bitte mit deinem Steuerberater.";
    private static final String OHNE_UST_ID_NR = "Beim Kunden fehlt die USt-IdNr. Trag sie beim Kunden ein.";

    private final AusgangsGeschaeftsDokumentRepository dokumente = mock(AusgangsGeschaeftsDokumentRepository.class);
    private final SteuerartErmittlung mitSteuer = TestSteuer.ermittlung(REGEL, dokumente);
    private final SteuerartErmittlung kleinunternehmer = TestSteuer.ermittlung(KLEINUNTERNEHMER, dokumente);
    private final List<AusgangsGeschaeftsDokument> alle = new ArrayList<>();

    @BeforeEach
    void setUp() {
        lenient().when(dokumente.findByVorgaengerIdOrderByErstelltAmAsc(anyLong())).thenAnswer(aufruf -> alle.stream()
                .filter(d -> d.getVorgaenger() != null && aufruf.getArgument(0).equals(d.getVorgaenger().getId()))
                .toList());
    }

    private static Kunde kunde(KundenArt art, String ustIdNr) {
        Kunde kunde = new Kunde();
        kunde.setName("Max Mustermann Bau");
        kunde.setKundenart(art);
        kunde.setUstIdNr(ustIdNr);
        return kunde;
    }

    private AusgangsGeschaeftsDokument dokument(AusgangsGeschaeftsDokumentTyp typ,
                                                AusgangsGeschaeftsDokument vorgaenger, Steuerart steuerart) {
        AusgangsGeschaeftsDokument dok = new AusgangsGeschaeftsDokument();
        dok.setId(alle.size() + 1L);
        dok.setTyp(typ);
        dok.setVorgaenger(vorgaenger);
        dok.setKunde(kunde(KundenArt.FIRMA, "DE123456789"));
        dok.wendeSteuerartAn(steuerart);
        alle.add(dok);
        return dok;
    }

    private AusgangsGeschaeftsDokument gestellt(AusgangsGeschaeftsDokument vorgaenger, Steuerart steuerart) {
        AusgangsGeschaeftsDokument rechnung = dokument(ABSCHLAGSRECHNUNG, vorgaenger, steuerart);
        rechnung.setGebucht(true);
        return rechnung;
    }

    private static void assertUmstellung(Umstellung umstellung, Steuerart vorschlag, SteuerartVorschlagGrund grund,
                                         String sperrgrund, BauleistungDto bauleistung) {
        assertThat(umstellung).isEqualTo(new Umstellung(vorschlag, grund, sperrgrund, bauleistung));
    }

    // ---------- Neue Dokumente ----------

    @Test
    void bauleistungVererbtSichVomAngebotBisZurRechnung() {
        var angebot = dokument(ANGEBOT, null, BAULEISTUNG_13B);
        assertThat(mitSteuer.fuerNeuesDokument(angebot)).isEqualTo(BAULEISTUNG_13B);

        var ab = dokument(AUFTRAGSBESTAETIGUNG, angebot, REGEL);
        mitSteuer.setzeFuerNeues(ab);
        assertThat(ab.getSteuerart()).isEqualTo(BAULEISTUNG_13B);

        var rechnung = dokument(RECHNUNG, ab, REGEL);
        mitSteuer.setzeFuerNeues(rechnung);
        assertThat(rechnung.getSteuerart()).isEqualTo(BAULEISTUNG_13B);
        assertThat(rechnung.getMwstSatz()).isEqualByComparingTo("0");
    }

    @Test
    void ohneVorgaengerOderNachAusgeschalteterBauleistungGiltDieEinstellung() {
        var angebot = dokument(ANGEBOT, null, BAULEISTUNG_13B);
        var ab = dokument(AUFTRAGSBESTAETIGUNG, angebot, REGEL); // bewusst ausgeschaltet
        assertThat(mitSteuer.fuerNeuesDokument(null)).isEqualTo(REGEL);
        assertThat(mitSteuer.fuerNeuesDokument(ab)).isEqualTo(REGEL);
    }

    @Test
    void geerbtWirdAuchWennDerKundeNichtMehrPasst_dasBuchenMeldetEs() {
        var angebot = dokument(ANGEBOT, null, BAULEISTUNG_13B);
        angebot.setKunde(kunde(KundenArt.PRIVAT, null));
        assertThat(mitSteuer.fuerNeuesDokument(angebot)).isEqualTo(BAULEISTUNG_13B);
    }

    @Test
    void kleinunternehmerErbtKeineBauleistung() {
        var angebot = dokument(ANGEBOT, null, BAULEISTUNG_13B);
        assertThat(kleinunternehmer.fuerNeuesDokument(angebot)).isEqualTo(KLEINUNTERNEHMER);
    }

    @Test
    void gestellteRechnungBindetInBeideRichtungen() {
        var regelAb = dokument(AUFTRAGSBESTAETIGUNG, null, BAULEISTUNG_13B);
        gestellt(regelAb, REGEL);
        assertThat(mitSteuer.fuerNeuesDokument(regelAb)).isEqualTo(REGEL);

        var bauAb = dokument(AUFTRAGSBESTAETIGUNG, null, REGEL);
        var abschlag = gestellt(bauAb, BAULEISTUNG_13B);
        assertThat(mitSteuer.fuerNeuesDokument(bauAb)).isEqualTo(BAULEISTUNG_13B);
        assertThat(kleinunternehmer.fuerNeuesDokument(bauAb)).isEqualTo(BAULEISTUNG_13B);

        abschlag.setStorniert(true);
        assertThat(mitSteuer.fuerNeuesDokument(bauAb)).isEqualTo(REGEL);
    }

    @Test
    void stornoGutschriftUndErsatzrechnungUebernehmenDieBauleistung() {
        var original = dokument(RECHNUNG, null, BAULEISTUNG_13B);
        original.setGebucht(true);
        for (var typ : List.of(STORNO, GUTSCHRIFT)) {
            var folge = dokument(typ, original, REGEL);
            kleinunternehmer.setzeFuerNeues(folge);
            assertThat(folge.getSteuerart()).isEqualTo(BAULEISTUNG_13B);
            assertUmstellung(mitSteuer.umstellung(folge), null, null, null, null);
        }
        original.setStorniert(true);
        var ersatz = dokument(RECHNUNG, null, REGEL);
        ersatz.setErsatzFuer(original);
        mitSteuer.setzeFuerNeues(ersatz);
        assertThat(ersatz.getSteuerart()).isEqualTo(BAULEISTUNG_13B);
        // Bewusst § 13b: kein gelber Hinweis, der Schalter bleibt
        assertUmstellung(mitSteuer.umstellung(ersatz), null, null, null, new BauleistungDto(true, null));
    }

    // ---------- Schalter und gelber Hinweis ----------

    @Test
    void schalterIstFreiWennAllesPasst_ohneGelbenHinweis() {
        assertUmstellung(mitSteuer.umstellung(dokument(ANGEBOT, null, REGEL)), null, null, null,
                new BauleistungDto(false, null));
        assertUmstellung(mitSteuer.umstellung(dokument(ANGEBOT, null, BAULEISTUNG_13B)), null, null, null,
                new BauleistungDto(true, null));
    }

    @Test
    void schalterNenntWasAmKundenFehlt_ausschaltenGehtTrotzdem() {
        var angebot = dokument(ANGEBOT, null, REGEL);
        angebot.setKunde(null);
        assertThat(mitSteuer.umstellung(angebot).bauleistung().sperrgrund())
                .isEqualTo("Wähl zuerst einen Kunden aus.");
        angebot.setKunde(kunde(KundenArt.PRIVAT, "DE123456789"));
        assertThat(mitSteuer.umstellung(angebot).bauleistung().sperrgrund())
                .isEqualTo("Geht nur bei Kunden, die als Firma angelegt sind.");
        angebot.setKunde(kunde(KundenArt.FIRMA, " "));
        assertThat(mitSteuer.umstellung(angebot).bauleistung().sperrgrund()).isEqualTo(OHNE_UST_ID_NR);

        angebot.wendeSteuerartAn(BAULEISTUNG_13B);
        assertThat(mitSteuer.umstellung(angebot).bauleistung()).isEqualTo(new BauleistungDto(true, null));
    }

    @Test
    void gestellteRechnungSperrtDenSchalter() {
        var ab = dokument(AUFTRAGSBESTAETIGUNG, null, REGEL);
        gestellt(ab, REGEL);
        var schluss = dokument(SCHLUSSRECHNUNG, ab, REGEL);
        schluss.setKunde(null); // die andere Rechnung lässt sich nicht beheben, sie geht vor
        assertUmstellung(mitSteuer.umstellung(schluss), null, null, null,
                new BauleistungDto(false, ANDERE_RECHNUNG));

        var bauAb = dokument(AUFTRAGSBESTAETIGUNG, null, BAULEISTUNG_13B);
        gestellt(bauAb, BAULEISTUNG_13B);
        assertUmstellung(mitSteuer.umstellung(dokument(SCHLUSSRECHNUNG, bauAb, BAULEISTUNG_13B)), null, null, null,
                new BauleistungDto(true, ANDERE_RECHNUNG));
    }

    @Test
    void vorgangSchlaegtInBeideRichtungenVor() {
        var ab = dokument(AUFTRAGSBESTAETIGUNG, null, BAULEISTUNG_13B);
        gestellt(ab, REGEL);
        assertUmstellung(mitSteuer.umstellung(dokument(SCHLUSSRECHNUNG, ab, BAULEISTUNG_13B)), REGEL,
                SteuerartVorschlagGrund.VORGANG, null, new BauleistungDto(true, null));

        var bauAb = dokument(AUFTRAGSBESTAETIGUNG, null, REGEL);
        gestellt(bauAb, BAULEISTUNG_13B);
        var schluss = dokument(SCHLUSSRECHNUNG, bauAb, REGEL);
        assertUmstellung(mitSteuer.umstellung(schluss), BAULEISTUNG_13B, SteuerartVorschlagGrund.VORGANG, null,
                new BauleistungDto(false, null));

        // Der Vorschlag ließe sich nicht annehmen: dann steht der Grund gleich dabei
        schluss.setKunde(kunde(KundenArt.FIRMA, null));
        assertUmstellung(mitSteuer.umstellung(schluss), BAULEISTUNG_13B, SteuerartVorschlagGrund.VORGANG,
                OHNE_UST_ID_NR, new BauleistungDto(false, OHNE_UST_ID_NR));
    }

    @Test
    void kleinunternehmerSiehtNieDenSchalter_nurDenVorschlagZurueck() {
        assertUmstellung(kleinunternehmer.umstellung(dokument(ANGEBOT, null, KLEINUNTERNEHMER)), null, null, null,
                null);
        assertUmstellung(kleinunternehmer.umstellung(dokument(ANGEBOT, null, REGEL)), KLEINUNTERNEHMER,
                SteuerartVorschlagGrund.FIRMENEINSTELLUNG, null, null);
        assertUmstellung(kleinunternehmer.umstellung(dokument(ANGEBOT, null, BAULEISTUNG_13B)), KLEINUNTERNEHMER,
                SteuerartVorschlagGrund.FIRMENEINSTELLUNG, null, null);
    }

    @Test
    void nichtMehrUmstellbar_keinSchalter() {
        var rechnung = dokument(RECHNUNG, null, BAULEISTUNG_13B);
        rechnung.setGebucht(true);
        assertUmstellung(mitSteuer.umstellung(rechnung), null, null, null, null);
    }

    // ---------- Umstellen erlaubt? ----------

    @Test
    void erlaubteZiele() {
        var regel = dokument(ANGEBOT, null, REGEL);
        var bau = dokument(ANGEBOT, null, BAULEISTUNG_13B);
        assertThat(mitSteuer.istErlaubtesZiel(regel, BAULEISTUNG_13B)).isTrue();
        assertThat(mitSteuer.istErlaubtesZiel(bau, REGEL)).isTrue();
        assertThat(mitSteuer.istErlaubtesZiel(regel, KLEINUNTERNEHMER)).isFalse();
        assertThat(kleinunternehmer.istErlaubtesZiel(regel, BAULEISTUNG_13B)).isFalse();
        assertThat(kleinunternehmer.istErlaubtesZiel(bau, KLEINUNTERNEHMER)).isTrue();
        // 19 % dürfte ein Kleinunternehmer nicht ausweisen (§ 14c UStG)
        assertThat(kleinunternehmer.istErlaubtesZiel(bau, REGEL)).isFalse();

        var ab = dokument(AUFTRAGSBESTAETIGUNG, null, BAULEISTUNG_13B);
        gestellt(ab, REGEL);
        assertThat(kleinunternehmer.istErlaubtesZiel(dokument(SCHLUSSRECHNUNG, ab, BAULEISTUNG_13B), REGEL)).isTrue();
        assertThat(kleinunternehmer.istErlaubtesZiel(dokument(ANGEBOT, null, KLEINUNTERNEHMER), REGEL)).isFalse();
    }

    @Test
    void sperrgrundPrueftDenKundenNurBeimEinschalten() {
        var angebot = dokument(ANGEBOT, null, REGEL);
        angebot.setKunde(kunde(KundenArt.FIRMA, null));
        assertThat(mitSteuer.sperrgrund(angebot, BAULEISTUNG_13B)).isEqualTo(OHNE_UST_ID_NR);
        assertThat(mitSteuer.sperrgrund(angebot, REGEL)).isNull();
    }

    // ---------- Buchen ----------

    @Test
    void buchenVerlangtPassendeKundenangaben() {
        var rechnung = dokument(RECHNUNG, null, BAULEISTUNG_13B);
        assertThatCode(() -> mitSteuer.pruefeBuchbar(rechnung)).doesNotThrowAnyException();

        rechnung.setKunde(kunde(KundenArt.FIRMA, null));
        assertThatThrownBy(() -> mitSteuer.pruefeBuchbar(rechnung))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode().value()).isEqualTo(400);
                    assertThat(e.getReason()).isEqualTo(OHNE_UST_ID_NR);
                });

        rechnung.wendeSteuerartAn(REGEL);
        assertThatCode(() -> mitSteuer.pruefeBuchbar(rechnung)).doesNotThrowAnyException();
    }

    @Test
    void stornoGutschriftUndAngebotBleibenFrei() {
        var original = gestellt(null, BAULEISTUNG_13B);
        for (var typ : List.of(STORNO, GUTSCHRIFT, ANGEBOT, AUFTRAGSBESTAETIGUNG)) {
            var frei = dokument(typ, original, BAULEISTUNG_13B);
            frei.setKunde(kunde(KundenArt.PRIVAT, null));
            assertThatCode(() -> mitSteuer.pruefeBuchbar(frei)).doesNotThrowAnyException();
        }
    }
}
