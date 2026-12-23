package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.stream.IntStream;

import org.example.kalkulationsprogramm.config.FlywayStartSetupConfig;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.NummernBereich;
import org.example.kalkulationsprogramm.domain.NummernFormat;
import org.example.kalkulationsprogramm.domain.NummernZaehlbereich;
import org.example.kalkulationsprogramm.domain.NummernZeitraum;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.dto.Nummern.NummernRegelDto;
import org.example.kalkulationsprogramm.service.AuditChainVerifier;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentAuditService;
import org.example.kalkulationsprogramm.service.nummern.NummernRegelWerte;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Nummernvergabe gegen echtes PostgreSQL: gleichzeitiges Anlegen, Rücknahme, gelöschte Entwürfe – und die
 * Migration V473 auf einem Bestand von vorher (Zähler laufen weiter, die Prüfsummen-Kette bleibt heil).
 *
 * <p>Läuft nur mit {@code -Dkompat.db.url=jdbc:postgresql://…}. Alles Angelegte wird wieder entfernt.</p>
 */
@DataJpaTest(showSql = false, properties = { "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true", "spring.flyway.baseline-on-migrate=true", "spring.flyway.out-of-order=true",
        "spring.flyway.validate-on-migrate=false", "spring.jpa.show-sql=false" })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({ FlywayStartSetupConfig.class, AusgangsGeschaeftsDokumentAuditService.class, AuditChainVerifier.class,
        NummernAufPostgres.Nummern.class })
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@EnabledIfSystemProperty(named = "kompat.db.url", matches = "jdbc:postgresql:.*")
class DatenbankKompatibilitaetNummernTest extends NummernAufPostgres {

    @Test
    @DisplayName("Die Migration legt genau die Regeln an, die auch der Code als Auslieferung kennt")
    void ausgelieferteRegeln() {
        tx.executeWithoutResult(s -> {
            for (NummernBereich bereich : NummernBereich.values()) {
                assertThat(regeln.geltende(bereich)).isEqualTo(NummernRegelWerte.auslieferung(bereich));
            }
        });
    }

    @Test
    @DisplayName("Gleichzeitig angelegte Dokumente: auch der erste Beleg des Monats, keine Doppelten, keine Lücken")
    void dokumenteGleichzeitig() throws Exception {
        List<List<String>> jeThread = gleichzeitig(IntStream.range(0, GLEICHZEITIG).<Callable<List<String>>>mapToObj(t -> () ->
                IntStream.range(0, 10).mapToObj(i -> anlegen(AusgangsGeschaeftsDokumentTyp.RECHNUNG, null).getDokumentNummer()).toList())
                .toList());
        assertThat(jeThread.stream().flatMap(List::stream).sorted()).containsExactlyElementsOf(
                IntStream.rangeClosed(1, 40).mapToObj("RE-2098/12/%05d"::formatted).toList());
        assertThat(pruefer.verify().isIntakt()).isTrue();
    }

    @Test
    @DisplayName("Scheitert das Speichern, ist auch die Nummer nicht verbraucht")
    void ruecknahmeVerbrauchtNichts() {
        anlegen(AusgangsGeschaeftsDokumentTyp.RECHNUNG, null);
        tx.executeWithoutResult(s -> {
            AusgangsGeschaeftsDokument d = dokument(AusgangsGeschaeftsDokumentTyp.RECHNUNG, null);
            dokumentNummern.vergib(d);
            assertThat(d.getDokumentNummer()).isEqualTo("RE-2098/12/00002");
            s.setRollbackOnly();
        });
        assertThat(anlegen(AusgangsGeschaeftsDokumentTyp.ANGEBOT, null).getDokumentNummer()).isEqualTo("AG-2098/12/00002");
    }

    @Test
    @DisplayName("Mehrere Folgedokumente gleichzeitig: jedes bekommt seine eigene Endung")
    void endungenGleichzeitig() throws Exception {
        regel("DOKUMENT", "{JJJJ}-{NR}", "JAHR", "BETRIEB", 1, null, true);
        AusgangsGeschaeftsDokument ab = anlegen(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, null);
        List<String> nummern = gleichzeitig(IntStream.range(0, GLEICHZEITIG).<Callable<String>>mapToObj(t -> () ->
                anlegen(AusgangsGeschaeftsDokumentTyp.TEILRECHNUNG, ab).getDokumentNummer()).toList());
        assertThat(nummern).containsExactlyInAnyOrder("TR-2098-1", "TR-2098-1-2", "TR-2098-1-3", "TR-2098-1-4");
    }

    @Test
    @DisplayName("Nummern gelöschter Entwürfe kommen nie wieder, auch nicht nach Senken der nächsten Nummer")
    void geloeschteNummernBleibenVergeben() {
        regel("DOKUMENT", "{JJJJ}-{NR}", "JAHR", "BETRIEB", 1, 5L, true);
        AusgangsGeschaeftsDokument ag = anlegen(AusgangsGeschaeftsDokumentTyp.ANGEBOT, null);
        AusgangsGeschaeftsDokument re = anlegen(AusgangsGeschaeftsDokumentTyp.RECHNUNG, ag);
        assertThat(re.getDokumentNummer()).isEqualTo("RE-2098-5");
        loeschen(re);
        assertThat(anlegen(AusgangsGeschaeftsDokumentTyp.RECHNUNG, ag).getDokumentNummer()).isEqualTo("RE-2098-5-2");

        AusgangsGeschaeftsDokument sechs = anlegen(AusgangsGeschaeftsDokumentTyp.RECHNUNG, null);
        assertThat(sechs.getDokumentNummer()).isEqualTo("RE-2098-6");
        loeschen(sechs);
        assertThatThrownBy(() -> regel("DOKUMENT", "{JJJJ}-{NR}", "JAHR", "BETRIEB", 1, 6L, true)).hasMessageContaining("6");
        // selbst wenn der Zähler von außen zurückgesetzt wird
        jdbc.update("UPDATE nummern_zaehler SET naechste = 5, hoechste_vergebene = NULL WHERE bereich = 'DOKUMENT'");
        assertThat(anlegen(AusgangsGeschaeftsDokumentTyp.RECHNUNG, null).getDokumentNummer()).isEqualTo("RE-2098-7");
    }

    @Test
    @DisplayName("Neue Kunden gleichzeitig: jeder bekommt seine eigene Kundenzahl")
    void kundenzahlenGleichzeitig() throws Exception {
        regel("AUFTRAG", "{JJJJ}/{MM}/{KJ:3}{NR:2}", "JAHR", "KUNDE", 0, null, false);
        List<Kunde> neue = IntStream.range(0, GLEICHZEITIG).mapToObj(this::kunde).toList();
        List<String> nummern = gleichzeitig(neue.stream().<Callable<String>>map(k -> () -> auftrag(k)).toList());
        assertThat(nummern).containsExactlyInAnyOrder("2098/12/00100", "2098/12/00200", "2098/12/00300", "2098/12/00400");
    }

    @Test
    @DisplayName("Derselbe neue Kunde gleichzeitig: eine Kundenzahl, fortlaufende Aufträge")
    void derselbeKundeGleichzeitig() throws Exception {
        regel("AUFTRAG", "{JJJJ}/{MM}/{KJ:3}{NR:2}", "JAHR", "KUNDE", 0, null, false);
        Kunde k = kunde(1);
        List<String> nummern = gleichzeitig(IntStream.range(0, GLEICHZEITIG).<Callable<String>>mapToObj(t -> () -> auftrag(k)).toList());
        assertThat(nummern).containsExactlyInAnyOrder("2098/12/00100", "2098/12/00101", "2098/12/00102", "2098/12/00103");
    }

    @Test
    @DisplayName("Zwei speichern dieselbe Regel: Der zweite bekommt 409, das Protokoll genau einen Eintrag")
    void gleichzeitigGespeichert() throws Exception {
        List<Object> ergebnisse = gleichzeitig(IntStream.range(0, 2).<Callable<Object>>mapToObj(t -> () -> {
            try {
                return einstellungen.speichere("DOKUMENT", new NummernRegelDto("DOKUMENT", "MUSTER", "{JJJJ}-{NR:" + (t + 1) + "}",
                        "", "", "JAHR", "BETRIEB", 1, null, false, null, 0L), "Max Mustermann").version();
            } catch (ResponseStatusException e) {
                return e.getStatusCode().value();
            }
        }).toList());
        assertThat(ergebnisse).containsExactlyInAnyOrder(1L, 409);
        assertThat(einstellungen.protokoll(0, 10).gesamt()).isEqualTo(1);
        assertThat(einstellungen.protokoll(0, 999).size()).isEqualTo(50);
    }

    /** Stand vor V473: alter Zähler, kurze Spalten, keine neuen Tabellen. */
    private void zurueckAufV472() {
        for (String tabelle : List.of("nummern_dokument_praefix", "nummern_regel", "nummern_zaehler", "nummern_kundenzahl", "nummern_protokoll")) {
            jdbc.execute("DROP TABLE " + tabelle);
        }
        jdbc.execute("CREATE TABLE ausgangs_geschaeftsdokument_counter (id BIGSERIAL PRIMARY KEY, monat_key VARCHAR(7) NOT NULL UNIQUE, zaehler BIGINT NOT NULL)");
        jdbc.execute("DROP INDEX idx_ausgangs_gd_audit_dokument_nummer");
        jdbc.execute("ALTER TABLE ausgangs_geschaeftsdokument DROP COLUMN nummer_basis, ALTER COLUMN dokument_nummer TYPE VARCHAR(20)");
        jdbc.execute("ALTER TABLE ausgangs_geschaeftsdokument_audit ALTER COLUMN dokument_nummer TYPE VARCHAR(20)");
        jdbc.execute("ALTER TABLE anfrage DROP COLUMN anfragenummer");
    }

    @Test
    @DisplayName("Update im laufenden Monat: Zähler laufen nahtlos weiter, die Prüfsummen-Kette bleibt heil")
    void updateAendertKeineNummernfolge() {
        AusgangsGeschaeftsDokument alt = anlegen(AusgangsGeschaeftsDokumentTyp.RECHNUNG, null);
        Kunde k = kunde(1);
        String standardVorher = tx.execute(s -> auftragsNummern.standard(HEUTE, k.getId()).auftragsnummer());
        String hashVorher = jdbc.queryForObject("SELECT entry_hash FROM ausgangs_geschaeftsdokument_audit WHERE chain_index = ?",
                String.class, letzterIndex + 1);
        zurueckAufV472();
        jdbc.update("INSERT INTO ausgangs_geschaeftsdokument_counter (monat_key, zaehler) VALUES ('2098/11', 7), ('2098/12', 42), ('2099/01', 0)");

        migration();
        migration();

        assertThat(jdbc.queryForObject("SELECT to_regclass('ausgangs_geschaeftsdokument_counter')::text", String.class)).isNull();
        assertThat(jdbc.queryForList("SELECT zeitraum || ':' || naechste || ':' || COALESCE(hoechste_vergebene::text, '-') "
                + "FROM nummern_zaehler ORDER BY zeitraum", String.class)).containsExactly("2098/11:8:7", "2098/12:43:42", "2099/01:1:-");
        assertThat(anlegen(AusgangsGeschaeftsDokumentTyp.ANGEBOT, null).getDokumentNummer()).isEqualTo("AG-2098/12/00043");
        assertThat(anlegen(AusgangsGeschaeftsDokumentTyp.RECHNUNG, alt).getDokumentNummer()).isEqualTo("RE-2098/12/00044");
        assertThat(tx.<String>execute(s -> auftragsNummern.standard(HEUTE, k.getId()).auftragsnummer())).isEqualTo(standardVorher)
                .isEqualTo("2098/12/00100");
        tx.executeWithoutResult(s -> assertThat(regeln.geltende(NummernBereich.ANFRAGE).eigenesMuster()).isFalse());

        // lange Nummer im eigenen Format: ebenfalls prüfbar, alte Einträge unverändert
        regel("DOKUMENT", "{JJJJ}-" + "L".repeat(26) + "-{NR:5}", "JAHR", "BETRIEB", 1, null, false);
        assertThat(anlegen(AusgangsGeschaeftsDokumentTyp.RECHNUNG, null).getDokumentNummer()).hasSize(40);
        assertThat(jdbc.queryForObject("SELECT entry_hash FROM ausgangs_geschaeftsdokument_audit WHERE chain_index = ?",
                String.class, letzterIndex + 1)).isEqualTo(hashVorher);
        AuditChainVerifier.Bericht bericht = pruefer.verify();
        assertThat(bericht.isIntakt()).as(bericht.getFehler().toString()).isTrue();
        assertThat(bericht.getLetzterChainIndex()).isEqualTo(letzterIndex + 4);
    }

    @Test
    @DisplayName("Im laufenden Betrieb gewechselt: Das eigene Muster zählt hinter dem Bestand weiter")
    void wechselMitBestand() {
        Kunde k = kunde(1);
        tx.executeWithoutResult(s -> {
            Projekt p = new Projekt();
            p.setBauvorhaben(marke);
            p.setAnlegedatum(HEUTE);
            p.setBruttoPreis(BigDecimal.ZERO);
            p.setKundenId(k);
            p.setAuftragsnummer("2098/11/09600");
            projekte.save(p);
        });
        regel("AUFTRAG", "{JJJJ}/{MM}/{KJ:3}{NR:2}", "JAHR", "KUNDE", 0, null, false);
        assertThat(auftrag(k)).isEqualTo("2098/12/09601");
        assertThat(auftrag(kunde(2))).isEqualTo("2098/12/09700");
        assertThat(new NummernRegelWerte(NummernBereich.AUFTRAG, NummernFormat.MUSTER, "{JJJJ}/{MM}/{KJ:3}{NR:2}", "", "",
                NummernZeitraum.JAHR, NummernZaehlbereich.KUNDE, 0, false, Map.of()))
                .isEqualTo(tx.<NummernRegelWerte>execute(s -> regeln.geltende(NummernBereich.AUFTRAG)));
    }
}
