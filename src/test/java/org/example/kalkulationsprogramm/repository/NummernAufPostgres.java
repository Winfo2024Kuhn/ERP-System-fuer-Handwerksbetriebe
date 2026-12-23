package org.example.kalkulationsprogramm.repository;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.dto.Nummern.NummernRegelDto;
import org.example.kalkulationsprogramm.service.AuditChainVerifier;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentAuditService;
import org.example.kalkulationsprogramm.service.nummern.AuftragsNummern;
import org.example.kalkulationsprogramm.service.nummern.DokumentNummern;
import org.example.kalkulationsprogramm.service.nummern.NummernEinstellungen;
import org.example.kalkulationsprogramm.service.nummern.NummernKunde;
import org.example.kalkulationsprogramm.service.nummern.NummernRegeln;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Gemeinsames der Nummern-Tests gegen echtes PostgreSQL: Verbindung, feste Uhr, Anlegen und Aufräumen. Jede
 * Klasse trägt die Annotationen selbst (Spring vererbt {@code @Import} nicht verlässlich).
 */
abstract class NummernAufPostgres {

    static final int GLEICHZEITIG = 4;
    static final LocalDate HEUTE = LocalDate.of(2098, 12, 23);

    @TestConfiguration
    @ComponentScan(basePackageClasses = NummernRegeln.class)
    static class Nummern {
        @Bean
        Clock clock() {
            return Clock.fixed(Instant.parse("2098-12-23T10:00:00Z"), ZoneId.of("Europe/Berlin"));
        }
    }

    @DynamicPropertySource
    static void datenbank(DynamicPropertyRegistry r) {
        KompatibilitaetsDatenbank.eintragen(r);
        r.add("spring.datasource.hikari.maximum-pool-size", () -> "5");
    }

    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transaktionen;
    @Autowired NummernRegeln regeln;
    @Autowired NummernEinstellungen einstellungen;
    @Autowired DokumentNummern dokumentNummern;
    @Autowired AuftragsNummern auftragsNummern;
    @Autowired AusgangsGeschaeftsDokumentAuditService audit;
    @Autowired AuditChainVerifier pruefer;
    @Autowired AusgangsGeschaeftsDokumentRepository dokumente;
    @Autowired ProjektRepository projekte;
    @Autowired KundeRepository kunden;

    final String marke = "NR-" + UUID.randomUUID().toString().substring(0, 8);
    TransactionTemplate tx;
    long letzterIndex;
    private String letzterHash;

    @BeforeEach
    void merkeKette() {
        tx = new TransactionTemplate(transaktionen);
        List<Map<String, Object>> stand = jdbc.queryForList("SELECT last_chain_index, last_entry_hash FROM audit_chain_state WHERE id = 1");
        letzterIndex = stand.isEmpty() ? -1 : ((Number) stand.getFirst().get("last_chain_index")).longValue();
        letzterHash = stand.isEmpty() ? null : (String) stand.getFirst().get("last_entry_hash");
    }

    @AfterEach
    void aufraeumen() {
        jdbc.update("UPDATE ausgangs_geschaeftsdokument SET vorgaenger_id = NULL, ersatz_fuer_id = NULL WHERE betreff = ?", marke);
        jdbc.update("DELETE FROM ausgangs_geschaeftsdokument WHERE betreff = ?", marke);
        jdbc.update("DELETE FROM projekt WHERE bauvorhaben = ?", marke);
        jdbc.update("DELETE FROM kunde WHERE name = ?", marke);
        jdbc.update("DELETE FROM ausgangs_geschaeftsdokument_audit WHERE chain_index > ?", letzterIndex);
        jdbc.update("UPDATE audit_chain_state SET last_chain_index = ?, last_entry_hash = ? WHERE id = 1", letzterIndex, letzterHash);
        for (String tabelle : List.of("nummern_dokument_praefix", "nummern_regel", "nummern_zaehler", "nummern_kundenzahl", "nummern_protokoll")) {
            jdbc.execute("DROP TABLE IF EXISTS " + tabelle);
        }
        migration();
    }

    void migration() {
        jdbc.execute((java.sql.Connection verbindung) -> {
            ScriptUtils.executeSqlScript(verbindung, new org.springframework.core.io.support.EncodedResource(
                    new ClassPathResource("db/postgresql/migration/V473__nummern_fuer_belege.sql"), StandardCharsets.UTF_8),
                    false, false, "--", ScriptUtils.EOF_STATEMENT_SEPARATOR, "/*", "*/");
            return null;
        });
    }

    AusgangsGeschaeftsDokument dokument(AusgangsGeschaeftsDokumentTyp typ, AusgangsGeschaeftsDokument vorgaenger) {
        AusgangsGeschaeftsDokument d = new AusgangsGeschaeftsDokument();
        d.setTyp(typ);
        d.setDatum(HEUTE);
        d.setBetreff(marke);
        d.setVorgaenger(vorgaenger);
        return d;
    }

    AusgangsGeschaeftsDokument anlegen(AusgangsGeschaeftsDokumentTyp typ, AusgangsGeschaeftsDokument vorgaenger) {
        return tx.execute(s -> {
            AusgangsGeschaeftsDokument d = dokument(typ, vorgaenger);
            dokumentNummern.vergib(d);
            AusgangsGeschaeftsDokument gespeichert = dokumente.saveAndFlush(d);
            audit.protokolliereErstellung(gespeichert, null, null);
            return gespeichert;
        });
    }

    void loeschen(AusgangsGeschaeftsDokument d) {
        tx.executeWithoutResult(s -> {
            AusgangsGeschaeftsDokument frisch = dokumente.findById(d.getId()).orElseThrow();
            audit.protokolliereLoeschung(frisch, null, "Test", null);
            dokumente.delete(frisch);
        });
    }

    Kunde kunde(int i) {
        Kunde k = new Kunde();
        k.setKundennummer(marke + "-" + i);
        k.setName(marke);
        return kunden.saveAndFlush(k);
    }

    String auftrag(Kunde kunde) {
        return tx.execute(s -> {
            Projekt p = new Projekt();
            p.setBauvorhaben(marke);
            p.setAnlegedatum(HEUTE);
            p.setBruttoPreis(BigDecimal.ZERO);
            p.setKundenId(kunde);
            p.setAuftragsnummer(auftragsNummern.vergib(HEUTE, NummernKunde.von(kunde)));
            return projekte.saveAndFlush(p).getAuftragsnummer();
        });
    }

    NummernRegelDto regel(String bereich, String muster, String neu, String je, int erste, Long naechste, boolean uebernehmen) {
        long version = einstellungen.lade().regeln().stream().filter(r -> r.bereich().equals(bereich)).findFirst().orElseThrow().version();
        return einstellungen.speichere(bereich, new NummernRegelDto(bereich, "MUSTER", muster, "", "", neu, je, erste, naechste,
                uebernehmen, null, version), "Max Mustermann");
    }

    static <T> List<T> gleichzeitig(List<Callable<T>> aufgaben) throws Exception {
        CyclicBarrier start = new CyclicBarrier(aufgaben.size());
        try (ExecutorService pool = Executors.newFixedThreadPool(aufgaben.size())) {
            List<Future<T>> laufend = aufgaben.stream().map(a -> pool.submit(() -> {
                start.await(10, TimeUnit.SECONDS);
                return a.call();
            })).toList();
            List<T> ergebnis = new ArrayList<>();
            for (Future<T> f : laufend) {
                ergebnis.add(f.get(60, TimeUnit.SECONDS));
            }
            return ergebnis;
        }
    }
}
