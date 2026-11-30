package org.example.kalkulationsprogramm.service.bwa;

import org.example.kalkulationsprogramm.domain.BwaDokumentArt;
import org.example.kalkulationsprogramm.domain.BwaKontenrahmen;
import org.example.kalkulationsprogramm.service.bwa.SummenSaldenTextLeser.Ergebnis;
import org.example.kalkulationsprogramm.service.bwa.SummenSaldenTextLeser.Zeile;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Synthetische Texte im Aufbau einer DATEV-Summen- und Saldenliste (Spalten: EB-Wert, Monat
 * Soll/Haben, kumuliert Soll/Haben, Saldo mit S/H). Alle Firmen, Konten und Beträge sind erfunden.
 */
class SummenSaldenTextLeserTest {

    /** Rechte Kante (exklusiv) der Spalten, wie sie der Layout-Text aus der PDF liefert. */
    private static final int EB = 82, MS = 105, MH = 126, KS = 142, KH = 154, SALDO = 167;

    private static String kopf(String titel) {
        return String.join("\n",
                "1234/567/2026                                                   Kanzlei-Rechnungswesen                       05.08.2026",
                "Muster Metallbau GmbH                                     " + titel + "                         Blatt 1",
                "",
                spalten("       Konto Beschriftung", new int[]{EB, 103, 141, SALDO},
                        new String[]{"EB-Wert", "Jul 2026", "kum. Werte", "Saldo"}),
                spalten("", new int[]{MS, MH, KS, KH}, new String[]{"Soll", "Haben", "Soll", "Haben"}),
                "");
    }

    /** Setzt Texte rechtsbündig an die angegebenen Spaltenkanten. */
    private static String spalten(String anfang, int[] kanten, String[] werte) {
        StringBuilder zeile = new StringBuilder(anfang);
        for (int i = 0; i < kanten.length; i++) {
            if (werte[i] == null) {
                continue;
            }
            int start = kanten[i] - werte[i].length();
            while (zeile.length() < start) {
                zeile.append(' ');
            }
            if (zeile.length() > start) {
                zeile.append(' ');
            }
            zeile.append(werte[i]);
        }
        return zeile.toString();
    }

    /** Kontozeile: Werte in der Reihenfolge EB, MS, MH, KS, KH, Saldo; {@code null} = leer. */
    private static String konto(String nummer, String text, String eb, String ms, String mh, String ks, String kh,
                                String saldo) {
        String anfang = String.format("%12s %s", nummer, text);
        String zeile = spalten(anfang, new int[]{EB, MS, MH, KS, KH, SALDO}, new String[]{eb, ms, mh, ks, kh, saldo});
        return zeile;
    }

    private static Zeile zeile(Ergebnis ergebnis, String konto) {
        return ergebnis.zeilen().stream().filter(z -> z.konto().equals(konto)).findFirst().orElseThrow();
    }

    @Nested
    class SpaltenNachKopf {

        private final String text = String.join("\n",
                kopf("Summen und Salden (pro Monat) Juli 2026"),
                konto("1800", "PRIVATENTNAHMEN ALLGEMEIN", null, "1.000,00", null, "5.000,00", null, "5.000,00 S"),
                konto("4100", "LÖHNE UND GEHÄLTER", null, "9.000,00", null, "60.000,00", null, "60.000,00 S"),
                konto("4230", "HEIZUNG", null, null, null, "800,00", null, "800,00 S"),
                konto("4240", "GAS, STROM, WASSER", null, "150,00", null, "1.200,00", "100,00", "1.100,00 S"),
                konto("4260", "INSTANDHALTUNG BETRIEBLICHER RÄUME", null, null, null, null, null, "0,00"),
                konto("4360", "VERSICHERUNGEN", null, "2.345,67", null, "4.200,00", null, "4.200,00 S"),
                konto("4510", "KFZ-STEUERN", null, null, "50,00", "300,00", "50,00", "250,00 S"),
                konto("8400", "ERLÖSE 19 % USt", null, null, "20.000,00", null, "140.000,00", "140.000,00 H"),
                konto("8921", "VERWENDUNG VON GEGENST. (FZG) 19% UST", null, null, "1.031,02", null, "3.093,06",
                        "3.093,06 H"),
                "",
                "    Die Auswertung entspricht dem derzeitigen Stand der Buchführung.",
                "                                                                                Werte in: EUR");

