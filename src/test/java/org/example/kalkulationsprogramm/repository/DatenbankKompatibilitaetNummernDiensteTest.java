package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.stream.IntStream;

import org.example.kalkulationsprogramm.config.FlywayStartSetupConfig;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AusgangsGeschaeftsDokumentErstellenDto;
import org.example.kalkulationsprogramm.service.AuditChainVerifier;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentAuditService;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentService;
import org.example.kalkulationsprogramm.service.kundenzahlung.Gutschriftverrechnung;
import org.example.kalkulationsprogramm.service.kundenzahlung.Nettoanteile;
import org.example.kalkulationsprogramm.service.kundenzahlung.Postenstatus;
import org.example.kalkulationsprogramm.service.kundenzahlung.Zahlungsprotokoll;
import org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService;
import org.example.kalkulationsprogramm.service.skonto.SkontoVorgaben;
import org.example.kalkulationsprogramm.service.skonto.SkontoZusagen;
import org.example.kalkulationsprogramm.service.steuer.SteuerartErmittlung;
import org.example.kalkulationsprogramm.util.Rechnungsnummern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Die echten Dienste gegen PostgreSQL: Löschen über den {@code AusgangsGeschaeftsDokumentService} samt
 * Eintrag im Prüfprotokoll, Regeländerung während der Vergabe und die Abfragen zum Offenen Posten.
 *
 * <p>Läuft nur mit {@code -Dkompat.db.url=jdbc:postgresql://…}. Alles Angelegte wird wieder entfernt.</p>
 */
@DataJpaTest(showSql = false, properties = { "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true", "spring.flyway.baseline-on-migrate=true", "spring.flyway.out-of-order=true",
        "spring.flyway.validate-on-migrate=false", "spring.jpa.show-sql=false" })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({ FlywayStartSetupConfig.class, AusgangsGeschaeftsDokumentAuditService.class, AuditChainVerifier.class,
        AusgangsGeschaeftsDokumentService.class, ProjektpreisService.class, SteuerartErmittlung.class,
        SkontoVorgaben.class, SkontoZusagen.class, Gutschriftverrechnung.class, Postenstatus.class, Nettoanteile.class,
        Zahlungsprotokoll.class,
        NummernAufPostgres.Nummern.class })
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@EnabledIfSystemProperty(named = "kompat.db.url", matches = "jdbc:postgresql:.*")
class DatenbankKompatibilitaetNummernDiensteTest extends NummernAufPostgres {

    @Autowired AusgangsGeschaeftsDokumentService dienst;
    @Autowired ProjektDokumentRepository posten;

    private AusgangsGeschaeftsDokument lege(AusgangsGeschaeftsDokumentTyp typ, AusgangsGeschaeftsDokument vorgaenger) {
        AusgangsGeschaeftsDokumentErstellenDto dto = new AusgangsGeschaeftsDokumentErstellenDto();
        dto.setTyp(typ);
        dto.setBetreff(marke);
        dto.setDatum(HEUTE);
        dto.setBetragNetto(new BigDecimal("100.00"));
        dto.setVorgaengerId(vorgaenger == null ? null : vorgaenger.getId());
        return dienst.erstellen(dto, null, "127.0.0.1");
    }

    /** Beim Anlegen bekommen Angebot und AB keinen Protokolleintrag, erst das Löschen schreibt einen. */
    @Test
    @DisplayName("Angebot und AB über den Dienst gelöscht: Eintrag GELOESCHT bleibt, die Nummer kommt nie wieder")
    void geloeschteAngeboteUndAuftragsbestaetigungen() {
        AusgangsGeschaeftsDokument erstes = lege(AusgangsGeschaeftsDokumentTyp.ANGEBOT, null);
        assertThat(erstes.getDokumentNummer()).isEqualTo("AG-2098/12/00001");
        dienst.loeschen(erstes.getId(), "Doch kein Angebot", null, "127.0.0.1");
        jdbc.update("UPDATE nummern_zaehler SET naechste = 1, hoechste_vergebene = NULL WHERE bereich = 'DOKUMENT'");
        assertThat(lege(AusgangsGeschaeftsDokumentTyp.ANGEBOT, null).getDokumentNummer()).isEqualTo("AG-2098/12/00002");

        regel("DOKUMENT", "{JJJJ}-{NR}", "JAHR", "BETRIEB", 1, null, true);
        AusgangsGeschaeftsDokument ag = lege(AusgangsGeschaeftsDokumentTyp.ANGEBOT, null);
        AusgangsGeschaeftsDokument ab = lege(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, ag);
        assertThat(ab.getDokumentNummer()).isEqualTo("AB-2098-1");
        dienst.loeschen(ab.getId(), "Falsch angelegt", null, "127.0.0.1");
        assertThat(lege(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, ag).getDokumentNummer()).isEqualTo("AB-2098-1-2");

        assertThat(jdbc.queryForList("SELECT dokument_nummer FROM ausgangs_geschaeftsdokument_audit WHERE chain_index > ? "
                + "AND aktion = 'GELOESCHT' ORDER BY chain_index", String.class, letzterIndex))
                .containsExactly("AG-2098/12/00001", "AB-2098-1");
        assertThat(pruefer.verify().isIntakt()).isTrue();
    }

    @Test
    @DisplayName("Regel wird geändert, während andere anlegen: jede Nummer einmal, jede nach der alten oder neuen Regel")
    void regelaenderungWaehrendDerVergabe() throws Exception {
        List<Callable<List<String>>> aufgaben = new ArrayList<>(IntStream.range(0, GLEICHZEITIG - 1)
                .<Callable<List<String>>>mapToObj(t -> () -> IntStream.range(0, 15).mapToObj(i ->
                        anlegen(AusgangsGeschaeftsDokumentTyp.RECHNUNG, null).getDokumentNummer()).toList()).toList());
        aufgaben.add(() -> {
            for (int i = 0; i < 6; i++) {
                boolean neu = i % 2 == 0;
                regel("DOKUMENT", neu ? "{JJJJ}-{NR}" : "{JJJJ}/{MM}/{NR:5}", neu ? "JAHR" : "MONAT", "BETRIEB", 1, null, neu);
            }
            return List.of();
        });

        List<String> nummern = gleichzeitig(aufgaben).stream().flatMap(List::stream).toList();

        assertThat(nummern).hasSize(45).doesNotHaveDuplicates()
                .allMatch(nummer -> nummer.matches("RE-2098-\\d{1,2}|RE-2098/12/\\d{5}"));
        assertThat(pruefer.verify().isIntakt()).isTrue();
        assertThat(einstellungen.protokoll(0, 10).gesamt()).isEqualTo(6);
        // Am Ende gilt wieder das mitgelieferte Muster, ohne Lücke hinter dem eigenen Bestand
        long imMonat = nummern.stream().filter(nummer -> nummer.startsWith("RE-2098/12/")).count();
        assertThat(anlegen(AusgangsGeschaeftsDokumentTyp.RECHNUNG, null).getDokumentNummer())
                .isEqualTo("RE-2098/12/%05d".formatted(imMonat + 1));
    }

    @Test
    @DisplayName("Offener Posten: exakte Nummer zählt, Verwechselbares mit eigenem Dokument dahinter nie")
    void offenerPostenJeRechnung() {
        tx.executeWithoutResult(s -> {
            Projekt projekt = new Projekt();
            projekt.setBauvorhaben(marke);
            projekt.setAuftragsnummer(marke);
            projekt.setAnlegedatum(HEUTE);
            projekt.setBruttoPreis(BigDecimal.ZERO);
            projekt.setKundenId(kunde(1));
            projekte.save(projekt);
            for (String nummer : List.of("R-2098-7", "2098/12/00044", "2098/12/00045", "re-2098/12/00046")) {
                ProjektGeschaeftsdokument eintrag = new ProjektGeschaeftsdokument();
                eintrag.setProjekt(projekt);
                eintrag.setDokumentid(nummer);
                eintrag.setGeschaeftsdokumentart("Rechnung");
                eintrag.setOriginalDateiname("r.pdf");
                eintrag.setGespeicherterDateiname(marke + nummer + ".pdf");
                posten.save(eintrag);
            }
            eigene("R-2098-7", AusgangsGeschaeftsDokumentTyp.RECHNUNG);
            eigene("r-2098-7", AusgangsGeschaeftsDokumentTyp.TEILRECHNUNG);
            eigene("RE-2098/12/00044", AusgangsGeschaeftsDokumentTyp.RECHNUNG);
            eigene("RE-2098/12/00045", AusgangsGeschaeftsDokumentTyp.RECHNUNG);
            eigene("TR-2098/12/00045", AusgangsGeschaeftsDokumentTyp.TEILRECHNUNG);
            posten.flush();

            assertThat(schonErfasst("R-2098-7")).isTrue();
            assertThat(schonErfasst("r-2098-7")).isFalse();
            assertThat(schonErfasst("RE-2098/12/00044")).isTrue();
            assertThat(schonErfasst("RE-2098/12/00045")).isFalse();
            assertThat(schonErfasst("TR-2098/12/00045")).isFalse();
            assertThat(schonErfasst("RE-2098/12/00046")).isTrue();
            s.setRollbackOnly();
        });
    }

    private boolean schonErfasst(String nummer) {
        return posten.istEigeneRechnungSchonErfasst(nummer, Rechnungsnummern.schreibweisen(nummer));
    }

    private void eigene(String nummer, AusgangsGeschaeftsDokumentTyp typ) {
        AusgangsGeschaeftsDokument d = dokument(typ, null);
        d.setDokumentNummer(nummer);
        dokumente.saveAndFlush(d);
    }
}
