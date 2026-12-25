package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.service.nachkalkulation.ProjektNachkalkulationService;
import org.example.kalkulationsprogramm.service.steuer.Nettopreise;
import org.example.kalkulationsprogramm.service.steuer.SteuerartErmittlung;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

/** Nachkalkulation auf H2 (PostgreSQL: {@link DatenbankKompatibilitaetNachkalkulationTest}). */
@DataJpaTest(showSql = false)
@Import({ SteuerartErmittlung.class, Nettopreise.class, ProjektNachkalkulationService.class })
class ProjektNachkalkulationRepositoryTest extends ProjektNachkalkulationTestfaelle {
}
