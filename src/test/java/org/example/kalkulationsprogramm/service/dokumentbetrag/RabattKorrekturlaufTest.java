package org.example.kalkulationsprogramm.service.dokumentbetrag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentAuditService;
import org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Korrekturlauf für Rabatt-Altbestände (aus {@code AusgangsGeschaeftsDokumentServiceTest}
 * hierher gezogen, als der Lauf eine eigene Klasse bekam).
 */
@ExtendWith(MockitoExtension.class)
class RabattKorrekturlaufTest {

    @Mock private AusgangsGeschaeftsDokumentRepository dokumentRepository;
    @Mock private ProjektDokumentRepository projektDokumentRepository;
    @Mock private FrontendUserProfileRepository frontendUserProfileRepository;
    @Mock private AusgangsGeschaeftsDokumentAuditService auditService;
    @Mock private ProjektpreisService projektpreisService;

    private RabattKorrekturlauf lauf;

    @BeforeEach
    void setUp() {
        lauf = new RabattKorrekturlauf(dokumentRepository, projektDokumentRepository,
                frontendUserProfileRepository, auditService, projektpreisService);
    }

    /**
     * Korrekturlauf fuer Altbestaende: Dokumente, die vor dem Rabatt-Fix gespeichert
     * wurden, tragen einen betragNetto ohne Pauschalrabatt. Der Lauf rechnet ihn aus
     * positionenJson nach.
     *
     * DSGVO: ausschliesslich Dummy-Daten.
     */
    @Nested
    class RabattBetraegeKorrigieren {

        private AusgangsGeschaeftsDokument dokument(AusgangsGeschaeftsDokumentTyp typ,
                                                    String nummer,
                                                    String positionenJson,
                                                    String betragNetto) {
            AusgangsGeschaeftsDokument d = new AusgangsGeschaeftsDokument();
            d.setId(1L);
            d.setTyp(typ);
            d.setDokumentNummer(nummer);
            d.setPositionenJson(positionenJson);
            d.setBetragNetto(betragNetto != null ? new BigDecimal(betragNetto) : null);
            d.setMwstSatz(new BigDecimal("0.19"));
            // Bewusst ohne Projekt: dann entfaellt die Projektpreis-Neuberechnung und
            // der Test bleibt auf den Korrekturlauf fokussiert.
            return d;
        }

        /** 3412,20 minus 3% Pauschalrabatt = 3309,83 netto -> 3938,70 brutto. */
        private static final String JSON_MIT_PAUSCHALRABATT = """
                {"blocks":[
                  {"id":"s1","type":"SERVICE","title":"Geländer","quantity":1,"price":3412.20}
                ],"globalRabatt":3}
                """;

        private static final String JSON_OHNE_RABATT = """
                {"blocks":[
                  {"id":"s1","type":"SERVICE","title":"Tür","quantity":2,"price":100}
                ]}
                """;

