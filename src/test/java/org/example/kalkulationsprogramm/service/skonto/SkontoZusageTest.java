package org.example.kalkulationsprogramm.service.skonto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.DokumentFreigabe;
import org.example.kalkulationsprogramm.domain.FreigabeStatus;
import org.example.kalkulationsprogramm.domain.Skonto;
import org.example.kalkulationsprogramm.domain.SkontoModus;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.web.server.ResponseStatusException;

/** Was dem Kunden zugesagt ist, steht auch in der Rechnung (Issue #472). */
class SkontoZusageTest {

    private static final Skonto ZWEI_PROZENT = new Skonto(new BigDecimal("2"), 10);
    private static final Skonto FUENF_PROZENT = new Skonto(new BigDecimal("5"), 30);
    private static final String MELDUNG =
            "Im Angebot AN-2027-001 sind dem Kunden 2 % Skonto bei Zahlung in 10 Tagen zugesagt.";

    /** Die Einstellung sagt etwas anderes als das Angebot. */
    private static final SkontoVorgaben JE_KUNDE = TestSkonto.vorgaben(SkontoModus.JE_KUNDE, "1", 5);
    private static final SkontoVorgaben AUS = TestSkonto.vorgaben(SkontoModus.AUS, null, null);

    private static AusgangsGeschaeftsDokument dokument(AusgangsGeschaeftsDokumentTyp typ, String nummer,
            AusgangsGeschaeftsDokument vorgaenger) {
        AusgangsGeschaeftsDokument dokument = new AusgangsGeschaeftsDokument();
        dokument.setTyp(typ);
        dokument.setDokumentNummer(nummer);
        dokument.setVorgaenger(vorgaenger);
        return dokument;
    }

    private static AusgangsGeschaeftsDokument angebot(Skonto skonto) {
        AusgangsGeschaeftsDokument angebot = dokument(AusgangsGeschaeftsDokumentTyp.ANGEBOT, "AN-2027-001", null);
        angebot.legeSkontoFest(skonto);
        angebot.setVersandDatum(LocalDate.of(2027, 1, 2));
        return angebot;
    }

    private static AusgangsGeschaeftsDokument rechnung(AusgangsGeschaeftsDokument vorgaenger) {
        return dokument(AusgangsGeschaeftsDokumentTyp.RECHNUNG, null, vorgaenger);
    }

    private static SkontoWunsch aus(Boolean bestaetigt) {
        return new SkontoWunsch(false, null, null, bestaetigt);
    }

    private static SkontoWunsch an(String prozent, int tage, Boolean bestaetigt) {
        return new SkontoWunsch(true, new BigDecimal(prozent), tage, bestaetigt);
    }

    private static void erwarte409(ThrowingCallable aufruf) {
        assertThatThrownBy(aufruf).isInstanceOfSatisfying(ResponseStatusException.class, e -> {
            assertThat(e.getStatusCode().value()).isEqualTo(409);
            assertThat(e.getReason()).isEqualTo(MELDUNG);
        });
    }

    @ParameterizedTest
    @EnumSource(value = AusgangsGeschaeftsDokumentTyp.class,
            names = { "RECHNUNG", "TEILRECHNUNG", "ABSCHLAGSRECHNUNG", "SCHLUSSRECHNUNG" })
    void zusageLaeuftVomAngebotUeberDieAuftragsbestaetigungBisInJedeRechnung(AusgangsGeschaeftsDokumentTyp typ) {
        for (SkontoVorgaben vorgaben : new SkontoVorgaben[] { JE_KUNDE, AUS }) {
            AusgangsGeschaeftsDokument ab = dokument(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, "AB-1",
                    angebot(ZWEI_PROZENT));
            vorgaben.setzeFuerNeues(ab, SkontoWunsch.KEINE_ANGABE);
            AusgangsGeschaeftsDokument rechnung = dokument(typ, null, ab);
            vorgaben.setzeFuerNeues(rechnung, SkontoWunsch.KEINE_ANGABE);

            assertThat(ab.skonto()).isEqualTo(ZWEI_PROZENT);
            assertThat(rechnung.skonto()).isEqualTo(ZWEI_PROZENT);
            assertThat(rechnung.isSkontoFestgelegt()).isTrue();
        }
    }

    @Test
    void bewusstAbgeschaltetBleibtAbgeschaltet() {
        AusgangsGeschaeftsDokument rechnung = rechnung(angebot(Skonto.KEINES));

        JE_KUNDE.setzeFuerNeues(rechnung, SkontoWunsch.KEINE_ANGABE);

        assertThat(rechnung.skonto()).isEqualTo(Skonto.KEINES);
        assertThat(JE_KUNDE.zusage(rechnung)).isEmpty();
    }

