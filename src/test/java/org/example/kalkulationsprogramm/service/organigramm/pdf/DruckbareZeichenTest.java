package org.example.kalkulationsprogramm.service.organigramm.pdf;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DruckbareZeichenTest {

    @Test
    void wasDieSchriftKannBleibt() {
        assertThat(DruckbareZeichen.fuer("Jörg Müßig – „Büro“ € é")).isEqualTo("Jörg Müßig – „Büro“ € é");
    }

    @Test
    @DisplayName("Fremde Buchstaben werden zum nächsten lateinischen, der Rest zu einem Fragezeichen")
    void ersatz() {
        assertThat(DruckbareZeichen.fuer("Łukasz Şahin Đorđe Dvořák ı")).isEqualTo("Lukasz Sahin Dorde Dvorák i");
        assertThat(DruckbareZeichen.fuer("Иван 😀")).isEqualTo("???? ?");
    }

    @Test
    void steuerzeichenUndLeeres() {
        assertThat(DruckbareZeichen.fuer("Max\n\u0000Muster\u202E")).isEqualTo("Max  Muster");
        assertThat(DruckbareZeichen.fuer(null)).isEmpty();
        assertThat(DruckbareZeichen.fuer("  ")).isEmpty();
    }
}