        @Test
        void rechnetPauschalrabattNachUndSchreibtAudit() {
            AusgangsGeschaeftsDokument d =
                    dokument(AusgangsGeschaeftsDokumentTyp.RECHNUNG, "RE-2026/08/00032",
                            JSON_MIT_PAUSCHALRABATT, "3412.20");
            when(dokumentRepository.findAll()).thenReturn(List.of(d));
            when(dokumentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(projektDokumentRepository.findGeschaeftsdokumenteByDokumentid("RE-2026/08/00032"))
                    .thenReturn(List.of());

            var ergebnis = lauf.korrigiereRabattBetraege(null, "127.0.0.1");

            assertThat(ergebnis.geprueft()).isEqualTo(1);
            assertThat(ergebnis.korrigiert()).isEqualTo(1);
            assertThat(d.getBetragNetto()).isEqualByComparingTo("3309.83");
            assertThat(d.getBetragBrutto()).isEqualByComparingTo("3938.70");
            verify(auditService).protokolliereAenderung(eq(d), eq(null), any(), eq("127.0.0.1"));
        }

        @Test
        void schreibtDenAusloesendenBenutzerInDenAuditEintrag() {
            AusgangsGeschaeftsDokument d =
                    dokument(AusgangsGeschaeftsDokumentTyp.RECHNUNG, "RE-1",
                            JSON_MIT_PAUSCHALRABATT, "3412.20");
            FrontendUserProfile admin = new FrontendUserProfile();
            admin.setId(42L);

            when(dokumentRepository.findAll()).thenReturn(List.of(d));
            when(dokumentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(projektDokumentRepository.findGeschaeftsdokumenteByDokumentid("RE-1"))
                    .thenReturn(List.of());
            when(frontendUserProfileRepository.findById(42L)).thenReturn(Optional.of(admin));

            lauf.korrigiereRabattBetraege(42L, "10.0.0.5");

            // GoBD: Bei einer Aenderung an festgeschriebenen Belegen ist das "wer"
            // der wichtigste Teil des Eintrags — nicht "system".
            verify(auditService).protokolliereAenderung(eq(d), eq(admin), any(), eq("10.0.0.5"));
        }

        @Test
        void ziehtDenOffenenPostenNach() {
            AusgangsGeschaeftsDokument d =
                    dokument(AusgangsGeschaeftsDokumentTyp.RECHNUNG, "RE-2026/08/00032",
                            JSON_MIT_PAUSCHALRABATT, "3412.20");
            ProjektGeschaeftsdokument posten = new ProjektGeschaeftsdokument();
            posten.setBruttoBetrag(new BigDecimal("4060.52"));

            when(dokumentRepository.findAll()).thenReturn(List.of(d));
            when(dokumentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(projektDokumentRepository.findGeschaeftsdokumenteByDokumentid("RE-2026/08/00032"))
                    .thenReturn(List.of(posten));

            lauf.korrigiereRabattBetraege(null, null);

            // Der Offene-Posten-Eintrag traegt eine eigene Kopie des Bruttobetrags.
            assertThat(posten.getBruttoBetrag()).isEqualByComparingTo("3938.70");
            verify(projektDokumentRepository).save(posten);
        }

        @Test
        void laesstDokumenteOhneRabattUnangetastet() {
            AusgangsGeschaeftsDokument d =
                    dokument(AusgangsGeschaeftsDokumentTyp.RECHNUNG, "RE-1", JSON_OHNE_RABATT, "999.00");
            when(dokumentRepository.findAll()).thenReturn(List.of(d));

            var ergebnis = lauf.korrigiereRabattBetraege(null, null);

            assertThat(ergebnis.geprueft()).isZero();
            assertThat(ergebnis.korrigiert()).isZero();
            assertThat(d.getBetragNetto()).isEqualByComparingTo("999.00");
            verify(dokumentRepository, never()).save(any());
            verifyNoInteractions(auditService);
        }

        @Test
        void istIdempotent_zweiterLaufKorrigiertNichtsMehr() {
            AusgangsGeschaeftsDokument d =
                    dokument(AusgangsGeschaeftsDokumentTyp.RECHNUNG, "RE-1",
                            JSON_MIT_PAUSCHALRABATT, "3309.83");
            when(dokumentRepository.findAll()).thenReturn(List.of(d));

            var ergebnis = lauf.korrigiereRabattBetraege(null, null);

            assertThat(ergebnis.geprueft()).isEqualTo(1);
            assertThat(ergebnis.korrigiert()).isZero();
            verify(dokumentRepository, never()).save(any());
            verifyNoInteractions(auditService);
        }

        @Test
        void ueberspringtTypenDerenBetragNichtAusPositionenFolgt() {
            // Abschlagsrechnung: Betrag gibt der Benutzer frei vor.
            // Schlussrechnung: Betrag ist der Restbetrag aus dem Abrechnungsverlauf.
            // Storno: Betrag ist das negierte Original.
            AusgangsGeschaeftsDokument abschlag =
                    dokument(AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG, "AR-1",
                            JSON_MIT_PAUSCHALRABATT, "3412.20");
            AusgangsGeschaeftsDokument schluss =
                    dokument(AusgangsGeschaeftsDokumentTyp.SCHLUSSRECHNUNG, "SR-1",
                            JSON_MIT_PAUSCHALRABATT, "3412.20");
            AusgangsGeschaeftsDokument storno =
                    dokument(AusgangsGeschaeftsDokumentTyp.STORNO, "ST-1",
                            JSON_MIT_PAUSCHALRABATT, "-3412.20");
            when(dokumentRepository.findAll()).thenReturn(List.of(abschlag, schluss, storno));

            var ergebnis = lauf.korrigiereRabattBetraege(null, null);

            assertThat(ergebnis.geprueft()).isZero();
            assertThat(ergebnis.korrigiert()).isZero();
            verify(dokumentRepository, never()).save(any());
        }

        @Test
        void fasstDigitalAngenommeneDokumenteNichtAn() {
            // Der Kunde hat genau diesen Betrag bestaetigt. Bei einer AB mit
            // mitbeauftragten Alternativen setzt DokumentFreigabeService den
            // betragNetto ausserdem explizit — aus den Positionen nicht reproduzierbar.
            AusgangsGeschaeftsDokument d =
                    dokument(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, "AB-1",
                            JSON_MIT_PAUSCHALRABATT, "3412.20");
            d.setDigitalAngenommen(true);
            when(dokumentRepository.findAll()).thenReturn(List.of(d));

            var ergebnis = lauf.korrigiereRabattBetraege(null, null);

            assertThat(ergebnis.geprueft()).isZero();
            assertThat(d.getBetragNetto()).isEqualByComparingTo("3412.20");
            verify(dokumentRepository, never()).save(any());
        }

        @Test
        void schreibtNichtWegenEinesEinzelnenCents() {
            // Ein echter Rabatt-Fehler ist r% der Summe. Ein Cent Abweichung stammt aus
            // einer Rundungsdifferenz und rechtfertigt keine Aenderung an einem
            // festgeschriebenen Beleg.
            AusgangsGeschaeftsDokument d =
                    dokument(AusgangsGeschaeftsDokumentTyp.RECHNUNG, "RE-1",
                            JSON_MIT_PAUSCHALRABATT, "3309.84");
            when(dokumentRepository.findAll()).thenReturn(List.of(d));

            var ergebnis = lauf.korrigiereRabattBetraege(null, null);

            assertThat(ergebnis.geprueft()).isEqualTo(1);
            assertThat(ergebnis.korrigiert()).isZero();
            verify(dokumentRepository, never()).save(any());
        }

        @Test
        void ueberspringtStornierteDokumente() {
            AusgangsGeschaeftsDokument d =
                    dokument(AusgangsGeschaeftsDokumentTyp.RECHNUNG, "RE-1",
                            JSON_MIT_PAUSCHALRABATT, "3412.20");
            d.setStorniert(true);
            when(dokumentRepository.findAll()).thenReturn(List.of(d));

            var ergebnis = lauf.korrigiereRabattBetraege(null, null);

            assertThat(ergebnis.geprueft()).isZero();
            verify(dokumentRepository, never()).save(any());
        }

        @Test
        void korrigiertAuchGebuchteDokumente_weilSonstGenauDieseFalschBlieben() {
            AusgangsGeschaeftsDokument d =
                    dokument(AusgangsGeschaeftsDokumentTyp.RECHNUNG, "RE-1",
                            JSON_MIT_PAUSCHALRABATT, "3412.20");
            d.setGebucht(true);
            when(dokumentRepository.findAll()).thenReturn(List.of(d));
            when(dokumentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(projektDokumentRepository.findGeschaeftsdokumenteByDokumentid("RE-1"))
                    .thenReturn(List.of());

            var ergebnis = lauf.korrigiereRabattBetraege(null, null);

            assertThat(ergebnis.korrigiert()).isEqualTo(1);
            assertThat(d.getBetragNetto()).isEqualByComparingTo("3309.83");
        }

        @Test
        void ignoriertDokumenteOhnePositionenJson() {
            AusgangsGeschaeftsDokument d =
                    dokument(AusgangsGeschaeftsDokumentTyp.RECHNUNG, "RE-1", null, "100.00");
            AusgangsGeschaeftsDokument leer =
                    dokument(AusgangsGeschaeftsDokumentTyp.RECHNUNG, "RE-2", "   ", "100.00");
            when(dokumentRepository.findAll()).thenReturn(List.of(d, leer));

            assertThat(lauf.korrigiereRabattBetraege(null, null).geprueft()).isZero();
        }
    }

    /**
     * Erkennung, ob ein positionenJson ueberhaupt einen Rabatt traegt. Grenzt den
     * Korrekturlauf eng ein: ohne Rabatt gibt es den Bug nicht.
     *
     * DSGVO: ausschliesslich Dummy-Daten.
     */
    @Nested
    class RabattErkennung {

        @Test
        void erkenntDokumentPauschalrabatt() {
            assertThat(lauf.enthaeltRabatt("""
                    {"blocks":[{"id":"s1","type":"SERVICE","quantity":1,"price":100}],"globalRabatt":5}
                    """)).isTrue();
        }

        @Test
        void erkenntPositionsRabatt_auchInAbschnitten() {
            assertThat(lauf.enthaeltRabatt("""
                    {"blocks":[{"id":"sec","type":"SECTION_HEADER","children":[
                       {"id":"s1","type":"SERVICE","quantity":1,"price":100,"discount":10}
                    ]}]}
                    """)).isTrue();
        }

        @Test
        void erkenntLegacyArrayFormat() {
            assertThat(lauf.enthaeltRabatt(
                    "[{\"id\":\"s1\",\"type\":\"SERVICE\",\"quantity\":1,\"price\":100,\"discount\":25}]"))
                    .isTrue();
        }

        @Test
        void meldetKeinenRabattWennKeinerHinterlegtIst() {
            assertThat(lauf.enthaeltRabatt("""
                    {"blocks":[{"id":"s1","type":"SERVICE","quantity":1,"price":100}],"globalRabatt":0}
                    """)).isFalse();
        }

        @Test
        void ungueltigesJsonGiltAlsRabattfrei() {
            assertThat(lauf.enthaeltRabatt("kein json")).isFalse();
        }

        @Test
        void globalRabattProzent_liefertProzentsatzOderNull() {
            assertThat(PositionenNetto.globalRabattProzent(
                    "{\"blocks\":[],\"globalRabatt\":3}")).isEqualByComparingTo("3");
            assertThat(PositionenNetto.globalRabattProzent(
                    "{\"blocks\":[],\"globalRabatt\":0}")).isNull();
            assertThat(PositionenNetto.globalRabattProzent(
                    "{\"blocks\":[]}")).isNull();
            assertThat(PositionenNetto.globalRabattProzent(null)).isNull();
            assertThat(PositionenNetto.globalRabattProzent("kein json")).isNull();
        }

        @Test
        void globalRabattProzent_kapptUnplausibleWerteBei100() {
            assertThat(PositionenNetto.globalRabattProzent(
                    "{\"blocks\":[],\"globalRabatt\":150}")).isEqualByComparingTo("100");
        }
    }
}
