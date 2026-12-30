package org.example.kalkulationsprogramm.service.wareneingang;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.example.kalkulationsprogramm.domain.ErsetzungsEntscheidung;
import org.example.kalkulationsprogramm.domain.LieferantDokumentErsetzung;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.PositionsArt;
import org.example.kalkulationsprogramm.domain.ReklamationStatus;
import org.example.kalkulationsprogramm.domain.WareneingangMangel;
import org.example.kalkulationsprogramm.dto.offeneposten.ZurueckgestelltDto;
import org.example.kalkulationsprogramm.dto.offeneposten.ZurueckgestelltDto.Grund;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Welche Lieferungen gehören zu welcher Rechnung, und was folgt daraus? Die Regeln selbst: ZurueckstellungTest. */
class RechnungsRueckstellungTest extends WareneingangBueroTestBasis {

    @Test
    @DisplayName("Beispiel aus der Doku: 10 bestellt, 8 da, nachgeliefert, wieder frei")
    void zehnRohre() {
        Long ab = bestellung("AB-1", ware(ROHR, "10"));
        Long ls = lieferschein("4711", ware(ROHR, "10"));
        Long re = rechnung("RE-1", ware(ROHR, "10"));
        verknuepfe(ls, ab);
        verknuepfe(re, ab);
        assertThat(zurueckgestellt(re)).isNull();

        meldeFalscheMenge(ls, ROHR, "8");
        assertThat(zurueckgestellt(re)).isEqualTo(new ZurueckgestelltDto(Grund.REKLAMATION_OFFEN,
                "Reklamation offen: " + ROHR + ", falsche Menge (Lieferschein 4711).", ls));

        klaere(ls, "NACHGELIEFERT");
        assertThat(zurueckgestellt(re)).isNull();
    }

    @Test
    @DisplayName("Reklamation auf der Lieferantenseite geschlossen und geöffnet: Die Rechnung folgt")
    void lieferantenseite() {
        Long ls = lieferschein("1", ware(ROHR, "10"));
        Long re = rechnung("RE-1", ware(ROHR, "10"));
        verknuepfe(re, ls);
        meldeFalscheMenge(ls, ROHR, "8");
        Long reklamation = reklamation(ls);

        reklamationen.aendereStatus(reklamation, ReklamationStatus.STORNIERT, BUERO);
        assertThat(zurueckgestellt(re)).isNull();
        reklamationen.aendereStatus(reklamation, ReklamationStatus.OFFEN, BUERO);
        assertThat(zurueckgestellt(re)).isNotNull();
    }

    @Test
    @DisplayName("Zwei Teillieferungen, zwei Teilrechnungen an einer Bestellung")
    void teillieferungenUndTeilrechnungen() {
        Long ab = bestellung("AB-1", ware(ROHR, "10"));
        Long ls1 = lieferschein("LS-1", ware(ROHR, "8"));
        Long re1 = rechnung("RE-1", ware(ROHR, "8"));
        Long re2 = rechnung("RE-2", ware(ROHR, "2"));
        verknuepfe(ls1, ab);
        verknuepfe(re1, ab);
        verknuepfe(re2, ab);
        datum(re2, LocalDate.of(2026, 9, 20));
        kontrolliere(ls1);

        assertThat(zurueckgestellt(re1)).as("berechnet nur, was da ist").isNull();
        assertThat(zurueckgestellt(re2).text()).isEqualTo("2 Stk " + ROHR + " fehlen (Lieferschein LS-1).");

        Long ls2 = lieferschein("LS-2", ware(ROHR, "2"));
        verknuepfe(ls2, ab);
        assertThat(zurueckgestellt(re1)).isNull();
        assertThat(zurueckgestellt(re2)).isNull();
    }

    @Test
    @DisplayName("Jede Teilrechnung hängt an ihrem Lieferschein: Die ältere wird nicht noch einmal abgezogen")
    void teilrechnungenAmEigenenLieferschein() {
        Long ab = bestellung("AB-1", ware(ROHR, "10"));
        Long ls1 = lieferschein("LS-1", ware(ROHR, "8"));
        Long ls2 = lieferschein("LS-2", ware(ROHR, "2"));
        Long re1 = rechnung("RE-1", ware(ROHR, "8"));
        Long re2 = rechnung("RE-2", ware(ROHR, "2"));
        verknuepfe(ls1, ab);
        verknuepfe(ls2, ab);
        verknuepfe(re1, ls1);
        verknuepfe(re2, ls2);
        kontrolliere(ls1);
        kontrolliere(ls2);

        assertThat(zurueckgestellt(re1)).isNull();
        assertThat(zurueckgestellt(re2)).isNull();
    }

