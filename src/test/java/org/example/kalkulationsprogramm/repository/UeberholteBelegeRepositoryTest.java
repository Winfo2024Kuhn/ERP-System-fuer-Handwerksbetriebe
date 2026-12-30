package org.example.kalkulationsprogramm.repository;

import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

/** Überholte Belege auf H2 (PostgreSQL: {@link DatenbankKompatibilitaetUeberholteBelegeTest}). */
@DataJpaTest(showSql = false)
class UeberholteBelegeRepositoryTest extends UeberholteBelegeTestfaelle {
}