        @Test
        void erkenntDokumentartMonatUndJahr() {
            Ergebnis ergebnis = SummenSaldenTextLeser.lies(text);
            assertThat(ergebnis.dokumentArt()).isEqualTo(BwaDokumentArt.SUMMEN_SALDEN);
            assertThat(ergebnis.jahr()).isEqualTo(2026);
            assertThat(ergebnis.monat()).isEqualTo(7);
            assertThat(ergebnis.spaltenErkannt()).isTrue();
        }

        @Test
        void trenntMonatUndKumuliertNachSpalten() {
            Ergebnis ergebnis = SummenSaldenTextLeser.lies(text);
            Zeile versicherung = zeile(ergebnis, "4360");
            assertThat(versicherung.bezeichnung()).isEqualTo("VERSICHERUNGEN");
            assertThat(versicherung.betragMonat()).isEqualByComparingTo("2345.67");
            assertThat(versicherung.betragKumuliert()).isEqualByComparingTo("4200.00");
        }

        @Test
        void ohneMonatsbewegungIstDerMonatNull() {
            Zeile heizung = zeile(SummenSaldenTextLeser.lies(text), "4230");
            assertThat(heizung.betragMonat()).isEqualByComparingTo("0");
            assertThat(heizung.betragKumuliert()).isEqualByComparingTo("800.00");
        }

        @Test
        void habenMindertSoll() {
            Ergebnis ergebnis = SummenSaldenTextLeser.lies(text);
            Zeile strom = zeile(ergebnis, "4240");
            assertThat(strom.betragMonat()).isEqualByComparingTo("150.00");
            assertThat(strom.betragKumuliert()).isEqualByComparingTo("1100.00");
            Zeile kfz = zeile(ergebnis, "4510");
            assertThat(kfz.betragMonat()).isEqualByComparingTo("-50.00");
            assertThat(kfz.betragKumuliert()).isEqualByComparingTo("250.00");
        }

        @Test
        void nurSaldoOhneBewegungZaehltAlsNull() {
            Zeile raeume = zeile(SummenSaldenTextLeser.lies(text), "4260");
            assertThat(raeume.betragKumuliert()).isEqualByComparingTo("0");
        }

        @Test
        void erlösImHabenIstNegativ() {
            Zeile erloes = zeile(SummenSaldenTextLeser.lies(text), "8400");
            assertThat(erloes.betragKumuliert()).isEqualByComparingTo("-140000.00");
        }

        @Test
        void privatanteilImHabenIstNegativ() {
            // Verwendung von Gegenständen (Kfz): Haben-Saldo mindert später die Fahrzeugkosten.
            Zeile privat = zeile(SummenSaldenTextLeser.lies(text), "8921");
            assertThat(privat.bezeichnung()).isEqualTo("VERWENDUNG VON GEGENST. (FZG) 19% UST");
            assertThat(privat.betragMonat()).isEqualByComparingTo("-1031.02");
            assertThat(privat.betragKumuliert()).isEqualByComparingTo("-3093.06");
        }

        @Test
        void kontenrahmenAusDenKontobereichen() {
            // Erlöse auf 8xxx, Löhne auf 41xx, Privat auf 18xx: SKR03.
            assertThat(SummenSaldenTextLeser.lies(text).kontenrahmen()).isEqualTo(BwaKontenrahmen.SKR03);
        }

        @Test
        void fusszeilenUndKopfzeilenSindKeineKonten() {
            assertThat(SummenSaldenTextLeser.lies(text).zeilen()).extracting(Zeile::konto)
                    .containsExactly("1800", "4100", "4230", "4240", "4260", "4360", "4510", "8400", "8921");
        }
    }

    @Nested
    class Kontenrahmen {

        @Test
        void ausDemKopf() {
            String text = "Summen- und Saldenliste Mai 2026   SKR 04\n" + "  6400 Versicherungen   1.000,00   2.000,00";
            assertThat(SummenSaldenTextLeser.lies(text).kontenrahmen()).isEqualTo(BwaKontenrahmen.SKR04);
            assertThat(SummenSaldenTextLeser.lies("SKR03 Summen und Salden").kontenrahmen())
                    .isEqualTo(BwaKontenrahmen.SKR03);
        }

        @Test
        void skr04AusDenKontobereichen() {
            String text = String.join("\n",
                    "Summen und Salden März 2026",
                    "  4400 Erlöse 19 % USt          10.000,00 H",
                    "  6020 Gehälter                  5.000,00 S",
                    "  6520 Kfz-Versicherungen          400,00 S");
            assertThat(SummenSaldenTextLeser.lies(text).kontenrahmen()).isEqualTo(BwaKontenrahmen.SKR04);
        }