    @Test
    @DisplayName("Dieselbe Rechnung kam zweimal an: Das Doppel zählt nicht als ältere Rechnung")
    void doppelteRechnung() {
        Long ls = lieferschein("LS-1", ware(ROHR, "8"));
        Long mail = rechnung("RE-1", ware(ROHR, "8"));
        Long papier = rechnung(" re-1", ware(ROHR, "8"));
        verknuepfe(mail, ls);
        verknuepfe(papier, ls);
        kontrolliere(ls);

        assertThat(zurueckgestellt(mail)).isNull();
        assertThat(zurueckgestellt(papier)).isNull();
    }

    @Test
    @DisplayName("Lieferschein an einer überholten Fassung zählt; an zwei Bestellungen wird nicht geraten")
    void fassungen() {
        Long alt = bestellung("AB-1", ware(ROHR, "10"));
        Long neu = bestellung("AB-9", ware(ROHR, "10"));
        verknuepfe(neu, alt);
        Long ls = lieferschein("LS-1", ware(ROHR, "10"));
        verknuepfe(ls, alt);
        Long re = rechnung("RE-1", ware(ROHR, "10"));
        verknuepfe(re, neu);
        meldeFalscheMenge(ls, ROHR, "8");
        assertThat(zurueckgestellt(re)).as("zwei Bestellungen in einer Kette").isNull();

        speichere(new LieferantDokumentErsetzung(neu, alt, ErsetzungsEntscheidung.NEUE_VERSION, null, true));
        assertThat(zurueckgestellt(re)).isNotNull();

        verknuepfe(re, bestellung("AB-2", ware(FLACHSTAHL, "1")));
        assertThat(zurueckgestellt(re)).as("Rechnung über zwei Bestellungen").isNull();
    }

    @Test
    void ausgeblendetUndGleicheNummer() {
        Long ab = bestellung("AB-1", ware(ROHR, "10"));
        Long mail = lieferschein("LS-1", ware(ROHR, "10"));
        Long papier = lieferschein("ls-1 ", ware(ROHR, "10"));
        Long re = rechnung("RE-1", ware(ROHR, "10"));
        verknuepfe(mail, ab);
        verknuepfe(papier, ab);
        verknuepfe(re, ab);
        meldeFalscheMenge(papier, ROHR, "8");
        klaere(papier, "SO_BEHALTEN");
        berichtige(papier, "doch kein Mangel", neu(papier, ROHR, "8", null, null));
        assertThat(zurueckgestellt(re).lieferungId()).isEqualTo(papier);

        aendere(papier, d -> d.setAusgeblendet(true));
        assertThat(zurueckgestellt(re).lieferungId()).as("kontrolliert: Ausblenden gibt nicht frei").isEqualTo(papier);
    }

    @Test
    @DisplayName("Ausgeblendet und nie kontrolliert: zählt weiter nicht")
    void ausgeblendetOhneKontrolle() {
        Long ls = lieferschein("LS-1", ware(ROHR, "8"));
        Long weg = lieferschein("LS-2", ware(ROHR, "2"));
        Long re = rechnung("RE-1", ware(ROHR, "10"));
        verknuepfe(re, ls);
        verknuepfe(re, weg);
        kontrolliere(ls);
        assertThat(zurueckgestellt(re)).isNull();

        aendere(weg, d -> d.setAusgeblendet(true));
        assertThat(zurueckgestellt(re).text()).startsWith("2 Stk");
    }

    @ParameterizedTest
    @ValueSource(booleans = { true, false })
    @DisplayName("Rechnung hängt am Mail-Exemplar, reklamiert ist das Papier: Sie ist trotzdem zurückgestellt")
    void reklamationAmDoppel(boolean ausgeblendet) {
        Long ab = bestellung("AB-1", ware(ROHR, "10"));
        Long mail = lieferschein("LS-1", ware(ROHR, "10"));
        Long papier = lieferschein("ls-1", ware(ROHR, "10"));
        Long re = rechnung("RE-1", ware(ROHR, "10"));
        verknuepfe(mail, ab);
        verknuepfe(papier, ab);
        verknuepfe(re, mail);
        kontrolliere(papier, mangel(position(papier, ROHR), WareneingangMangel.BESCHAEDIGT, "10", null));
        aendere(papier, d -> d.setAusgeblendet(ausgeblendet));

        assertThat(zurueckgestellt(re)).isEqualTo(new ZurueckgestelltDto(Grund.REKLAMATION_OFFEN,
                "Reklamation offen: " + ROHR + ", beschädigt (Lieferschein ls-1).", papier));
        assertThat(nachweis(papier).dokumente()).filteredOn(d -> d.id().equals(re)).singleElement()
                .satisfies(d -> assertThat(d.freiNachKlaerung()).isTrue());

        klaere(papier, "SO_BEHALTEN");
        assertThat(zurueckgestellt(re)).isNull();
    }

