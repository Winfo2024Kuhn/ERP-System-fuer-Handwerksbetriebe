package org.example.kalkulationsprogramm.dto.Mitarbeiter;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Der Code darf über {@code toString()} (etwa DEBUG-Logs von Spring MVC) nie im Log landen. */
class AnmeldeCodeDtoTest {

    private static final String CODE = "3f2b9c1e-8a4d-4e7f-9b6a-1c2d3e4f5a6b";

    @Test
    void toStringVerbirgtDenCode() {
        String text = new AnmeldeCodeDto(true, true, CODE).toString();

        assertThat(text).doesNotContain(CODE).doesNotContain("3f2b9c1e").contains("vorhanden=true", "anzeigbar=true", "code=***");
    }

    @Test
    void toStringOhneCodeZeigtDasAuch() {
        assertThat(AnmeldeCodeDto.nichtAnzeigbar().toString()).contains("code=null");
    }
}
