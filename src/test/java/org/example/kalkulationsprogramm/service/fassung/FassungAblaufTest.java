package org.example.kalkulationsprogramm.service.fassung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.example.kalkulationsprogramm.domain.ErsetzungsEntscheidung.BEIDE_GELTEN;
import static org.example.kalkulationsprogramm.domain.ErsetzungsEntscheidung.NEUE_VERSION;
import static org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG;
import static org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.LIEFERSCHEIN;
import static org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.RECHNUNG;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.PositionsArt;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentRef;
import org.example.kalkulationsprogramm.dto.Bestellung.FassungKandidaten;
import org.example.kalkulationsprogramm.dto.Bestellung.FassungsVorschlag;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.LieferantDokumentErsetzungRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentVerknuepfungSperreRepository;
import org.example.kalkulationsprogramm.domain.LieferantDokumentVerknuepfungSperre;
import org.example.kalkulationsprogramm.service.BestellAblaufTestBasis;
import org.example.kalkulationsprogramm.service.RechnungsVorschlagService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Von der geänderten Auftragsbestätigung über die Frage bis zur Antwort, und was danach zählt. */
class FassungAblaufTest extends BestellAblaufTestBasis {

    @Autowired private FassungService service;
    @Autowired private FassungKandidatenService kandidaten;
    @Autowired private RechnungsVorschlagService verknuepfungen;
    @Autowired private LieferantDokumentErsetzungRepository ersetzungen;
    @Autowired private LieferantDokumentVerknuepfungSperreRepository sperren;

    private LieferantDokument alt;
    private LieferantDokument neu;

    @BeforeEach
    void zweiAbs() {
        alt = ab("1184", 0, "1000.00", "1190.00");
        neu = ab("1201", 2, "980.00", "1166.20");
    }

    private LieferantDokument ab(String nummer, int tage, String netto, String brutto) {
        LieferantDokument ab = beleg(AUFTRAGSBESTAETIGUNG, nummer, TAG.plusDays(tage), netto, brutto);
        position(ab, PositionsArt.WARE, "Flachstahl 50x5 S235", "10", "500.00");
        position(ab, PositionsArt.WARE, "Rundrohr 42x2 verzinkt", "4", "300.00");
        position(ab, PositionsArt.WARE, "Trapezblech T35 anthrazit", "12", "200.00");
        return ab;
    }

    private List<FassungsVorschlag> fragen() {
        return lade().laufendeBestellungen().stream().flatMap(k -> k.fassungsVorschlaege().stream()).toList();
    }

    private void ja(LieferantDokument neuer, LieferantDokument aelter) {
        service.entscheide(neuer.getId(), aelter.getId(), NEUE_VERSION, 1L);
        fertig();
    }

    private LieferantDokument frisch(LieferantDokument d) {
        return em.find(LieferantDokument.class, d.getId());
    }

    @Test
    @DisplayName("Frage, Ja: eine Bestellung, nur 1201 gilt, keine Frage mehr")
    void ja() {
        assertThat(fragen()).singleElement().satisfies(f -> {
            assertThat(f.neu().id).isEqualTo(neu.getId());
            assertThat(f.alt().id).isEqualTo(alt.getId());
            assertThat(f.unterschiede()).containsExactly("gleiche Artikel", "2 % günstiger");
            assertThat(f.neu().positionenAnzahl).isEqualTo(3);
        });

        ja(neu, alt);

        var dto = lade();
        assertThat(dto.laufendeBestellungen()).singleElement().satisfies(k -> {
            assertThat(k.dokumente()).hasSize(2);
            assertThat(k.fassungsVorschlaege()).isEmpty();
        });
        DokumentRef alteRef = ref(dto, alt);
        assertThat(alteRef.ersetztDurchId).isEqualTo(neu.getId());
        assertThat(alteRef.ersetzungBestaetigt).isTrue();
        assertThat(ref(dto, neu).ersetztDurchId).isNull();
    }

