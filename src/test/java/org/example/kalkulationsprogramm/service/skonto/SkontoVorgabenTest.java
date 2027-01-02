package org.example.kalkulationsprogramm.service.skonto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.KundenSkontoRegel;
import org.example.kalkulationsprogramm.domain.Skonto;
import org.example.kalkulationsprogramm.domain.SkontoModus;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;
import org.example.kalkulationsprogramm.repository.KundeRepository;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.server.ResponseStatusException;

class SkontoVorgabenTest {

    private static final Skonto FIRMA = new Skonto(new BigDecimal("2"), 10);
    private static final Skonto EIGENES = new Skonto(new BigDecimal("3"), 14);
    private static final SkontoVorgaben AUS = TestSkonto.vorgaben(SkontoModus.AUS, "2", 10);
    private static final SkontoVorgaben FUER_ALLE = TestSkonto.vorgaben(SkontoModus.FUER_ALLE, "2", 10);
    private static final SkontoVorgaben JE_KUNDE = TestSkonto.vorgaben(SkontoModus.JE_KUNDE, "2", 10);

    private static Kunde kunde(KundenSkontoRegel regel, Skonto skonto) {
        Kunde kunde = new Kunde();
        kunde.setName("Max Mustermann");
        kunde.setSkontoRegel(regel);
        kunde.setSkontoProzent(skonto.prozent());
        kunde.setSkontoTage(skonto.tage());
        return kunde;
    }

    private static Skonto von(Kunde kunde) {
        return new Skonto(kunde.getSkontoProzent(), kunde.getSkontoTage());
    }

    private static void erwarte(int status, String meldung, ThrowingCallable aufruf) {
        assertThatThrownBy(aufruf).isInstanceOfSatisfying(ResponseStatusException.class, e -> {
            assertThat(e.getStatusCode().value()).isEqualTo(status);
            assertThat(e.getReason()).isEqualTo(meldung);
        });
    }

    private static SkontoWunsch an(String prozent, Integer tage) {
        return new SkontoWunsch(true, prozent == null ? null : new BigDecimal(prozent), tage, null);
    }

    @Nested
    class FuerNeueRechnung {

        @Test
        void ausgeschaltetGiltNieEinSkonto() {
            SkontoVorgaben.Vorgabe vorgabe = AUS.fuer(kunde(KundenSkontoRegel.EIGENES, EIGENES));

            assertThat(vorgabe.skonto()).isEqualTo(Skonto.KEINES);
            assertThat(vorgabe.herkunft()).isEqualTo(SkontoHerkunft.EINSTELLUNGEN);
        }

        @Test
        void fuerAlleZaehltNurDieEinstellung() {
            SkontoVorgaben.Vorgabe vorgabe = FUER_ALLE.fuer(kunde(KundenSkontoRegel.KEIN, Skonto.KEINES));

            assertThat(vorgabe.skonto()).isEqualTo(FIRMA);
            assertThat(vorgabe.herkunft()).isEqualTo(SkontoHerkunft.EINSTELLUNGEN);
        }

        @Test
        void jeKundeEntscheidetDieRegelDesKunden() {
            assertThat(JE_KUNDE.fuer(kunde(KundenSkontoRegel.STANDARD, Skonto.KEINES)))
                    .isEqualTo(new SkontoVorgaben.Vorgabe(FIRMA, SkontoHerkunft.EINSTELLUNGEN));
            assertThat(JE_KUNDE.fuer(kunde(KundenSkontoRegel.EIGENES, EIGENES)))
                    .isEqualTo(new SkontoVorgaben.Vorgabe(EIGENES, SkontoHerkunft.KUNDE));
            assertThat(JE_KUNDE.fuer(kunde(KundenSkontoRegel.KEIN, Skonto.KEINES)))
                    .isEqualTo(new SkontoVorgaben.Vorgabe(Skonto.KEINES, SkontoHerkunft.KUNDE));
            assertThat(JE_KUNDE.fuer(null).skonto()).isEqualTo(FIRMA);
        }

        @Test
        void ohneFirmendatenIstSkontoAus() {
            FirmeninformationRepository leer = mock(FirmeninformationRepository.class);
            when(leer.findFirmeninformation()).thenReturn(Optional.empty());

            assertThat(new SkontoVorgaben(leer, TestSkonto.zusagen(), mock(KundeRepository.class)).fuer(new Kunde())
                    .skonto()).isEqualTo(Skonto.KEINES);
        }
    }

    @Nested
    class AmKunden {