    @Test
    void vorgaengerAusDerZeitDavorZaehltNicht() {
        AusgangsGeschaeftsDokument alt = dokument(AusgangsGeschaeftsDokumentTyp.ANGEBOT, "AN-2026-001", null);
        alt.setVersandDatum(LocalDate.of(2026, 12, 1));
        AusgangsGeschaeftsDokument rechnung = rechnung(alt);

        JE_KUNDE.setzeFuerNeues(rechnung, SkontoWunsch.KEINE_ANGABE);

        assertThat(rechnung.skonto()).isEqualTo(new Skonto(BigDecimal.ONE, 5));
        assertThat(JE_KUNDE.zusage(rechnung)).isEmpty();
    }

    /** Ein ausgedrucktes oder übergebenes Angebot trägt kein Kennzeichen, der Kunde kennt es trotzdem. */
    @Test
    void zugesagtIstWasImVorgaengerStehtEgalWieEsDenKundenErreichtHat() {
        AusgangsGeschaeftsDokument ausgedruckt = angebot(ZWEI_PROZENT);
        ausgedruckt.setVersandDatum(null);
        AusgangsGeschaeftsDokument rechnung = rechnung(ausgedruckt);

        assertThat(JE_KUNDE.zusage(rechnung)).get().satisfies(z -> {
            assertThat(z.dokumentNummer()).isEqualTo("AN-2027-001");
            assertThat(z.dokumentArt()).isEqualTo("Angebot");
            assertThat(z.skonto()).isEqualTo(ZWEI_PROZENT);
        });
        erwarte409(() -> JE_KUNDE.setzeFuerNeues(rechnung, aus(null)));

        ausgedruckt.setStorniert(true);
        assertThat(JE_KUNDE.zusage(rechnung)).isEmpty();
    }

    @Test
    void dasNaechsteFestgelegteDokumentGiltStornierteWerdenUebersprungen() {
        AusgangsGeschaeftsDokument ab = dokument(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, "AB-1",
                angebot(ZWEI_PROZENT));
        AusgangsGeschaeftsDokument rechnung = rechnung(ab);
        assertThat(JE_KUNDE.zusage(rechnung)).get().extracting(SkontoZusage::dokumentNummer)
                .isEqualTo("AN-2027-001");

        ab.legeSkontoFest(FUENF_PROZENT);
        assertThat(JE_KUNDE.zusage(rechnung)).get().extracting(SkontoZusage::dokumentArt, SkontoZusage::skonto)
                .containsExactly("Auftragsbestätigung", FUENF_PROZENT);

        ab.legeSkontoFest(Skonto.KEINES);
        assertThat(JE_KUNDE.zusage(rechnung)).isEmpty();

        ab.setStorniert(true);
        assertThat(JE_KUNDE.zusage(rechnung)).get().extracting(SkontoZusage::skonto).isEqualTo(ZWEI_PROZENT);
    }

