package org.example.kalkulationsprogramm.service.benachrichtigung;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungEintragDto;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.Meldungsart;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.Wegklicken;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class MeldungsEinordnungTest {

    private static final LocalDate HEUTE = LocalDate.of(2026, 12, 15);

    private static BenachrichtigungEintragDto eingeordnet(String typ, String zeitpunkt) {
        return MeldungsEinordnung.einordnen(
                new BenachrichtigungEintragDto(typ + ":1", typ, "Titel", "Text", zeitpunkt, "/link"), HEUTE);
    }

    @ParameterizedTest
    @ValueSource(strings = { "SICHERUNG", "UPDATE", "URLAUBSANTRAG", "URLAUBSANTRAG_RUECKZUG", "LK_VIER_WOCHEN",
            "LK_UMSTELLEN", "LK_URLAUB", "LK_GESPRAECH", "EINGANG_FAELLIG", "AUSGANG_UEBERFAELLIG", "REKLAMATION",
            "MONATSABSCHLUSS", "SPRACHNACHRICHT", "EHEGATTENGEHALT_FEHLT", "BANKVERBINDUNG_NEU",
            "WERKSTOFFZEUGNIS_PRUEFEN", "RECHNUNG_NEU_AUFTEILEN", "ORGANIGRAMM" })
    @DisplayName("Aufgaben, die der Server selbst wegnimmt: weggeklickt heißt „später erinnern“")
    void aufgabenMitErinnerung(String typ) {
        assertThat(eingeordnet(typ, "2026-12-20").art()).isEqualTo(Meldungsart.ZU_TUN);
        assertThat(eingeordnet(typ, "2026-12-20").wegklicken()).isEqualTo(Wegklicken.SPAETER);
        assertThat(MeldungsEinordnung.istAufgabe(typ)).isTrue();
        assertThat(MeldungsEinordnung.kennt(typ)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = { "ANFRAGE_WEBSEITE", "ZEIT_AUTO_BEENDET", "ZEIT_UEBERSCHNEIDUNG", "ABWESENHEIT_VORSCHLAG",
            "VERPASSTER_ANRUF" })
    @DisplayName("Aufgaben, bei denen eine Erinnerung nichts bringt: weggeklickt heißt erledigt")
    void aufgabenVonHandErledigt(String typ) {
        assertThat(eingeordnet(typ, "2026-12-01").art()).isEqualTo(Meldungsart.ZU_TUN);
        assertThat(eingeordnet(typ, "2026-12-01").wegklicken()).isEqualTo(Wegklicken.ERLEDIGT);
        assertThat(eingeordnet(typ, "2026-12-01").dringend()).isFalse();
        assertThat(MeldungsEinordnung.kennt(typ)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = { "EMAIL", "MEIN_URLAUB_ENTSCHEIDUNG", "LK_LOHNFORTZAHLUNG_ENDET", "BAUTAGEBUCH", "RECHNUNG",
            "TERMIN", "LIEFERSCHEIN", "FREIGABE_ANGENOMMEN" })
    void neuigkeiten(String typ) {
        assertThat(eingeordnet(typ, "2026-12-01").art()).isEqualTo(Meldungsart.NEUIGKEIT);
        assertThat(eingeordnet(typ, "2026-12-01").wegklicken()).isEqualTo(Wegklicken.GELESEN);
        assertThat(eingeordnet(typ, "2026-12-01").dringend()).isFalse();
        assertThat(MeldungsEinordnung.istAufgabe(typ)).isFalse();
        assertThat(MeldungsEinordnung.kennt(typ)).isTrue();
    }

    @Test
    @DisplayName("Ein unbekannter Typ stört nicht: Neuigkeit ohne Eile")
    void unbekannterTyp() {
        assertThat(eingeordnet("GANZ_NEU", "").art()).isEqualTo(Meldungsart.NEUIGKEIT);
        assertThat(eingeordnet("GANZ_NEU", null).wegklicken()).isEqualTo(Wegklicken.GELESEN);
        assertThat(MeldungsEinordnung.kennt("GANZ_NEU")).isFalse();
        assertThat(eingeordnet(null, null).art()).isEqualTo(Meldungsart.NEUIGKEIT);
    }

    @ParameterizedTest
    @CsvSource({ "SICHERUNG,2027-01-01T00:00,true", "UPDATE,,true", "AUSGANG_UEBERFAELLIG,2026-12-14,true",
            "EINGANG_FAELLIG,2026-12-14,true", "EINGANG_FAELLIG,2026-12-15,true", "EINGANG_FAELLIG,2026-12-16,false",
            "EINGANG_FAELLIG,,false", "REKLAMATION,2026-01-01,false", "GANZ_NEU,2026-01-01,false" })
    @DisplayName("Dringend: Sicherung, Update, überfällige Kundenrechnung immer; Eingangsrechnung ab dem Zahlungsziel")
    void dringend(String typ, String zeitpunkt, boolean erwartet) {
        assertThat(eingeordnet(typ, zeitpunkt).dringend()).isEqualTo(erwartet);
    }

    @Test
    void uebrigeFelderBleiben() {
        BenachrichtigungEintragDto e = eingeordnet("TERMIN", "2026-12-16");
        assertThat(new BenachrichtigungEintragDto(e.id(), e.type(), e.title(), e.subtitle(), e.timestamp(), e.link()))
                .isEqualTo(new BenachrichtigungEintragDto("TERMIN:1", "TERMIN", "Titel", "Text", "2026-12-16", "/link"));
    }
}
