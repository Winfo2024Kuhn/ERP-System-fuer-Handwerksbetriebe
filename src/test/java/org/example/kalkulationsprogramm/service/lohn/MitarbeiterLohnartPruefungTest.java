package org.example.kalkulationsprogramm.service.lohn;

import org.example.kalkulationsprogramm.domain.Beschaeftigungsart;
import org.example.kalkulationsprogramm.domain.Lohnart;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Mitarbeiter.MitarbeiterErstellenDto;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Dummy-Person: Erika Musterfrau. */
class MitarbeiterLohnartPruefungTest {

    private static Mitarbeiter person(Beschaeftigungsart art) {
        Mitarbeiter m = new Mitarbeiter();
        m.setVorname("Erika");
        m.setNachname("Musterfrau");
        m.setBeschaeftigungsart(art);
        m.setFesterMonatslohn(new BigDecimal("999.00"));
        return m;
    }

    private static MitarbeiterErstellenDto dto(String lohnart, String betrag, Boolean keine) {
        MitarbeiterErstellenDto dto = new MitarbeiterErstellenDto();
        dto.setLohnart(lohnart);
        dto.setFesterMonatslohn(betrag == null ? null : new BigDecimal(betrag));
        dto.setKeineVerkaufbarenStunden(keine);
        return dto;
    }

    @Test
    void ohneAngabeIstEsStundenlohnOhneFestenBetrag() {
        Mitarbeiter m = person(Beschaeftigungsart.REGULAER);
        MitarbeiterLohnartPruefung.uebernehme(dto(null, "500", null), m);

        assertThat(m.getLohnart()).isEqualTo(Lohnart.STUNDENLOHN);
        assertThat(m.getFesterMonatslohn()).isNull();
        assertThat(m.getKeineVerkaufbarenStunden()).isFalse();
    }

    @Test
    void leereAngabeIstAuchStundenlohn() {
        Mitarbeiter m = person(Beschaeftigungsart.REGULAER);
        MitarbeiterLohnartPruefung.uebernehme(dto("  ", null, false), m);
        assertThat(m.getLohnart()).isEqualTo(Lohnart.STUNDENLOHN);
    }

    @Test
    void monatslohnMitBetragWirdGespeichert() {
        Mitarbeiter m = person(Beschaeftigungsart.REGULAER);
        MitarbeiterLohnartPruefung.uebernehme(dto("MONATSLOHN", "2500.00", true), m);

        assertThat(m.getLohnart()).isEqualTo(Lohnart.MONATSLOHN);
        assertThat(m.getFesterMonatslohn()).isEqualByComparingTo("2500.00");
        assertThat(m.getKeineVerkaufbarenStunden()).isTrue();
    }

    @Test
    void monatslohnOhneBetragOderNull400() {
        for (String betrag : new String[]{null, "0", "-5"}) {
            assertThatThrownBy(() -> MitarbeiterLohnartPruefung.uebernehme(dto("MONATSLOHN", betrag, null),
                    person(Beschaeftigungsart.REGULAER)))
                    .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                        assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
                        assertThat(e.getReason()).isEqualTo("Bitte einen festen Monatslohn über 0 € eintragen.");
                    });
        }
    }

    @Test
    void minijobGrenzeNurBeiMinijob() {
        Mitarbeiter minijob = person(Beschaeftigungsart.MINIJOB);
        MitarbeiterLohnartPruefung.uebernehme(dto("MINIJOB_GRENZE", "450", true), minijob);
        assertThat(minijob.getLohnart()).isEqualTo(Lohnart.MINIJOB_GRENZE);
        assertThat(minijob.getFesterMonatslohn()).isNull();

        assertThatThrownBy(() -> MitarbeiterLohnartPruefung.uebernehme(dto("MINIJOB_GRENZE", null, null),
                person(Beschaeftigungsart.REGULAER)))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getReason()).isEqualTo("Die Minijob-Grenze geht nur bei Beschäftigungsart Minijob."));
    }

    @Test
    void unbekannteLohnart400() {
        for (String wert : new String[]{"JAHRESLOHN", "'; DROP TABLE mitarbeiter; --", "<script>alert(1)</script>",
                "monatslohn"}) {
            assertThatThrownBy(() -> MitarbeiterLohnartPruefung.uebernehme(dto(wert, "1", null),
                    person(Beschaeftigungsart.REGULAER)))
                    .isInstanceOfSatisfying(ResponseStatusException.class,
                            e -> assertThat(e.getReason()).isEqualTo("Bitte eine gültige Lohnart wählen."));
        }
    }

    @Test
    void zuHoherMonatslohn400() {
        assertThatThrownBy(() -> MitarbeiterLohnartPruefung.uebernehme(dto("MONATSLOHN", "100000000", null),
                person(Beschaeftigungsart.REGULAER)))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
    }
}
