package org.example.kalkulationsprogramm.service.offeneposten;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class EingangsrechnungPruefhinweiseTest {

    private static final LocalDate DATUM = LocalDate.of(2026, 12, 1);

    private static LieferantGeschaeftsdokument vollstaendig(LieferantDokumentTyp typ) {
        LieferantDokument dokument = new LieferantDokument();
        dokument.setTyp(typ);
        LieferantGeschaeftsdokument gd = new LieferantGeschaeftsdokument();
        gd.setDokument(dokument);
        gd.setDokumentNummer("MM-2026-0001");
        gd.setDokumentDatum(DATUM);
        gd.setBetragBrutto(new BigDecimal("119.00"));
        gd.setZahlungsziel(DATUM.plusDays(30));
        gd.setManuellePruefungErforderlich(false);
        return gd;
    }

    @Test
    @DisplayName("Alles da: leere Liste")
    void allesDa() {
        assertThat(EingangsrechnungPruefhinweise.fuer(vollstaendig(LieferantDokumentTyp.RECHNUNG))).isEmpty();
    }

    @Test
    @DisplayName("Alles fehlt: alle Hinweise in fester Reihenfolge")
    void allesFehlt() {
        LieferantGeschaeftsdokument gd = new LieferantGeschaeftsdokument();
        gd.setManuellePruefungErforderlich(true);

        assertThat(EingangsrechnungPruefhinweise.fuer(gd)).containsExactly(
                "Rechnungsnummer fehlt", "Rechnungsdatum fehlt", "Betrag fehlt", "Zahlungsziel fehlt",
                "Automatisch gelesene Werte unsicher");
    }

    @ParameterizedTest
    @ValueSource(strings = { "", "   " })
    @DisplayName("Leere Rechnungsnummer zählt als fehlend")
    void leereNummer(String nummer) {
        LieferantGeschaeftsdokument gd = vollstaendig(LieferantDokumentTyp.RECHNUNG);
        gd.setDokumentNummer(nummer);

        assertThat(EingangsrechnungPruefhinweise.fuer(gd)).containsExactly("Rechnungsnummer fehlt");
    }

    @Test
    @DisplayName("Betrag 0 zählt als fehlend")
    void betragNull() {
        LieferantGeschaeftsdokument gd = vollstaendig(LieferantDokumentTyp.RECHNUNG);
        gd.setBetragBrutto(new BigDecimal("0.00"));

        assertThat(EingangsrechnungPruefhinweise.fuer(gd)).containsExactly("Betrag fehlt");
    }

    @Test
    @DisplayName("Zahlungsziel am Rechnungsdatum („sofort netto“) ist in Ordnung")
    void zahlungszielAmRechnungsdatum() {
        LieferantGeschaeftsdokument gd = vollstaendig(LieferantDokumentTyp.RECHNUNG);
        gd.setZahlungsziel(DATUM);

        assertThat(EingangsrechnungPruefhinweise.fuer(gd)).isEmpty();
    }

    @Test
    @DisplayName("Zahlungsziel vor dem Rechnungsdatum ist unstimmig")
    void zahlungszielVorDatum() {
        LieferantGeschaeftsdokument gd = vollstaendig(LieferantDokumentTyp.RECHNUNG);
        gd.setZahlungsziel(DATUM.minusDays(3));
        assertThat(EingangsrechnungPruefhinweise.fuer(gd))
                .containsExactly("Zahlungsziel liegt nicht nach dem Rechnungsdatum");
    }

    @Test
    @DisplayName("Ohne Rechnungsdatum keine Aussage zur Lage des Zahlungsziels")
    void ohneDatumKeinVergleich() {
        LieferantGeschaeftsdokument gd = vollstaendig(LieferantDokumentTyp.RECHNUNG);
        gd.setDokumentDatum(null);

        assertThat(EingangsrechnungPruefhinweise.fuer(gd)).containsExactly("Rechnungsdatum fehlt");
    }

    @Test
    @DisplayName("Unsichere Werte aus der automatischen Auslesung")
    void unsicher() {
        LieferantGeschaeftsdokument gd = vollstaendig(LieferantDokumentTyp.RECHNUNG);
        gd.setManuellePruefungErforderlich(true);

        assertThat(EingangsrechnungPruefhinweise.fuer(gd)).containsExactly("Automatisch gelesene Werte unsicher");
    }

    @Test
    @DisplayName("Gutschrift: Zahlungsziel ist kein Pflichtwert und wird nicht verglichen")
    void gutschrift() {
        LieferantGeschaeftsdokument gd = vollstaendig(LieferantDokumentTyp.GUTSCHRIFT);
        gd.setZahlungsziel(null);
        assertThat(EingangsrechnungPruefhinweise.fuer(gd)).isEmpty();

        gd.setZahlungsziel(DATUM.minusDays(1));
        assertThat(EingangsrechnungPruefhinweise.fuer(gd)).isEmpty();
    }

    @Test
    @DisplayName("Bezahlte oder bereits gezahlte Rechnungen: nie ein Hinweis")
    void bezahlt() {
        LieferantGeschaeftsdokument bezahlt = new LieferantGeschaeftsdokument();
        bezahlt.setBezahlt(true);
        bezahlt.setManuellePruefungErforderlich(true);
        assertThat(EingangsrechnungPruefhinweise.fuer(bezahlt)).isEmpty();

        LieferantGeschaeftsdokument bereitsGezahlt = new LieferantGeschaeftsdokument();
        bereitsGezahlt.setBereitsGezahlt(true);
        assertThat(EingangsrechnungPruefhinweise.fuer(bereitsGezahlt)).isEmpty();
    }

    @Test
    @DisplayName("Null-Felder (bezahlt, Prüfkennzeichen) werfen nicht")
    void nullFelder() {
        LieferantGeschaeftsdokument gd = vollstaendig(LieferantDokumentTyp.RECHNUNG);
        gd.setBezahlt(null);
        gd.setBereitsGezahlt(null);
        gd.setManuellePruefungErforderlich(null);
        gd.setDokument(null);

        assertThat(EingangsrechnungPruefhinweise.fuer(gd)).isEmpty();
    }

    @Test
    @DisplayName("Neue, unbestätigte Bankverbindung: Hinweis am Ende, nicht bei bezahlten Rechnungen")
    void neueBankverbindung() {
        LieferantGeschaeftsdokument gd = vollstaendig(LieferantDokumentTyp.RECHNUNG);
        assertThat(EingangsrechnungPruefhinweise.fuer(gd, EingangsrechnungPruefhinweise.Bankverbindung.NEU))
                .containsExactly("Neue Bankverbindung – bitte beim Lieferanten telefonisch prüfen");

        gd.setManuellePruefungErforderlich(true);
        assertThat(EingangsrechnungPruefhinweise.fuer(gd, EingangsrechnungPruefhinweise.Bankverbindung.NEU)).containsExactly(
                "Automatisch gelesene Werte unsicher", "Neue Bankverbindung – bitte beim Lieferanten telefonisch prüfen");

        gd.setBezahlt(true);
        assertThat(EingangsrechnungPruefhinweise.fuer(gd, EingangsrechnungPruefhinweise.Bankverbindung.NEU)).isEmpty();
        assertThat(EingangsrechnungPruefhinweise.fuer(vollstaendig(LieferantDokumentTyp.RECHNUNG), EingangsrechnungPruefhinweise.Bankverbindung.OK)).isEmpty();
    }

    @Test
    @DisplayName("Rechnung nennt eine deaktivierte Bankverbindung: eigener Hinweis am Ende")
    void deaktivierteBankverbindung() {
        LieferantGeschaeftsdokument gd = vollstaendig(LieferantDokumentTyp.RECHNUNG);

        assertThat(EingangsrechnungPruefhinweise.fuer(gd, EingangsrechnungPruefhinweise.Bankverbindung.DEAKTIVIERT))
                .containsExactly("Rechnung nennt eine deaktivierte Bankverbindung – bitte beim Lieferanten prüfen");
    }
}