    @Test
    void kreisUndFehlenderVorgaengerBrechenNichts() {
        AusgangsGeschaeftsDokument a = dokument(AusgangsGeschaeftsDokumentTyp.ANGEBOT, "A", null);
        AusgangsGeschaeftsDokument b = dokument(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, "B", a);
        a.setVorgaenger(b);

        assertThat(JE_KUNDE.zusage(b)).isEmpty();
        assertThat(JE_KUNDE.zusage(rechnung(null))).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({ "1.99, 10", "2, 9", "3, 9", "1, 30" })
    void schlechterVerlangtEineBestaetigung(String prozent, int tage) {
        AusgangsGeschaeftsDokument rechnung = rechnung(angebot(ZWEI_PROZENT));
        JE_KUNDE.setzeFuerNeues(rechnung, SkontoWunsch.KEINE_ANGABE);

        erwarte409(() -> JE_KUNDE.aendere(rechnung, an(prozent, tage, null)));
        erwarte409(() -> JE_KUNDE.aendere(rechnung, aus(false)));
        erwarte409(() -> JE_KUNDE.setzeFuerNeues(rechnung(angebot(ZWEI_PROZENT)), an(prozent, tage, null)));
        assertThat(rechnung.skonto()).isEqualTo(ZWEI_PROZENT);

        JE_KUNDE.aendere(rechnung, an(prozent, tage, true));
        assertThat(rechnung.skonto()).isEqualTo(new Skonto(new BigDecimal(prozent), tage));
    }

    @Test
    void besserGehtOhneRueckfrage() {
        AusgangsGeschaeftsDokument rechnung = rechnung(angebot(ZWEI_PROZENT));

        JE_KUNDE.setzeFuerNeues(rechnung, an("2", 14, null));
        JE_KUNDE.aendere(rechnung, an("5", 30, null));

        assertThat(rechnung.skonto()).isEqualTo(FUENF_PROZENT);
    }

    @Test
    void bestaetigungGiltNurFuerDieBestaetigtenWerte() {
        AusgangsGeschaeftsDokument rechnung = rechnung(angebot(ZWEI_PROZENT));
        JE_KUNDE.setzeFuerNeues(rechnung, an("1.5", 10, true));

        JE_KUNDE.aendere(rechnung, an("1.5", 10, null));
        erwarte409(() -> JE_KUNDE.aendere(rechnung, an("1", 10, null)));
        erwarte409(() -> JE_KUNDE.aendere(rechnung, aus(null)));

        JE_KUNDE.aendere(rechnung, aus(true));
        JE_KUNDE.aendere(rechnung, aus(null));
        JE_KUNDE.aendere(rechnung, an("1", 10, null));
        assertThat(rechnung.skonto()).isEqualTo(new Skonto(BigDecimal.ONE, 10));
    }

    @Test
    void bestaetigteAbweichungAmVorgaengerGiltFuerDieFolgedokumenteWeiter() {
        AusgangsGeschaeftsDokument ab = dokument(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, "AB-1",
                angebot(ZWEI_PROZENT));
        JE_KUNDE.setzeFuerNeues(ab, aus(true));
        AusgangsGeschaeftsDokument rechnung = rechnung(ab);

        JE_KUNDE.setzeFuerNeues(rechnung, SkontoWunsch.KEINE_ANGABE);
        JE_KUNDE.aendere(rechnung, aus(null));
        assertThat(rechnung.skonto()).isEqualTo(Skonto.KEINES);

        // Auch wenn die Auftragsbestätigung storniert ist und wieder das Angebot zählt
        ab.setStorniert(true);
        AusgangsGeschaeftsDokument zweite = rechnung(ab);
        JE_KUNDE.setzeFuerNeues(zweite, SkontoWunsch.KEINE_ANGABE);
        assertThat(zweite.skonto()).isEqualTo(Skonto.KEINES);
    }

    /** Der Ersatz übernimmt das Skonto der stornierten Rechnung; war es schlechter als zugesagt, zählt die Zusage. */
    @Test
    void automatischerWegNimmtDieZusageStattEinerUnbestaetigtenVerschlechterung() {
        AusgangsGeschaeftsDokument angebot = angebot(ZWEI_PROZENT);
        AusgangsGeschaeftsDokument storniert = rechnung(angebot);
        storniert.legeSkontoFest(Skonto.KEINES);
        AusgangsGeschaeftsDokument ersatz = rechnung(angebot);
        ersatz.setErsatzFuer(storniert);

        JE_KUNDE.setzeFuerNeues(ersatz, SkontoWunsch.KEINE_ANGABE);

        assertThat(ersatz.skonto()).isEqualTo(ZWEI_PROZENT);
    }

    /** Dokument von vor V495: Der Editor schickt bei jedem Speichern {@code skontoAktiv: false} mit. */
    @Test
    void altesDokumentUnveraendertGespeichertLegtNichtsFest() {
        AusgangsGeschaeftsDokument alt = dokument(AusgangsGeschaeftsDokumentTyp.ANGEBOT, "AN-2026-001", null);

        JE_KUNDE.aendere(alt, aus(null));

        assertThat(alt.isSkontoFestgelegt()).isFalse();
        AusgangsGeschaeftsDokument rechnung = rechnung(alt);
        JE_KUNDE.setzeFuerNeues(rechnung, SkontoWunsch.KEINE_ANGABE);
        assertThat(rechnung.skonto()).isEqualTo(new Skonto(BigDecimal.ONE, 5));

        // Erst eine echte Entscheidung zählt, danach auch das Abschalten
        JE_KUNDE.aendere(alt, an("2", 10, null));
        JE_KUNDE.aendere(alt, aus(null));
        assertThat(alt.isSkontoFestgelegt()).isTrue();
    }

    @Test
    void altesDokumentMitZusageFragtTrotzdemNach() {
        AusgangsGeschaeftsDokument alt = rechnung(angebot(ZWEI_PROZENT));

        erwarte409(() -> JE_KUNDE.aendere(alt, aus(null)));
        JE_KUNDE.aendere(alt, aus(true));

        assertThat(alt.isSkontoFestgelegt()).isTrue();
        assertThat(alt.skonto()).isEqualTo(Skonto.KEINES);
    }

    @Test
    void ausgeschaltetLaesstSichDieZusageWiederHerstellenAberNichtsNeuesEintragen() {
        AusgangsGeschaeftsDokument rechnung = rechnung(angebot(ZWEI_PROZENT));
        AUS.setzeFuerNeues(rechnung, aus(true));
        assertThat(rechnung.skonto()).isEqualTo(Skonto.KEINES);

        assertThatThrownBy(() -> AUS.aendere(rechnung, an("3", 10, true)))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(403));
        AUS.aendere(rechnung, an("2", 10, null));
        assertThat(rechnung.skonto()).isEqualTo(ZWEI_PROZENT);

        // Der Editor schickt beim ersten Speichern das übernommene Skonto ausdrücklich mit
        AusgangsGeschaeftsDokument neu = rechnung(angebot(ZWEI_PROZENT));
        AUS.setzeFuerNeues(neu, an("2", 10, null));
        assertThat(neu.skonto()).isEqualTo(ZWEI_PROZENT);
    }