    @Test
    @DisplayName("Rückgängig entfernt die selbst angelegte Verbindung, danach wird wieder gefragt")
    void rueckgaengig() {
        ja(neu, alt);

        service.macheRueckgaengig(alt.getId(), 1L);

        assertThat(lade().laufendeBestellungen()).hasSize(2);
        assertThat(fragen()).hasSize(1);
        assertThatThrownBy(() -> service.macheRueckgaengig(alt.getId(), 1L))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    @DisplayName("Rückgängig lässt eine Verbindung stehen, die es vorher schon gab")
    void rueckgaengigMitAlterVerbindung() {
        neu.getVerknuepfteDokumente().add(alt);
        fertig();
        ja(neu, alt);

        service.macheRueckgaengig(alt.getId(), 1L);
        fertig();

        assertThat(frisch(neu).getVerknuepfteDokumente()).hasSize(1);
        assertThat(ref(lade(), alt).ersetztDurchId).isNull();
    }

    @Test
    @DisplayName("Nein wird gemerkt")
    void nein() {
        service.entscheide(neu.getId(), alt.getId(), BEIDE_GELTEN, 1L);

        assertThat(fragen()).isEmpty();
        assertThat(lade().laufendeBestellungen()).hasSize(2);
    }

    @Test
    @DisplayName("Kette aus drei: nur die letzte gilt; ein Kreis und eine zweite Nachfolgerin gehen nicht")
    void dreiAbs() {
        LieferantDokument dritte = ab("1215", 4, "970.00", "1154.30");
        ja(neu, alt);
        ja(dritte, neu);

        var dto = lade();
        assertThat(ref(dto, alt).ersetztDurchId).isEqualTo(neu.getId());
        assertThat(ref(dto, neu).ersetztDurchId).isEqualTo(dritte.getId());
        assertThat(ref(dto, dritte).ersetztDurchId).isNull();
        assertThatThrownBy(() -> ja(alt, dritte)).isInstanceOf(UngueltigeEingabeException.class);
        assertThatThrownBy(() -> ja(dritte, alt)).isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    @DisplayName("Nur zwei verschiedene ABs desselben Lieferanten")
    void ungueltig() {
        LieferantDokument ls = beleg(LIEFERSCHEIN, "LS-1", TAG, null, null);
        lieferant = lieferant();
        LieferantDokument fremd = ab("77", 1, "1.00", "1.19");

        for (LieferantDokument falsch : List.of(neu, ls, fremd)) {
            assertThatThrownBy(() -> service.entscheide(neu.getId(), falsch.getId(), NEUE_VERSION, 1L))
                    .isInstanceOf(UngueltigeEingabeException.class);
        }
        assertThat(ersetzungen.count()).isZero();
    }

    @Test
    @DisplayName("Ja hebt eine Sperre auf; „Beleg abhängen“ entfernt auch die Ersetzung und sperrt wieder")
    void sperreUndAbhaengen() {
        sperren.save(new LieferantDokumentVerknuepfungSperre(neu.getId(), alt.getId(), TAG.atStartOfDay()));
        fertig();
        assertThat(fragen()).as("von Hand gelöst: nicht fragen").isEmpty();

        ja(neu, alt);
        assertThat(sperren.findeZwischen(Set.of(neu.getId(), alt.getId()))).isEmpty();

        verknuepfungen.haengeAb(neu.getId(), 1L);
        fertig();
        assertThat(ersetzungen.count()).isZero();
        assertThat(sperren.findeZwischen(Set.of(neu.getId(), alt.getId()))).hasSize(1);
    }

    @Test
    @DisplayName("Gleiche Nummer, andere Beträge: die neue gilt ohne Rückfrage und ohne „Rückgängig“")
    void gleicheNummer() {
        LieferantDokument korrigiert = ab("1201", 5, "950.00", "1130.50");
        korrigiert.getVerknuepfteDokumente().add(neu);

        var dto = lade();

        assertThat(ref(dto, neu).ersetztDurchId).isEqualTo(korrigiert.getId());
        assertThat(ref(dto, neu).ersetzungBestaetigt).isFalse();
    }

    @Test
    @DisplayName("Rechnungsvorschlag: der Betrag der geltenden AB zählt, und die alte Nummer auf der Rechnung auch")
    void rechnungsvorschlag() {
        ja(neu, alt);
        LieferantDokument rechnung = beleg(RECHNUNG, "RE-1", TAG.plusDays(9), "980.00", "1166.20");
        rechnung.getGeschaeftsdaten().setReferenzNummer("1184");
        rechnung.setAusgeblendet(true);

        var vorschlag = lade().laufendeBestellungen().getFirst().rechnungsVorschlag();

        assertThat(vorschlag).isNotNull();
        assertThat(vorschlag.bestellDokumentId()).isEqualTo(neu.getId());
        assertThat(vorschlag.sicher()).isTrue();
        assertThat(vorschlag.gruende()).contains("Gleicher Betrag");
    }

    @Test
    @DisplayName("Suche von Hand: andere ABs desselben Lieferanten, neueste zuerst, in Seiten und nach Nummer")
    void suche() {
        LieferantDokument dritte = ab("1215", 4, "970.00", "1154.30");
        beleg(LIEFERSCHEIN, "1184-LS", TAG, null, null);
        lieferant = lieferant();
        ab("1184-FREMD", 0, "1.00", "1.19");
        fertig();

        FassungKandidaten seite = kandidaten.suche(dritte.getId(), null, PageRequest.of(0, 1));
        assertThat(seite.gesamt()).isEqualTo(2);
        assertThat(seite.eintraege()).singleElement().satisfies(k -> {
            assertThat(k.dokument().id).isEqualTo(neu.getId());
            assertThat(k.unterschiede()).contains("gleiche Artikel");
        });
        assertThat(ids(kandidaten.suche(dritte.getId(), "118", PageRequest.of(0, 20)))).containsExactly(alt.getId());
        assertThat(ids(kandidaten.suche(dritte.getId(), "%", PageRequest.of(0, 20)))).isEmpty();

        ja(neu, alt);
        assertThat(ids(kandidaten.suche(dritte.getId(), null, PageRequest.of(0, 20))))
                .as("1184 ist schon ersetzt").containsExactly(neu.getId());
        assertThat(ids(kandidaten.suche(alt.getId(), null, PageRequest.of(0, 20))))
                .as("kein Kreis").containsExactly(dritte.getId());
    }

    @Test
    @DisplayName("Suche von Hand: Die Unterschiede sagen, was sich von der älteren zur gewählten AB geändert hat")
    void sucheZeigtWasSichGeaendertHat() {
        LieferantDokument dritte = ab("1215", 4, "900.00", "1071.00");
        position(dritte, PositionsArt.WARE, "Winkelstahl 40x4", "3", "50.00");
        dritte.getGeschaeftsdaten().setLiefertermin(LocalDate.of(2026, 11, 20));
        alt.getGeschaeftsdaten().setLiefertermin(LocalDate.of(2026, 11, 13));
        fertig();

        assertThat(kandidaten.suche(dritte.getId(), "1184", PageRequest.of(0, 20)).eintraege()).singleElement()
                .satisfies(k -> {
                    assertThat(k.dokument().id).isEqualTo(alt.getId());
                    assertThat(k.unterschiede()).containsExactly("1 Artikel neu: Winkelstahl 40x4", "10 % günstiger",
                            "Liefertermin jetzt 20.11.2026 statt 13.11.2026");
                });
    }

    @Test
    @DisplayName("Suche von Hand: Nur wirklich überholte ABs fehlen, eine bloße Verbindung schließt nicht aus")
    void sucheOhneUeberholte() {
        LieferantDokument korrigiert = ab("1201", 5, "950.00", "1130.50");
        korrigiert.getVerknuepfteDokumente().add(neu);
        neu.getVerknuepfteDokumente().add(alt);
        LieferantDokument vierte = ab("1230", 8, "940.00", "1118.60");
        fertig();

        assertThat(ids(kandidaten.suche(vierte.getId(), null, PageRequest.of(0, 20))))
                .as("die erste 1201 ist überholt, 1184 nur verbunden").containsExactly(korrigiert.getId(), alt.getId());
        assertThat(ids(kandidaten.suche(neu.getId(), null, PageRequest.of(0, 20))))
                .as("die neuere Fassung selbst ergäbe einen Kreis").containsExactly(vierte.getId(), alt.getId());
    }

    @Test
    @DisplayName("Suche von Hand geht nur für Auftragsbestätigungen")
    void sucheOhneAb() {
        LieferantDokument ls = beleg(LIEFERSCHEIN, "LS-1", TAG, null, null);

        assertThatThrownBy(() -> kandidaten.suche(ls.getId(), null, PageRequest.of(0, 20)))
                .isInstanceOf(UngueltigeEingabeException.class);
    }

    private static List<Long> ids(FassungKandidaten seite) {
        return seite.eintraege().stream().map(k -> k.dokument().id).toList();
    }
}
