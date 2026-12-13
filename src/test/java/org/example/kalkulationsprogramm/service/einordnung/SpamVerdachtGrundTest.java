package org.example.kalkulationsprogramm.service.einordnung;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

/** Der Satz zum Hinweis „Vielleicht Spam“ kommt aus den Belegen der Einordnung. */
class SpamVerdachtGrundTest {

    private static final LocalDateTime JETZT = LocalDateTime.of(2026, 12, 13, 9, 0);

    private static Einordnung mitVerdacht(String belege) {
        Einordnung e = new Einordnung();
        e.setze(EinordnungKategorie.POSTEINGANG, EinordnungQuelle.AUTOMATISCH, belege, 2, JETZT,
                EinordnungVerdacht.SPAM);
        return e;
    }

    @Test
    void ohneVerdachtKeinGrund() {
        Einordnung e = new Einordnung();
        e.setze(EinordnungKategorie.POSTEINGANG, EinordnungQuelle.AUTOMATISCH, "VERDACHT_UNKLAR", 2, JETZT);

        assertThat(SpamVerdachtGrund.hatVerdacht(e)).isFalse();
        assertThat(SpamVerdachtGrund.text(e)).isNull();
        assertThat(SpamVerdachtGrund.text(null)).isNull();
    }

    @Test
    void festeSaetzeJeGrund() {
        assertThat(SpamVerdachtGrund.text(mitVerdacht("VERDACHT_ABSENDERNAME,PUNKTE_10")))
                .isEqualTo("Der Absendername passt nicht zur Adresse.");
        assertThat(SpamVerdachtGrund.text(mitVerdacht("VERDACHT_UNKLAR,PUNKTE_55")))
                .isEqualTo("Die Prüfung war nicht eindeutig.");
        assertThat(SpamVerdachtGrund.text(mitVerdacht("VERDACHT_KI_UNSICHER,PUNKTE_55")))
                .isEqualTo("Die KI war sich nicht sicher.");
        assertThat(SpamVerdachtGrund.hatVerdacht(mitVerdacht("VERDACHT_UNKLAR"))).isTrue();
    }

    @Test
    void unbekannteBelegeGeltenAlsNichtEindeutig() {
        assertThat(SpamVerdachtGrund.text(mitVerdacht(null))).isEqualTo("Die Prüfung war nicht eindeutig.");
        assertThat(SpamVerdachtGrund.text(mitVerdacht("TEST"))).isEqualTo("Die Prüfung war nicht eindeutig.");
    }
}