        @Test
        void nurKostenkontenOhneStichwort() {
            String skr04 = "Summen und Salden\n  6805 Telefon   100,00\n  6815 Bürobedarf   50,00";
            assertThat(SummenSaldenTextLeser.lies(skr04).kontenrahmen()).isEqualTo(BwaKontenrahmen.SKR04);
            String skr03 = "Summen und Salden\n  4920 Telefon   100,00\n  8100 Steuerfreie Umsätze   50,00";
            assertThat(SummenSaldenTextLeser.lies(skr03).kontenrahmen()).isEqualTo(BwaKontenrahmen.SKR03);
        }

        @Test
        void unbekanntOhneHinweise() {
            assertThat(SummenSaldenTextLeser.lies("Summen und Salden\n  4920 Telefon   100,00").kontenrahmen())
                    .isEqualTo(BwaKontenrahmen.UNBEKANNT);
        }
    }

    @Nested
    class OhneSpaltenkopf {

        @Test
        void zweiBetraegeSindMonatUndKumuliert() {
            Zeile z = SummenSaldenTextLeser.lies("  4360 Versicherungen   1.234,56   3.456,78").zeilen().getFirst();
            assertThat(z.betragMonat()).isEqualByComparingTo("1234.56");
            assertThat(z.betragKumuliert()).isEqualByComparingTo("3456.78");
        }

        @Test
        void einBetragIstDerSaldo() {
            Zeile z = SummenSaldenTextLeser.lies("  4360 Versicherungen   3.456,78 S").zeilen().getFirst();
            assertThat(z.betragMonat()).isNull();
            assertThat(z.betragKumuliert()).isEqualByComparingTo("3456.78");
        }

        @Test
        void mehrBetraegeNehmenDenLetztenAlsSaldo() {
            Zeile z = SummenSaldenTextLeser.lies("  4360 Versicherungen   1,00   2,00   3,00   4,00 H").zeilen().getFirst();
            assertThat(z.betragMonat()).isNull();
            assertThat(z.betragKumuliert()).isEqualByComparingTo("-4.00");
        }

        @Test
        void privatanteilZeileImEchtenLayoutIstNegativ() {
            // Erfundene Beträge im Aufbau der echten Zeile: Monat Haben, kumuliert Haben, Saldo H.
            Zeile z = SummenSaldenTextLeser.lies(
                    "        8921 VERWENDUNG VON GEGENST. (FZG) 19% UST      1.031,02            3.093,06       3.093,06 H")
                    .zeilen().getFirst();
            assertThat(z.konto()).isEqualTo("8921");
            assertThat(z.betragKumuliert()).isEqualByComparingTo("-3093.06");
        }

        @Test
        void bindestrichInDerBezeichnungIstKeinMinus() {
            Zeile z = SummenSaldenTextLeser.lies("  4510 KFZ-STEUERN                    50,00").zeilen().getFirst();
            assertThat(z.betragKumuliert()).isEqualByComparingTo("50.00");
        }

        @Test
        void minusVornUndHinten() {
            assertThat(SummenSaldenTextLeser.lies("  4360 Versicherungen   -12,50").zeilen().getFirst().betragKumuliert())
                    .isEqualByComparingTo("-12.50");
            assertThat(SummenSaldenTextLeser.lies("  4360 Versicherungen   12,50-").zeilen().getFirst().betragKumuliert())
                    .isEqualByComparingTo("-12.50");
        }

        @Test
        void prozentInDerBezeichnungIstKeinBetrag() {
            Zeile z = SummenSaldenTextLeser.lies("  4210 70,42% DER HALLE MIETE   500,00").zeilen().getFirst();
            assertThat(z.bezeichnung()).isEqualTo("70,42% DER HALLE MIETE");
            assertThat(z.betragKumuliert()).isEqualByComparingTo("500.00");
        }

        @Test
        void zeileOhneBetragWirdUebersprungen() {
            assertThat(SummenSaldenTextLeser.lies("  4360 Versicherungen").zeilen()).isEmpty();
        }