    @Test
    void aeltererStandBrichtKeineZusage() {
        AusgangsGeschaeftsDokument rechnung = rechnung(angebot(ZWEI_PROZENT));
        JE_KUNDE.setzeFuerNeues(rechnung, SkontoWunsch.KEINE_ANGABE);

        assertThat(JE_KUNDE.ausStand(rechnung, Skonto.KEINES)).isEqualTo(ZWEI_PROZENT);
        assertThat(JE_KUNDE.ausStand(rechnung, FUENF_PROZENT)).isEqualTo(FUENF_PROZENT);
    }

    /** Zwischen Versand und Annahme wurde das Angebot geändert: Es zählt, was der Kunde gesehen und angenommen hat. */
    @Test
    void onlineAngenommenZaehltDasSkontoDerFreigabe() {
        AusgangsGeschaeftsDokument angebot = angebot(Skonto.KEINES);
        angebot.setId(1L);
        angebot.setDigitalAngenommen(true);
        SkontoVorgaben vorgaben = mitFreigaben(freigabe(FreigabeStatus.REVOKED, FUENF_PROZENT, true),
                freigabe(FreigabeStatus.ACCEPTED, ZWEI_PROZENT, true));
        AusgangsGeschaeftsDokument rechnung = rechnung(angebot);

        vorgaben.setzeFuerNeues(rechnung, SkontoWunsch.KEINE_ANGABE);

        assertThat(rechnung.skonto()).isEqualTo(ZWEI_PROZENT);
        assertThat(vorgaben.zusage(rechnung)).get().extracting(SkontoZusage::skonto).isEqualTo(ZWEI_PROZENT);
        erwarte409(() -> vorgaben.aendere(rechnung, aus(null)));
    }

    @Test
    void ohneSkontoAngenommenIstNichtsZugesagtAlteFreigabenZaehlenNicht() {
        AusgangsGeschaeftsDokument angebot = angebot(ZWEI_PROZENT);
        angebot.setId(1L);
        angebot.setDigitalAngenommen(true);
        AusgangsGeschaeftsDokument rechnung = rechnung(angebot);
        SkontoVorgaben ohne = mitFreigaben(freigabe(FreigabeStatus.ACCEPTED, Skonto.KEINES, true));

        ohne.setzeFuerNeues(rechnung, SkontoWunsch.KEINE_ANGABE);
        assertThat(rechnung.skonto()).isEqualTo(Skonto.KEINES);
        assertThat(ohne.zusage(rechnung)).isEmpty();

        assertThat(mitFreigaben(freigabe(FreigabeStatus.ACCEPTED, Skonto.KEINES, false)).zusage(rechnung)).get()
                .extracting(SkontoZusage::skonto).isEqualTo(ZWEI_PROZENT);
    }

    private static SkontoVorgaben mitFreigaben(DokumentFreigabe... freigaben) {
        FirmeninformationRepository firmen = mock(FirmeninformationRepository.class);
        return new SkontoVorgaben(firmen, TestSkonto.zusagen(freigaben));
    }

    private static DokumentFreigabe freigabe(FreigabeStatus status, Skonto skonto, boolean festgelegt) {
        DokumentFreigabe freigabe = new DokumentFreigabe();
        freigabe.setStatus(status);
        freigabe.setSkontoFestgelegt(festgelegt);
        freigabe.setSkontoProzent(skonto.prozent());
        freigabe.setSkontoTage(skonto.tage());
        return freigabe;
    }
}
