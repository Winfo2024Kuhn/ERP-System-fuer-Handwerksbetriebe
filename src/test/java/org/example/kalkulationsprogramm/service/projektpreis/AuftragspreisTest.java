package org.example.kalkulationsprogramm.service.projektpreis;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * Regeln für den Auftragspreis eines Projekts. Nur Dummy-Daten.
 */
class AuftragspreisTest {

    private static final String POSITIONEN_2000_NETTO = """
            {"blocks":[{"type":"SERVICE","title":"Gartentor","quantity":2,"price":1000.00}]}""";

    @Nested
    class Vorgangspreis {

        @Test
        void abErsetztIhrAngebot() {
            var angebot = dok(1L, AusgangsGeschaeftsDokumentTyp.ANGEBOT, "5000.00", null);
            var ab = dok(2L, AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, "8000.00", angebot);

            assertThat(Auftragspreis.vorgangsPreis(List.of(angebot, ab))).isEqualByComparingTo("8000.00");
        }

        @Test
        void nachtragsangebotAddiertSich() {
            var angebot = dok(1L, AusgangsGeschaeftsDokumentTyp.ANGEBOT, "5000.00", null);
            var nachtrag = dok(2L, AusgangsGeschaeftsDokumentTyp.NACHTRAGSANGEBOT, "2000.00", null);

            assertThat(Auftragspreis.vorgangsPreis(List.of(angebot, nachtrag))).isEqualByComparingTo("7000.00");
        }

        @Test
        void abOhneBetragZaehltMitDemBetragAusIhrenPositionen() {
            // Fehlerfall „AB ohne Betrag“: AB aus der digitalen Annahme ohne gespeicherten Betrag
            // ersetzte ihr Angebot und zählte als 0.
            var angebot = dok(1L, AusgangsGeschaeftsDokumentTyp.ANGEBOT, "2380.00", null);
            angebot.setMwstSatz(new BigDecimal("0.19"));
            var ab = dok(2L, AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, null, angebot);
            ab.setPositionenJson(POSITIONEN_2000_NETTO);

            assertThat(Auftragspreis.vorgangsPreis(List.of(angebot, ab))).isEqualByComparingTo("2380.00");
        }

        @Test
        void angebotOhneBetragZaehltMitDemBetragAusSeinenPositionen() {
            var angebot = dok(1L, AusgangsGeschaeftsDokumentTyp.ANGEBOT, null, null);
            angebot.setMwstSatz(new BigDecimal("0.19"));
            angebot.setPositionenJson(POSITIONEN_2000_NETTO);

            assertThat(Auftragspreis.vorgangsPreis(List.of(angebot))).isEqualByComparingTo("2380.00");
        }

        @Test
        void ohneAngebotUndAbIstDerVorgangspreisNull() {
            var rechnung = dok(1L, AusgangsGeschaeftsDokumentTyp.RECHNUNG, "500.00", null);

            assertThat(Auftragspreis.vorgangsPreis(List.of(rechnung))).isEqualByComparingTo("0");
        }
    }

    @Nested
    class Endabrechnung {

        @Test
        void schlussrechnungImVorgangIstEndabrechnung() {
            var angebot = dok(1L, AusgangsGeschaeftsDokumentTyp.ANGEBOT, "5000.00", null);
            var ab = dok(2L, AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, "5000.00", angebot);
            var abschlag = dok(3L, AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG, "2000.00", ab);
            var schluss = dok(4L, AusgangsGeschaeftsDokumentTyp.SCHLUSSRECHNUNG, "2500.00", ab);

            assertThat(Auftragspreis.hatEndabrechnung(List.of(angebot, ab, abschlag, schluss))).isTrue();
        }

        @Test
        void nurAbschlagIstKeineEndabrechnung() {
            var ab = dok(2L, AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, "5000.00", null);
            var abschlag = dok(3L, AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG, "2000.00", ab);
            var teil = dok(4L, AusgangsGeschaeftsDokumentTyp.TEILRECHNUNG, "1000.00", ab);

            assertThat(Auftragspreis.hatEndabrechnung(List.of(ab, abschlag, teil))).isFalse();
        }