    @Test
    @DisplayName("Artikel steht in der Bestellung, aber auf keinem Lieferschein: fehlt, sobald kontrolliert ist")
    void fehltAufJedemLieferschein() {
        Long ab = bestellung("AB-1", ware(ROHR, "10"), ware(FLACHSTAHL, "5"));
        Long ls = lieferschein("LS-1", ware(ROHR, "10"));
        Long re = rechnung("RE-1", ware(ROHR, "10"), ware(FLACHSTAHL, "5"));
        verknuepfe(ls, ab);
        verknuepfe(re, ls);
        assertThat(zurueckgestellt(re)).isNull();

        kontrolliere(ls);

        assertThat(zurueckgestellt(re).text()).isEqualTo("5 Stk " + FLACHSTAHL + " fehlen (Lieferschein LS-1).");
    }

    @Test
    @DisplayName("Ohne Bestellung bei der Kontrolle weiß niemand, dass der Artikel fehlt: kein Hinweis")
    void fehltOhneBestellung() {
        Long ls = lieferschein("LS-1", ware(ROHR, "10"));
        Long re = rechnung("RE-1", ware(ROHR, "10"), ware(FLACHSTAHL, "5"));
        verknuepfe(re, ls);
        kontrolliere(ls);
        assertThat(zurueckgestellt(re)).isNull();

        verknuepfe(ls, bestellung("AB-1", ware(ROHR, "10"), ware(FLACHSTAHL, "5")));
        assertThat(zurueckgestellt(re)).as("Bestellung kam erst nach der Kontrolle").isNull();
    }

    @Test
    @DisplayName("Bezahlt, Gutschrift, Kontrolle aus oder ohne Lieferschein: nie zurückgestellt")
    void nieZurueckgestellt() {
        Long ls = lieferschein("LS-1", ware(ROHR, "10"));
        Long bezahlt = rechnung("RE-1", ware(ROHR, "10"));
        Long gutschrift = dokument(LieferantDokumentTyp.GUTSCHRIFT, "GS-1", java.time.LocalDateTime.now(),
                ware(ROHR, "10"));
        Long offen = rechnung("RE-2", ware(ROHR, "10"));
        Long miete = rechnung("RE-3", new Zeile(PositionsArt.WARE, "Hallenmiete September", "1", "Monat"));
        verknuepfe(bezahlt, ls);
        verknuepfe(gutschrift, ls);
        verknuepfe(offen, ls);
        meldeFalscheMenge(ls, ROHR, "8");
        bezahlt(bezahlt);

        assertThat(alle(bezahlt, gutschrift, offen, miete)).containsOnlyKeys(offen);
        einstellung.speichere(false);
        assertThat(alle(bezahlt, gutschrift, offen, miete)).isEmpty();
        assertThat(alle()).isEmpty();
    }

    @Test
    @DisplayName("Viele Rechnungen, gleich viele Abfragen")
    void abfragenHaengenNichtVonDerLaengeAb() {
        List<Long> rechnungen = new ArrayList<>(ketten(2));
        long wenige = abfragenFuer(rechnungen, 2);
        rechnungen.addAll(ketten(12));

        assertThat(abfragenFuer(rechnungen, 14)).isEqualTo(wenige);
    }

    /** Ohne das Laden der Rechnungen selbst; das macht die Liste der Offenen Posten schon. */
    private long abfragenFuer(List<Long> rechnungen, int erwartet) {
        return tx.execute(s -> {
            var geladen = geschaeftsdaten.findAllById(rechnungen);
            geladen.forEach(gd -> gd.getDokument().getTyp());
            return abfragen(() -> assertThat(rueckstellung.fuer(geladen)).hasSize(erwartet));
        });
    }

    private List<Long> ketten(int anzahl) {
        List<Long> rechnungen = new ArrayList<>();
        for (int i = 0; i < anzahl; i++) {
            Long alt = bestellung("AB-" + i, ware(ROHR, "10"));
            Long ab = bestellung("AB-" + i, ware(ROHR, "10"));
            verknuepfe(ab, alt);
            Long ls = lieferschein("LS-" + i, ware(ROHR, "10"));
            Long frueher = rechnung("RE-A" + i, ware(FLACHSTAHL, "1"));
            Long re = rechnung("RE-B" + i, ware(ROHR, "10"));
            verknuepfe(ls, alt);
            verknuepfe(frueher, ab);
            verknuepfe(re, ab);
            meldeFalscheMenge(ls, ROHR, "8");
            rechnungen.add(re);
        }
        return rechnungen;
    }

    private Map<Long, ZurueckgestelltDto> alle(Long... rechnungen) {
        return tx.execute(s -> rueckstellung.fuer(geschaeftsdaten.findAllById(List.of(rechnungen))));
    }
}
