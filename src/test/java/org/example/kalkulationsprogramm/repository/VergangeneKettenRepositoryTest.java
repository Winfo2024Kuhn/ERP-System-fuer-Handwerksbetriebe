package org.example.kalkulationsprogramm.repository;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.transaction.AfterTransaction;
import org.springframework.test.context.transaction.BeforeTransaction;

/** „Vergangene“ Bestellungen auf H2 (PostgreSQL: {@link DatenbankKompatibilitaetVergangeneKettenTest}). */
@DataJpaTest
class VergangeneKettenRepositoryTest extends VergangeneKettenTestfaelle {

    @Autowired JdbcTemplate jdbc;

    /**
     * Dokumente ohne Lieferant verbietet das Schema, ein Fall prüft sie trotzdem. H2 schließt bei Schemaänderungen die
     * Transaktion ab, deshalb davor und danach statt im Test.
     */
    @BeforeTransaction
    void lieferantDarfFehlen() {
        jdbc.execute("ALTER TABLE lieferant_dokument ALTER COLUMN lieferant_id DROP NOT NULL");
    }

    @AfterTransaction
    void lieferantWiederPflicht() {
        jdbc.execute("ALTER TABLE lieferant_dokument ALTER COLUMN lieferant_id SET NOT NULL");
    }
}
