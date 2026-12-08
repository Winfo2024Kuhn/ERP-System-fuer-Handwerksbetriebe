package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MitarbeiterArt;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodeHash;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(showSql = false)
class MitarbeiterMenschenRepositoryTest {
    @Autowired MitarbeiterRepository repository;

    @Test
    void menschenFilterErhaltenAusgeschiedeneUndTrennenHeutigeKontofuehrung() {
        Mitarbeiter aktiv = person("aktiv", MitarbeiterArt.MENSCH, true, true);
        Mitarbeiter ohneKonto = person("ohne-konto", MitarbeiterArt.MENSCH, true, false);
        Mitarbeiter ausgeschieden = person("ausgeschieden", MitarbeiterArt.MENSCH, false, true);
        Mitarbeiter system = person("system", MitarbeiterArt.SYSTEM, true, false);
        person("system-inaktiv", MitarbeiterArt.SYSTEM, false, false);

        assertThat(repository.findMenschen()).containsExactlyInAnyOrder(aktiv, ohneKonto, ausgeschieden);
        assertThat(repository.findAktiveMenschen()).containsExactlyInAnyOrder(aktiv, ohneKonto);
        assertThat(repository.findAktiveMenschenMitZeitkonto()).containsExactly(aktiv);
        // Die alte API behält bewusst ihre bisherige Semantik.
        assertThat(repository.findByAktivTrue()).containsExactlyInAnyOrder(aktiv, ohneKonto, system);
    }

    @Test
    void codeAnmeldungMitUndOhneLockSchliesstSystemAusFunnelLookupNurUeberKennung() {
        Mitarbeiter mensch = person("mensch", MitarbeiterArt.MENSCH, true, false);
        Mitarbeiter system = person("system", MitarbeiterArt.SYSTEM, true, false);
        system.setSystemKennung("__SYSTEM_FUNNEL__");
        repository.saveAndFlush(system);
        person("ausgeschieden", MitarbeiterArt.MENSCH, false, true);
        assertThat(repository.findBySystemKennung("__SYSTEM_FUNNEL__")).contains(system);
        assertThat(repository.findBySystemKennung("mensch")).isEmpty();
        for (String code : new String[]{"system", "ausgeschieden", "unbekannt", "__SYSTEM_FUNNEL__", "'; DROP TABLE mitarbeiter; --"}) {
            assertThat(repository.findAktivenMenschZumAnmeldeCodeHash(AnmeldeCodeHash.von(code))).isEmpty();
            assertThat(repository.findAktivenMenschZumAnmeldeCodeHashForUpdate(AnmeldeCodeHash.von(code))).isEmpty();
        }
        assertThat(repository.findAktivenMenschZumAnmeldeCodeHash(AnmeldeCodeHash.von("mensch"))).contains(mensch);
        assertThat(repository.findAktivenMenschZumAnmeldeCodeHashForUpdate(AnmeldeCodeHash.von("mensch"))).contains(mensch);
        // Gesucht wird nur über den Hash, nie über den Code selbst.
        assertThat(repository.findAktivenMenschZumAnmeldeCodeHash("mensch")).isEmpty();
    }

    private Mitarbeiter person(String token, MitarbeiterArt art, boolean aktiv, boolean konto) {
        Mitarbeiter m = new Mitarbeiter();
        m.setVorname("Max");
        m.setNachname("Mustermann");
        m.setAnmeldeCodeHash(AnmeldeCodeHash.von(token));
        m.setArt(art);
        m.setAktiv(aktiv);
        m.setFuehrtZeitkonto(konto);
        return repository.saveAndFlush(m);
    }
}
