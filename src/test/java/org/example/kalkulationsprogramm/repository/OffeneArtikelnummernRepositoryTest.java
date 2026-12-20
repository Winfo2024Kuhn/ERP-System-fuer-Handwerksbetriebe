package org.example.kalkulationsprogramm.repository;

import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

/** „Neue Artikelnummern“ auf H2 (PostgreSQL: {@link DatenbankKompatibilitaetOffeneArtikelnummernTest}). */
@DataJpaTest(showSql = false)
class OffeneArtikelnummernRepositoryTest extends OffeneArtikelnummernTestfaelle {
}
