package org.example.kalkulationsprogramm.service.organigramm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.example.kalkulationsprogramm.service.organigramm.OrganigrammTestdaten.*;

import java.util.List;

import org.example.kalkulationsprogramm.dto.Organigramm.IdName;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammBekannt;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammInhalt;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammKarte;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammKarte.Art;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammKarteAnzeige;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class OrganigrammAufloesungTest {

    private static final OrganigrammStammdaten LEER = new OrganigrammStammdaten(List.of(), List.of(), List.of());

    private static OrganigrammKarteAnzeige loese(OrganigrammKarte karte, OrganigrammStammdaten heute) {
        OrganigrammInhalt blatt = blatt(karte);
        OrganigrammMerker merker = OrganigrammMerker.aus(blatt, betrieb(), leer(), leer(), null);
        return OrganigrammAufloesung.loese(blatt, heute, merker).karten().getFirst();
    }

    @Test
    @DisplayName("Aktiv: Name, Position und Abteilung kommen aus den Stammdaten")
    void aktiv() {
        OrganigrammKarteAnzeige k = loese(mitarbeiter("k-1", MAX), betrieb());
        assertThat(k.stammName()).isEqualTo("Max Mustermann");
        assertThat(k.stammRolle()).isEqualTo("Werkstattleiter");
        assertThat(k.stammAbteilung()).isEqualTo("Werkstatt");
        assertThat(k.offen()).isFalse();
        assertThat(k.stammFehlt()).isFalse();
    }

    @Test
    @DisplayName("Ausgeschieden: „Position offen“ auch bei eigenem Titel, die Rolle bleibt; wieder aktiv steht der Name wieder da")
    void ausgeschiedenUndZurueck() {
        OrganigrammKarte karte = karte("k-1", Art.MITARBEITER, MAX, null, null, "Der Max", null);
        OrganigrammKarteAnzeige weg = loese(karte, betrieb(max(false), erika()));
        assertThat(weg.offen()).isTrue();
        assertThat(weg.stammName()).isNull();
        assertThat(weg.anzeigeName()).isEqualTo("Position offen");
        assertThat(weg.anzeigeRolle()).isEqualTo("Werkstattleiter");
        assertThat(weg.toString()).doesNotContain("Mustermann");

        OrganigrammKarteAnzeige zurueck = loese(karte, betrieb());
        assertThat(zurueck.offen()).isFalse();
        assertThat(zurueck.anzeigeName()).isEqualTo("Der Max");
    }

    @Test
    @DisplayName("Mitarbeiter gelöscht: Karte offen, die zuletzt bekannte Rolle bleibt")
    void geloescht() {
        OrganigrammKarteAnzeige k = loese(mitarbeiter("k-1", MAX), LEER);
        assertThat(k.offen()).isTrue();
        assertThat(k.stammFehlt()).isFalse();
        assertThat(k.anzeigeRolle()).isEqualTo("Werkstattleiter");
    }

    @Test
    @DisplayName("Vorrang der Rolle: freier Text vor Position der Karte vor Position des Mitarbeiters")
    void rollenVorrang() {
        assertThat(loese(karte("k-1", Art.MITARBEITER, MAX, null, BAULEITER, null, null), betrieb()).anzeigeRolle())
                .isEqualTo("Bauleiter");
        assertThat(loese(karte("k-1", Art.MITARBEITER, MAX, null, BAULEITER, null, "Chef vom Dienst"), betrieb())
                .anzeigeRolle()).isEqualTo("Chef vom Dienst");
        assertThat(loese(mitarbeiter("k-1", ERIKA), betrieb()).anzeigeRolle()).isNull();
    }

    @Test
    @DisplayName("Umbenannte Abteilungen und Positionen ziehen nach, gelöschte behalten ihren letzten Namen")
    void umbenanntUndGeloescht() {
        OrganigrammStammdaten umbenannt = new OrganigrammStammdaten(List.of(), List.of(new IdName(WERKSTATT, "Fertigung")),
                List.of(new IdName(BAULEITER, "Bauleitung")));
        OrganigrammKarteAnzeige abteilung = loese(abteilung("k-1", WERKSTATT), umbenannt);
        assertThat(abteilung.stammName()).isEqualTo("Fertigung");
        assertThat(abteilung.stammFehlt()).isFalse();
        OrganigrammKarteAnzeige weg = loese(abteilung("k-1", WERKSTATT), LEER);
        assertThat(weg.stammName()).isEqualTo("Werkstatt");
        assertThat(weg.stammFehlt()).isTrue();
        assertThat(weg.offen()).isFalse();

        OrganigrammKarte stelle = karte("k-1", Art.POSITION, null, null, BAULEITER, null, null);
        assertThat(loese(stelle, umbenannt).stammRolle()).isEqualTo("Bauleitung");
        assertThat(loese(stelle, LEER).stammRolle()).isEqualTo("Bauleiter");
        assertThat(loese(stelle, LEER).stammFehlt()).isTrue();
        assertThat(loese(stelle, LEER).offen()).isTrue();
    }

    @Test
    void freieKarteZeigtNurIhrenText() {
        OrganigrammKarteAnzeige k = loese(frei("k-1", "Steuerberater"), betrieb());
        assertThat(k.anzeigeName()).isEqualTo("Steuerberater");
        assertThat(k.stammName()).isNull();
        assertThat(k.offen()).isFalse();
    }

    @Test
    @DisplayName("Der Merker behält den Namen einer gelöschten Abteilung auch nach dem nächsten Speichern")
    void merkerBehaeltNamen() {
        OrganigrammInhalt blatt = blatt(abteilung("k-1", WERKSTATT));
        OrganigrammMerker erst = OrganigrammMerker.aus(blatt, betrieb(), leer(), leer(), null);
        OrganigrammMerker danach = OrganigrammMerker.aus(blatt, LEER, erst, erst,
                new OrganigrammBekannt(List.of(), List.of()));
        assertThat(OrganigrammAufloesung.loese(blatt, LEER, danach).karten().getFirst().stammName()).isEqualTo("Werkstatt");
        assertThat(danach.abteilungen()).isEmpty();
        assertThat(danach.toString()).doesNotContain("Mustermann");
    }

    @Test
    @DisplayName("Unbekannte Personen, Abteilungen und Positionen nur, wenn sie schon gespeichert waren")
    void verweise() {
        OrganigrammInhalt fremd = blatt(mitarbeiter("k-1", 99), abteilung("k-2", 98),
                karte("k-3", Art.POSITION, null, null, 97L, null, null));
        for (OrganigrammKarte k : fremd.karten()) {
            assertThatThrownBy(() -> betrieb().pruefeVerweise(blatt(k), null))
                    .isInstanceOf(UngueltigeEingabeException.class).hasMessageContaining("gibt es nicht");
        }
        assertThatCode(() -> betrieb().pruefeVerweise(fremd, fremd)).doesNotThrowAnyException();
        assertThatCode(() -> betrieb(max(false)).pruefeVerweise(blatt(mitarbeiter("k-1", MAX)), null))
                .doesNotThrowAnyException();
    }
}
