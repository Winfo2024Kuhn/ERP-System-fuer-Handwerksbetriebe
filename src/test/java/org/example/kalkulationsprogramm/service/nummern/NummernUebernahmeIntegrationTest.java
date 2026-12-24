package org.example.kalkulationsprogramm.service.nummern;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.NummernBereich;
import org.example.kalkulationsprogramm.domain.NummernFormat;
import org.example.kalkulationsprogramm.domain.NummernRegel;
import org.example.kalkulationsprogramm.domain.NummernZaehlbereich;
import org.example.kalkulationsprogramm.domain.NummernZeitraum;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AusgangsGeschaeftsDokumentErstellenDto;
import org.example.kalkulationsprogramm.repository.NummernRegelRepository;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentService;
import org.example.kalkulationsprogramm.service.stornoneuauflage.StornoNeuauflageService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * „Folgedokumente übernehmen die Nummer“ durch die echten Services: anlegen, buchen, stornieren, Ersatz.
 * Dieselben Eigenschaften wie {@code StornoNeuauflageIntegrationTest}, damit beide einen Kontext teilen.
 */
// Eigene In-Memory-Datenbank: Die geteilte "testdb" wird per create-drop von jedem Spring-Kontext beim
// Schließen geleert. Räumt der Kontext-Cache einen anderen Kontext ab, fehlten sonst hier die Tabellen.
@SpringBootTest(properties = { "spring.jpa.hibernate.ddl-auto=create-drop", "file.mail-attachment-dir=attachments",
        "file.upload-dir=target/test-storno-neuauflage-uploads",
        "spring.datasource.url=jdbc:h2:mem:storno-neuauflage-it;DB_CLOSE_DELAY=-1" })
class NummernUebernahmeIntegrationTest {

    private static final String JAHR = String.valueOf(LocalDate.now().getYear());

    @Autowired AusgangsGeschaeftsDokumentService dokumente;
    @Autowired StornoNeuauflageService neuauflage;
    @Autowired ProjektRepository projekte;
    @Autowired ProjektDokumentRepository posten;
    @Autowired NummernRegelRepository regeln;

    /** Eigenes Muster je Lauf: Die H2-Datenbank teilen sich alle Klassen dieses Kontexts. */
    private final String marke = "U" + UUID.randomUUID().toString().substring(0, 6).toUpperCase(java.util.Locale.ROOT);
    private Long projektId;

    @BeforeEach
    void folgedokumenteUebernehmen() {
        NummernRegel regel = new NummernRegel();
        NummernRegeln.uebernimm(regel, new NummernRegelWerte(NummernBereich.DOKUMENT, NummernFormat.MUSTER,
                "{JJJJ}-" + marke + "-{NR}", "", "", NummernZeitraum.JAHR, NummernZaehlbereich.BETRIEB, 1, true,
                NummernRegelWerte.auslieferung(NummernBereich.DOKUMENT).dokumentPraefixe()));
        regeln.saveAndFlush(regel);
        Projekt p = new Projekt();
        p.setBauvorhaben("Geländer Max Mustermann");
        p.setAuftragsnummer("P-" + marke);
        p.setAnlegedatum(LocalDate.of(2026, 11, 2));
        p.setBruttoPreis(BigDecimal.ZERO);
        projektId = projekte.save(p).getId();
    }

    @AfterEach
    void wiederAusgeliefert() {
        regeln.deleteById(NummernBereich.DOKUMENT);
    }

    private AusgangsGeschaeftsDokument lege(AusgangsGeschaeftsDokumentTyp typ, AusgangsGeschaeftsDokument vorgaenger, String netto) {
        AusgangsGeschaeftsDokumentErstellenDto dto = new AusgangsGeschaeftsDokumentErstellenDto();
        dto.setTyp(typ);
        dto.setProjektId(projektId);
        dto.setVorgaengerId(vorgaenger == null ? null : vorgaenger.getId());
        dto.setBetreff("Geländer Max Mustermann");
        dto.setBetragNetto(new BigDecimal(netto));
        return dokumente.erstellen(dto, null, "127.0.0.1");
    }

