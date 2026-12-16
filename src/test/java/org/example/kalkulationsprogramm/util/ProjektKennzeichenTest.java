package org.example.kalkulationsprogramm.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.junit.jupiter.api.Test;

/** Auftragsnummer und Kundenname eines Projekts für die Anzeige neben dem Bauvorhaben. */
class ProjektKennzeichenTest {

    private static Projekt projekt(String auftragsnummer, String kundenname) {
        Projekt p = new Projekt();
        p.setAuftragsnummer(auftragsnummer);
        if (kundenname != null) {
            Kunde k = new Kunde();
            k.setName(kundenname);
            p.setKundenId(k);
        }
        return p;
    }

    @Test
    void liefertAuftragsnummerUndKundenname() {
        Projekt p = projekt("2026/11/09600", "Max Mustermann");

        assertThat(ProjektKennzeichen.auftragsnummer(p)).isEqualTo("2026/11/09600");
        assertThat(ProjektKennzeichen.kunde(p)).isEqualTo("Max Mustermann");
    }

    @Test
    void schneidetLeerraumAb() {
        Projekt p = projekt("  2026/11/09600 ", " Max Mustermann  ");

        assertThat(ProjektKennzeichen.auftragsnummer(p)).isEqualTo("2026/11/09600");
        assertThat(ProjektKennzeichen.kunde(p)).isEqualTo("Max Mustermann");
    }

    @Test
    void leereWerteWerdenNull() {
        Projekt p = projekt("   ", "");

        assertThat(ProjektKennzeichen.auftragsnummer(p)).isNull();
        assertThat(ProjektKennzeichen.kunde(p)).isNull();
    }

    @Test
    void ohneKundeUndOhneNummerNull() {
        Projekt p = projekt(null, null);

        assertThat(ProjektKennzeichen.auftragsnummer(p)).isNull();
        assertThat(ProjektKennzeichen.kunde(p)).isNull();
    }

    @Test
    void ohneProjektNull() {
        assertThat(ProjektKennzeichen.auftragsnummer(null)).isNull();
        assertThat(ProjektKennzeichen.kunde(null)).isNull();
    }

    @Test
    void textMitSonderzeichenBleibtUnveraendert() {
        // Kein HTML-Escaping hier: das Frontend zeigt die Werte als Text an.
        Projekt p = projekt("'; DROP TABLE projekt; --", "<script>alert(1)</script>");

        assertThat(ProjektKennzeichen.auftragsnummer(p)).isEqualTo("'; DROP TABLE projekt; --");
        assertThat(ProjektKennzeichen.kunde(p)).isEqualTo("<script>alert(1)</script>");
    }
}