        @Test
        void eigenesWirdGespeichertUndBeiAnderenRegelnGeleert() {
            Kunde kunde = new Kunde();

            JE_KUNDE.uebernimmAmKunden(kunde, "EIGENES", new BigDecimal("3"), 14);
            assertThat(kunde.getSkontoRegel()).isEqualTo(KundenSkontoRegel.EIGENES);
            assertThat(von(kunde)).isEqualTo(EIGENES);

            JE_KUNDE.uebernimmAmKunden(kunde, "KEIN", new BigDecimal("3"), 14);
            assertThat(kunde.getSkontoRegel()).isEqualTo(KundenSkontoRegel.KEIN);
            assertThat(von(kunde)).isEqualTo(Skonto.KEINES);
        }

        @ParameterizedTest
        @EnumSource(SkontoModus.class)
        void ohneAngabeBleibtDerStand(SkontoModus modus) {
            Kunde kunde = kunde(KundenSkontoRegel.EIGENES, EIGENES);

            TestSkonto.vorgaben(modus, "2", 10).uebernimmAmKunden(kunde, null, null, null);

            assertThat(kunde.getSkontoRegel()).isEqualTo(KundenSkontoRegel.EIGENES);
            assertThat(von(kunde)).isEqualTo(EIGENES);
        }

        @Test
        void gesperrtJeNachModusMitEigenerMeldung() {
            Kunde kunde = kunde(KundenSkontoRegel.STANDARD, Skonto.KEINES);

            erwarte(403, SkontoVorgaben.AUSGESCHALTET,
                    () -> AUS.uebernimmAmKunden(kunde, "EIGENES", new BigDecimal("3"), 14));
            erwarte(403, SkontoVorgaben.FUER_ALLE_FESTGELEGT,
                    () -> FUER_ALLE.uebernimmAmKunden(kunde, "KEIN", null, null));
            assertThat(kunde.getSkontoRegel()).isEqualTo(KundenSkontoRegel.STANDARD);
            assertThat(SkontoVorgaben.AUSGESCHALTET)
                    .isEqualTo("Skonto ist in den Einstellungen ausgeschaltet. Einschalten kann es nur ein Admin.");
            assertThat(SkontoVorgaben.FUER_ALLE_FESTGELEGT).isEqualTo("Das Skonto ist in den Einstellungen für alle "
                    + "Kunden festgelegt. Ändern kann es dort nur ein Admin.");
        }

        @ParameterizedTest
        @EnumSource(value = SkontoModus.class, names = { "AUS", "FUER_ALLE" })
        void unveraenderteWerteSindKeinFehler(SkontoModus modus) {
            SkontoVorgaben vorgaben = TestSkonto.vorgaben(modus, "2", 10);
            Kunde mitEigenem = kunde(KundenSkontoRegel.EIGENES, EIGENES);

            assertThatCode(() -> vorgaben.uebernimmAmKunden(mitEigenem, "EIGENES", new BigDecimal("3.00"), 14))
                    .doesNotThrowAnyException();
            assertThatCode(() -> vorgaben.uebernimmAmKunden(new Kunde(), "STANDARD", null, null))
                    .doesNotThrowAnyException();
        }

        @ParameterizedTest
        @ValueSource(strings = { "", "eigenes", "<script>alert(1)</script>", "'; DROP TABLE kunde;--" })
        void unbekannteRegelGibt400(String regel) {
            erwarte(400, SkontoVorgaben.REGEL_UNBEKANNT,
                    () -> JE_KUNDE.uebernimmAmKunden(new Kunde(), regel, null, null));
        }

        @ParameterizedTest
        @CsvSource({ ", 10", "2, ", "0, 10", "20.01, 10", "2, 0", "2, 366" })
        void eigenesVerlangtGueltigeWerte(BigDecimal prozent, Integer tage) {
            assertThatThrownBy(() -> JE_KUNDE.uebernimmAmKunden(new Kunde(), "EIGENES", prozent, tage))
                    .isInstanceOfSatisfying(ResponseStatusException.class,
                            e -> assertThat(e.getStatusCode().value()).isEqualTo(400));
        }
    }

    @Nested
    class AufDerRechnung {

        private AusgangsGeschaeftsDokument dokument(AusgangsGeschaeftsDokumentTyp typ) {
            AusgangsGeschaeftsDokument dokument = new AusgangsGeschaeftsDokument();
            dokument.setTyp(typ);
            return dokument;
        }

