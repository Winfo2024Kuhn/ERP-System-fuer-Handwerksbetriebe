package org.example.kalkulationsprogramm.repository;

import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

/** BG-Bescheid-Abfragen auf H2 (PostgreSQL: {@link DatenbankKompatibilitaetBgBeitragsbescheidTest}). */
@DataJpaTest(showSql = false)
class BgBeitragsbescheidRepositoryTest extends BgBeitragsbescheidTestfaelle {
}