        @Test
        void einfacheRechnungOhneVorgaengerIstEndabrechnung() {
            // Garagentor-Reparatur: kein Angebot, keine AB, nur eine Rechnung.
            var rechnung = dok(1L, AusgangsGeschaeftsDokumentTyp.RECHNUNG, "500.00", null);

            assertThat(Auftragspreis.hatEndabrechnung(List.of(rechnung))).isTrue();
        }

        @Test
        void unverknuepfteRechnungNebenEinerAbIstKeineEndabrechnung() {
            // AB + Abschlag + kleine Materialrechnung ohne Vorgänger: Die Rechnung zählt nur in die
            // Rechnungssumme; abgerechnet ist erst, wenn die AB eine eigene Endrechnung hat.
            var ab = dok(1L, AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, "10000.00", null);
            var abschlag = dok(2L, AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG, "4000.00", ab);
            var material = dok(3L, AusgangsGeschaeftsDokumentTyp.RECHNUNG, "300.00", null);
            var aktive = List.of(ab, abschlag, material);

            assertThat(Auftragspreis.hatEndabrechnung(aktive)).isFalse();
            assertThat(Auftragspreis.waehle(Auftragspreis.vorgangsPreis(aktive), new BigDecimal("4300.00"),
                    Auftragspreis.hatEndabrechnung(aktive))).isEqualByComparingTo("10000.00");
        }

        @Test
        void unverknuepfteRechnungStoertDieEndabrechnungDerAbNicht() {
            var ab = dok(1L, AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, "10000.00", null);
            var schluss = dok(2L, AusgangsGeschaeftsDokumentTyp.SCHLUSSRECHNUNG, "9000.00", ab);
            var material = dok(3L, AusgangsGeschaeftsDokumentTyp.RECHNUNG, "300.00", null);

            assertThat(Auftragspreis.hatEndabrechnung(List.of(ab, schluss, material))).isTrue();
        }

        @Test
        void offenerNachtragVerhindertDieEndabrechnung() {
            // Die Rechnung schließt nur den Vorgang der AB ab; der Nachtrag ist noch offen.
            var ab = dok(1L, AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, "8000.00", null);
            var nachtrag = dok(2L, AusgangsGeschaeftsDokumentTyp.NACHTRAGSANGEBOT, "2000.00", null);
            var rechnung = dok(3L, AusgangsGeschaeftsDokumentTyp.RECHNUNG, "8000.00", ab);

            assertThat(Auftragspreis.hatEndabrechnung(List.of(ab, nachtrag, rechnung))).isFalse();
        }

        @Test
        void jederVorgangMitSchlussrechnungIstEndabrechnung() {
            var angebot = dok(1L, AusgangsGeschaeftsDokumentTyp.ANGEBOT, "8000.00", null);
            var ab = dok(2L, AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, "8000.00", angebot);
            var nachtrag = dok(3L, AusgangsGeschaeftsDokumentTyp.NACHTRAGSANGEBOT, "2000.00", null);
            var rechnungAb = dok(4L, AusgangsGeschaeftsDokumentTyp.SCHLUSSRECHNUNG, "8000.00", ab);
            var rechnungNachtrag = dok(5L, AusgangsGeschaeftsDokumentTyp.RECHNUNG, "1800.00", nachtrag);

            assertThat(Auftragspreis.hatEndabrechnung(
                    List.of(angebot, ab, nachtrag, rechnungAb, rechnungNachtrag))).isTrue();
        }

        @Test
        void schlussrechnungAlsEntwurfIstNochKeineEndabrechnung() {
            // Ein Entwurf kann sich noch ändern – erst die gestellte Rechnung zählt.
            var ab = dok(1L, AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, "5000.00", null);
            var schluss = dok(2L, AusgangsGeschaeftsDokumentTyp.SCHLUSSRECHNUNG, "5000.00", ab);
            schluss.setGebucht(false);

            assertThat(Auftragspreis.hatEndabrechnung(List.of(ab, schluss))).isFalse();
        }

        @Test
        void versendeteRechnungIstGestelltAuchOhneBuchung() {
            var ab = dok(1L, AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, "5000.00", null);
            var rechnung = dok(2L, AusgangsGeschaeftsDokumentTyp.RECHNUNG, "5000.00", ab);
            rechnung.setGebucht(false);
            rechnung.setVersandDatum(java.time.LocalDate.of(2026, 10, 1));

            assertThat(Auftragspreis.hatEndabrechnung(List.of(ab, rechnung))).isTrue();
        }

