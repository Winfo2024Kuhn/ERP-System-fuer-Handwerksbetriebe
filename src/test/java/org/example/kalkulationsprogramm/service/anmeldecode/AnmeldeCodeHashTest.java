package org.example.kalkulationsprogramm.service.anmeldecode;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AnmeldeCodeHashTest {

    private static final String CODE = "3f2b9c1e-8a4d-4e7f-9b6a-1c2d3e4f5a6b";

    @Test
    void liefertSha256AlsKleineHexZahl() {
        // echo -n "3f2b9c1e-8a4d-4e7f-9b6a-1c2d3e4f5a6b" | shasum -a 256
        assertThat(AnmeldeCodeHash.von(CODE))
                .isEqualTo("474e8ce336b7dbac14b376afb21da109ca756b5ec75268d73b70236d45f219b5");
    }

    @Test
    void grossschreibungUndLeerraumZaehlenNicht() {
        assertThat(AnmeldeCodeHash.von("  " + CODE.toUpperCase() + "\n")).isEqualTo(AnmeldeCodeHash.von(CODE));
    }

    @Test
    void verschiedeneCodesHabenVerschiedeneHashes() {
        assertThat(AnmeldeCodeHash.von(CODE)).isNotEqualTo(AnmeldeCodeHash.von("00000000-0000-4000-8000-000000000000"));
    }

    @Test
    void leererCodeHatKeinenHash() {
        assertThat(AnmeldeCodeHash.von(null)).isNull();
        assertThat(AnmeldeCodeHash.von("   ")).isNull();
    }

    @Test
    void erkenntDasCodeFormat() {
        assertThat(AnmeldeCodeHash.istCodeFormat(CODE)).isTrue();
        assertThat(AnmeldeCodeHash.istCodeFormat(CODE.toUpperCase())).isTrue();
        assertThat(AnmeldeCodeHash.istCodeFormat("__SYSTEM_FUNNEL__")).isFalse();
        assertThat(AnmeldeCodeHash.istCodeFormat("'; DROP TABLE mitarbeiter; --")).isFalse();
        assertThat(AnmeldeCodeHash.istCodeFormat(null)).isFalse();
    }
}