    /** „{Kürzel}{Jahr}-{Marke}-{Rest}“ mit der Zahl des Angebots. */
    private String nummer(AusgangsGeschaeftsDokument angebot, String kuerzel, String endung) {
        return kuerzel + angebot.getDokumentNummer().substring(3) + endung;
    }

    @Test
    @DisplayName("Angebot → AB → Teilrechnungen → Storno → Ersatz: überall dieselbe Zahl, Weitere mit Endung")
    void ganzerVorgang() {
        AusgangsGeschaeftsDokument ag = lege(AusgangsGeschaeftsDokumentTyp.ANGEBOT, null, "1000.00");
        assertThat(ag.getDokumentNummer()).startsWith("AG-" + JAHR + "-" + marke + "-");
        AusgangsGeschaeftsDokument ab = lege(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, ag, "1000.00");
        AusgangsGeschaeftsDokument erste = lege(AusgangsGeschaeftsDokumentTyp.TEILRECHNUNG, ab, "300.00");
        AusgangsGeschaeftsDokument zweite = lege(AusgangsGeschaeftsDokumentTyp.TEILRECHNUNG, ab, "200.00");
        assertThat(ab.getDokumentNummer()).isEqualTo(nummer(ag, "AB-", ""));
        assertThat(erste.getDokumentNummer()).isEqualTo(nummer(ag, "TR-", ""));
        assertThat(zweite.getDokumentNummer()).isEqualTo(nummer(ag, "TR-", "-2"));

        dokumente.buchen(erste.getId(), null, "127.0.0.1");
        dokumente.buchen(zweite.getId(), null, "127.0.0.1");
        AusgangsGeschaeftsDokument storno = dokumente.stornieren(erste.getId(), null, "127.0.0.1", "Tippfehler");
        assertThat(storno.getDokumentNummer()).isEqualTo(nummer(ag, "ST-", ""));
        assertThat(storno.getBetreff()).contains(erste.getDokumentNummer());

        AusgangsGeschaeftsDokument ersatz = neuauflage.neuAusStorno(erste.getId(), null, "127.0.0.1");
        assertThat(ersatz.getDokumentNummer()).isEqualTo(nummer(ag, "TR-", "-3"));
        dokumente.buchen(ersatz.getId(), null, "127.0.0.1");
        assertThat(dokumente.stornieren(ersatz.getId(), null, "127.0.0.1", "Tippfehler").getDokumentNummer())
                .isEqualTo(nummer(ag, "ST-", "-2"));

        // Jede gebuchte Teilrechnung hat genau ihren eigenen Posten
        for (AusgangsGeschaeftsDokument rechnung : java.util.List.of(erste, zweite, ersatz)) {
            assertThat(posten.findGeschaeftsdokumenteByDokumentid(rechnung.getDokumentNummer())).hasSize(1);
        }
    }

    @Test
    @DisplayName("Rechnung ohne Angebot → Storno über die Stornorechnung ersetzt: Zahl bleibt, nächste Rechnung zählt weiter")
    void einzelneRechnung() {
        AusgangsGeschaeftsDokument rechnung = lege(AusgangsGeschaeftsDokumentTyp.RECHNUNG, null, "100.00");
        dokumente.buchen(rechnung.getId(), null, "127.0.0.1");
        AusgangsGeschaeftsDokument storno = dokumente.stornieren(rechnung.getId(), null, "127.0.0.1", "Tippfehler");

        AusgangsGeschaeftsDokument ersatz = neuauflage.neuAusStorno(storno.getId(), null, "127.0.0.1");

        assertThat(storno.getDokumentNummer()).isEqualTo(nummer(rechnung, "ST-", ""));
        assertThat(ersatz.getDokumentNummer()).isEqualTo(rechnung.getDokumentNummer() + "-2");
        assertThat(ersatz.getNummerBasis()).isEqualTo(rechnung.getNummerBasis());
    }
}