        @Test
        void kontonummernVonVierBisAchtStellen() {
            String text = "  436 zu kurz   1,00\n  4360 vier   1,00\n  12345678 acht   2,00\n  123456789 neun   3,00";
            assertThat(SummenSaldenTextLeser.lies(text).zeilen()).extracting(Zeile::konto)
                    .containsExactly("4360", "12345678");
        }

        @Test
        void datumUndMandantennummerSindKeineKonten() {
            String text = "1234/567/2026   Kanzlei   05.08.2026\n2026 Jahr   1,00";
            assertThat(SummenSaldenTextLeser.lies(text).zeilen()).extracting(Zeile::konto).containsExactly("2026");
        }
    }

    @Nested
    class Dokumentart {

        @Test
        void vorjahresvergleichIstAuswertung() {
            String text = "Muster Metallbau GmbH   Vorjahresvergleich Juni 2026\n   SKR 03   BWA-Nr. 1";
            Ergebnis ergebnis = SummenSaldenTextLeser.lies(text);
            assertThat(ergebnis.dokumentArt()).isEqualTo(BwaDokumentArt.AUSWERTUNG);
            assertThat(ergebnis.monat()).isEqualTo(6);
            assertThat(ergebnis.jahr()).isEqualTo(2026);
        }

        @Test
        void betriebswirtschaftlicheAuswertung() {
            assertThat(SummenSaldenTextLeser.lies("Betriebswirtschaftliche Auswertung Kurzbericht").dokumentArt())
                    .isEqualTo(BwaDokumentArt.AUSWERTUNG);
        }

        @Test
        void schreibweisenDerSaldenliste() {
            assertThat(SummenSaldenTextLeser.lies("SUMMEN- UND SALDENLISTE").dokumentArt())
                    .isEqualTo(BwaDokumentArt.SUMMEN_SALDEN);
            assertThat(SummenSaldenTextLeser.lies("Summen und Salden (pro Monat)").dokumentArt())
                    .isEqualTo(BwaDokumentArt.SUMMEN_SALDEN);
        }

        @Test
        void unbekannt() {
            Ergebnis ergebnis = SummenSaldenTextLeser.lies("Irgendein Brief");
            assertThat(ergebnis.dokumentArt()).isEqualTo(BwaDokumentArt.UNBEKANNT);
            assertThat(ergebnis.jahr()).isNull();
            assertThat(ergebnis.monat()).isNull();
        }

        @Test
        void ausDemDateinamen() {
            assertThat(SummenSaldenTextLeser.artAusDateiname("1_2026_Summen_und_Salden__pro_Monat_.pdf"))
                    .isEqualTo(BwaDokumentArt.SUMMEN_SALDEN);
            assertThat(SummenSaldenTextLeser.artAusDateiname("1_2026_Vorjahresvergleich.pdf"))
                    .isEqualTo(BwaDokumentArt.AUSWERTUNG);
            assertThat(SummenSaldenTextLeser.artAusDateiname("BWA_2026-03.pdf")).isEqualTo(BwaDokumentArt.AUSWERTUNG);
            assertThat(SummenSaldenTextLeser.artAusDateiname("scan.pdf")).isEqualTo(BwaDokumentArt.UNBEKANNT);
            assertThat(SummenSaldenTextLeser.artAusDateiname(null)).isEqualTo(BwaDokumentArt.UNBEKANNT);
        }

        @Test
        void abgekuerzterMonatMitSchraegstrich() {
            assertThat(SummenSaldenTextLeser.lies("Summen und Salden\nBezeichnung   Mär/2026").monat()).isEqualTo(3);
            assertThat(SummenSaldenTextLeser.lies("Summen und Salden\nMAERZ 2026").monat()).isEqualTo(3);
            assertThat(SummenSaldenTextLeser.lies("Summen und Salden Dezember 2025").jahr()).isEqualTo(2025);
        }
    }

    @Test
    void leererUndFehlenderText() {
        assertThat(SummenSaldenTextLeser.lies(null).zeilen()).isEmpty();
        assertThat(SummenSaldenTextLeser.lies("").zeilen()).isEmpty();
    }

    @Test
    @Timeout(value = 2, unit = TimeUnit.SECONDS)
    void boesartigerTextBleibtSchnell() {
        // ReDoS-Probe: lange Ketten aus Ziffern, Punkten, Kommas und Leerzeichen.
        String gift = "  4360 " + "1.".repeat(20_000) + "," + " 1,0".repeat(20_000) + "x".repeat(50_000);
        SummenSaldenTextLeser.lies(gift + "\n" + gift);
    }
}