        private AusgangsGeschaeftsDokument mit(Skonto skonto) {
            AusgangsGeschaeftsDokument dokument = dokument(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
            dokument.uebernimmSkonto(skonto);
            return dokument;
        }

        @ParameterizedTest
        @EnumSource(AusgangsGeschaeftsDokumentTyp.class)
        void angeboteAuftraegeUndRechnungenBekommenDieVorgabe(AusgangsGeschaeftsDokumentTyp typ) {
            AusgangsGeschaeftsDokument dokument = dokument(typ);

            FUER_ALLE.setzeFuerNeues(dokument, SkontoWunsch.KEINE_ANGABE);

            boolean mitSkonto = switch (typ) {
                case ANGEBOT, NACHTRAGSANGEBOT, AUFTRAGSBESTAETIGUNG, RECHNUNG, TEILRECHNUNG, ABSCHLAGSRECHNUNG, SCHLUSSRECHNUNG -> true;
                default -> false;
            };
            assertThat(dokument.skonto()).isEqualTo(mitSkonto ? FIRMA : Skonto.KEINES);
        }

        @Test
        void eigeneAngabeGehtVorVorgabe() {
            AusgangsGeschaeftsDokument an = dokument(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
            FUER_ALLE.setzeFuerNeues(an, an("3", 14));
            AusgangsGeschaeftsDokument ab = dokument(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
            FUER_ALLE.setzeFuerNeues(ab, new SkontoWunsch(false, new BigDecimal("3"), 14, null));

            assertThat(an.skonto()).isEqualTo(EIGENES);
            assertThat(ab.skonto()).isEqualTo(Skonto.KEINES);
        }

        @Test
        void ersatzNachStornoUebernimmtDasSkontoAuchWennAus() {
            AusgangsGeschaeftsDokument ersatz = dokument(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
            ersatz.setErsatzFuer(mit(EIGENES));
            JE_KUNDE.setzeFuerNeues(ersatz, SkontoWunsch.KEINE_ANGABE);
            assertThat(ersatz.skonto()).isEqualTo(EIGENES);

            AusgangsGeschaeftsDokument ohne = dokument(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
            ohne.setErsatzFuer(mit(Skonto.KEINES));
            FUER_ALLE.setzeFuerNeues(ohne, SkontoWunsch.KEINE_ANGABE);
            assertThat(ohne.skonto()).isEqualTo(Skonto.KEINES);

            AusgangsGeschaeftsDokument beiAus = dokument(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
            beiAus.setErsatzFuer(mit(EIGENES));
            AUS.setzeFuerNeues(beiAus, SkontoWunsch.KEINE_ANGABE);
            assertThat(beiAus.skonto()).isEqualTo(EIGENES);
        }

        @Test
        void ausgeschaltetLaesstSichKeinSkontoEintragen() {
            erwarte(403, SkontoVorgaben.AUSGESCHALTET, () -> AUS.setzeFuerNeues(
                    dokument(AusgangsGeschaeftsDokumentTyp.RECHNUNG), an("2", 10)));
            erwarte(403, SkontoVorgaben.AUSGESCHALTET, () -> AUS.aendere(mit(Skonto.KEINES), an("2", 10)));
            erwarte(403, SkontoVorgaben.AUSGESCHALTET, () -> AUS.aendere(mit(FIRMA), an("3", 10)));
        }

        @Test
        void ausgeschaltetBleibtEinEntwurfUndLaesstSichAbschalten() {
            AusgangsGeschaeftsDokument entwurf = mit(FIRMA);

            AUS.aendere(entwurf, an("2.00", 10));
            AUS.aendere(entwurf, SkontoWunsch.KEINE_ANGABE);
            assertThat(entwurf.skonto()).isEqualTo(FIRMA);

            AUS.aendere(entwurf, new SkontoWunsch(false, null, null, null));
            assertThat(entwurf.skonto()).isEqualTo(Skonto.KEINES);
        }

        @Test
        void aendernPrueftDieWerteUndIgnoriertAndereDokumente() {
            AusgangsGeschaeftsDokument rechnung = mit(FIRMA);
            erwarte(400, SkontoEingabe.UNVOLLSTAENDIG, () -> JE_KUNDE.aendere(rechnung, an(null, 10)));
            erwarte(400, SkontoEingabe.PROZENT_UNGUELTIG, () -> JE_KUNDE.aendere(rechnung, an("21", 10)));
            erwarte(400, SkontoEingabe.TAGE_UNGUELTIG, () -> JE_KUNDE.aendere(rechnung, an("2", 0)));

            AusgangsGeschaeftsDokument gutschrift = dokument(AusgangsGeschaeftsDokumentTyp.GUTSCHRIFT);
            JE_KUNDE.aendere(gutschrift, an("2", 10));
            assertThat(gutschrift.skonto()).isEqualTo(Skonto.KEINES);
        }

        private static Skonto ausStand(SkontoVorgaben vorgaben, AusgangsGeschaeftsDokument dokument, Skonto stand) {
            vorgaben.uebernimmAusStand(dokument, stand);
            return dokument.skonto();
        }

        @Test
        void aelterenStandZurueckholenBringtBeiAusKeinSkontoZurueck() {
            assertThat(ausStand(AUS, mit(Skonto.KEINES), FIRMA)).isEqualTo(Skonto.KEINES);
            assertThat(ausStand(AUS, mit(FIRMA), FIRMA)).isEqualTo(FIRMA);
            assertThat(ausStand(JE_KUNDE, mit(Skonto.KEINES), FIRMA)).isEqualTo(FIRMA);
        }
    }
}
