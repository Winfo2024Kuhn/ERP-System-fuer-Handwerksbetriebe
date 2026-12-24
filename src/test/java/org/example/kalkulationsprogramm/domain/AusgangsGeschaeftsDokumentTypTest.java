package org.example.kalkulationsprogramm.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Nummernkreis-Präfix je Dokumenttyp und welche Arten es als E-Rechnung gibt. */
class AusgangsGeschaeftsDokumentTypTest {

    @Test
    void praefixeDerNummernkreise() {
        assertThat(AusgangsGeschaeftsDokumentTyp.ANGEBOT.praefix()).isEqualTo("AG");
        assertThat(AusgangsGeschaeftsDokumentTyp.NACHTRAGSANGEBOT.praefix()).isEqualTo("NA");
        assertThat(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG.praefix()).isEqualTo("AB");
        assertThat(AusgangsGeschaeftsDokumentTyp.RECHNUNG.praefix()).isEqualTo("RE");
        assertThat(AusgangsGeschaeftsDokumentTyp.TEILRECHNUNG.praefix()).isEqualTo("TR");
        assertThat(AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG.praefix()).isEqualTo("AR");
        assertThat(AusgangsGeschaeftsDokumentTyp.SCHLUSSRECHNUNG.praefix()).isEqualTo("SR");
        assertThat(AusgangsGeschaeftsDokumentTyp.GUTSCHRIFT.praefix()).isEqualTo("GU");
        assertThat(AusgangsGeschaeftsDokumentTyp.STORNO.praefix()).isEqualTo("ST");
    }

    @ParameterizedTest
    @EnumSource(value = AusgangsGeschaeftsDokumentTyp.class,
            names = { "ZAHLUNGSERINNERUNG", "ERSTE_MAHNUNG", "ZWEITE_MAHNUNG" })
    void mahnTypenHabenKeinenNummernkreis(AusgangsGeschaeftsDokumentTyp typ) {
        assertThat(typ.hatNummernkreis()).isFalse();
        assertThatThrownBy(typ::praefix).isInstanceOf(IllegalStateException.class);
    }

    @ParameterizedTest
    @EnumSource(AusgangsGeschaeftsDokumentTyp.class)
    void eRechnungNurFuerRechnungenGutschriftUndStorno(AusgangsGeschaeftsDokumentTyp typ) {
        boolean erwartet = switch (typ) {
            case RECHNUNG, TEILRECHNUNG, ABSCHLAGSRECHNUNG, SCHLUSSRECHNUNG, GUTSCHRIFT, STORNO -> true;
            case ANGEBOT, NACHTRAGSANGEBOT, AUFTRAGSBESTAETIGUNG,
                    ZAHLUNGSERINNERUNG, ERSTE_MAHNUNG, ZWEITE_MAHNUNG -> false;
        };
        assertThat(typ.erlaubtERechnung()).isEqualTo(erwartet);
    }
}