        @Test
        void stornierteSchlussrechnungIstKeineEndabrechnung() {
            var ab = dok(1L, AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, "5000.00", null);
            var schluss = dok(2L, AusgangsGeschaeftsDokumentTyp.SCHLUSSRECHNUNG, "5000.00", ab);
            schluss.setStorniert(true);

            assertThat(Auftragspreis.hatEndabrechnung(List.of(ab, schluss))).isFalse();
        }

        @Test
        void vorgaengerAlsProxyWirdUeberDieIdErkannt() {
            // Hibernate liefert den Vorgänger oft als eigenes Proxy-Objekt: gleiche ID, anderes Objekt.
            var angebot = dok(1L, AusgangsGeschaeftsDokumentTyp.ANGEBOT, "5000.00", null);
            var angebotKopie = dok(1L, AusgangsGeschaeftsDokumentTyp.ANGEBOT, "5000.00", null);
            var rechnung = dok(2L, AusgangsGeschaeftsDokumentTyp.RECHNUNG, "5000.00", angebotKopie);

            assertThat(Auftragspreis.hatEndabrechnung(List.of(angebot, rechnung))).isTrue();
        }

        @Test
        void ohneJedeRechnungKeineEndabrechnung() {
            var angebot = dok(1L, AusgangsGeschaeftsDokumentTyp.ANGEBOT, "5000.00", null);

            assertThat(Auftragspreis.hatEndabrechnung(List.of(angebot))).isFalse();
            assertThat(Auftragspreis.hatEndabrechnung(List.of())).isFalse();
        }

        @Test
        void kreisInDerVorgaengerketteBrichtAb() {
            var a = dok(1L, AusgangsGeschaeftsDokumentTyp.SCHLUSSRECHNUNG, "1.00", null);
            var b = dok(2L, AusgangsGeschaeftsDokumentTyp.SCHLUSSRECHNUNG, "1.00", a);
            a.setVorgaenger(b);

            // Kein Vorgang erreichbar: zählt wie eine Rechnung ohne Vorgang.
            assertThat(Auftragspreis.hatEndabrechnung(List.of(a, b))).isTrue();
        }
    }

    @Nested
    class Waehle {

        @Test
        void mitEndabrechnungZaehltDieRechnungssummeAuchWennSieNiedrigerIst() {
            assertThat(Auftragspreis.waehle(new BigDecimal("8000.00"), new BigDecimal("7800.00"), true))
                    .isEqualByComparingTo("7800.00");
        }

        @Test
        void mitEndabrechnungZaehltDieRechnungssummeAuchWennSieHoeherIst() {
            assertThat(Auftragspreis.waehle(new BigDecimal("5000.00"), new BigDecimal("5600.00"), true))
                    .isEqualByComparingTo("5600.00");
        }

        @Test
        void ohneEndabrechnungGewinntDerHoehereBetrag() {
            assertThat(Auftragspreis.waehle(new BigDecimal("12000.00"), new BigDecimal("4000.00"), false))
                    .isEqualByComparingTo("12000.00");
            assertThat(Auftragspreis.waehle(new BigDecimal("5000.00"), new BigDecimal("6000.00"), false))
                    .isEqualByComparingTo("6000.00");
        }

        @Test
        void ohneVorgangZaehltDieRechnungssumme() {
            assertThat(Auftragspreis.waehle(BigDecimal.ZERO, new BigDecimal("500.00"), false))
                    .isEqualByComparingTo("500.00");
        }
    }

    private static AusgangsGeschaeftsDokument dok(Long id, AusgangsGeschaeftsDokumentTyp typ, String brutto,
            AusgangsGeschaeftsDokument vorgaenger) {
        AusgangsGeschaeftsDokument d = new AusgangsGeschaeftsDokument();
        d.setId(id);
        d.setTyp(typ);
        d.setBetragBrutto(brutto != null ? new BigDecimal(brutto) : null);
        d.setVorgaenger(vorgaenger);
        d.setGebucht(true);
        return d;
    }
}
