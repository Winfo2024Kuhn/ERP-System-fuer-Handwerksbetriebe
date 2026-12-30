package org.example.kalkulationsprogramm.service.organigramm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammBekannt.KEINE_ANGABE;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.example.kalkulationsprogramm.dto.Organigramm.IdName;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammBekannt;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammDto.Aenderungen;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Speichern bestätigt nur, was der Nutzer im Editor vor sich hatte. */
class OrganigrammGesehenTest extends OrganigrammTestBasis {

    private Aenderungen aenderungen() {
        return organigramm.lade(true).aenderungen();
    }

    private void annaUndMontageSindNeu(Aenderungen a) {
        assertThat(a.neueMitarbeiter()).extracting(IdName::name).containsExactly("Anna " + kennung);
        assertThat(a.neueAbteilungen()).extracting(IdName::name).containsExactly("Montage " + kennung);
    }

    @Test
    @DisplayName("Nach dem Laden des Editors dazugekommen: bleibt gemeldet, bis mit neu geladenen Bausteinen gespeichert wird")
    void neuNachDemLaden() {
        speichere(0, blatt());
        OrganigrammBekannt alt = bausteineGeladen();
        neuEingestelltUndNeueAbteilung();

        annaUndMontageSindNeu(speichere(1, blatt(), alt).aenderungen());
        annaUndMontageSindNeu(aenderungen());
        assertThat(speichere(2, blatt()).aenderungen()).isEqualTo(Aenderungen.KEINE);
    }

    @Test
    @DisplayName("Auch beim allerersten Speichern")
    void erstesSpeichern() {
        OrganigrammBekannt alt = bausteineGeladen();
        neuEingestelltUndNeueAbteilung();
        annaUndMontageSindNeu(speichere(0, blatt(), alt).aenderungen());
    }

    @Test
    @DisplayName("Nach dem Laden ausgeschieden oder gelöscht: bleibt gemeldet, bis es jemand gesehen hat")
    void wegNachDemLaden() {
        speichere(0, blatt());
        OrganigrammBekannt alt = bausteineGeladen();
        setzeAktiv(max, false);
        loescheWerkstatt();

        Aenderungen a = speichere(1, blatt(), alt).aenderungen();
        assertThat(a.ausgeschieden()).isEqualTo(1);
        assertThat(a.entfallen()).isEqualTo(1);
        assertThat(speichere(2, blatt()).aenderungen()).isEqualTo(Aenderungen.KEINE);
    }

    @Test
    @DisplayName("Ausgeschieden zwischen Laden und erstem Speichern")
    void wegVorDemErstenSpeichern() {
        OrganigrammBekannt alt = bausteineGeladen();
        setzeAktiv(max, false);
        assertThat(speichere(0, blatt(), alt).aenderungen().ausgeschieden()).isEqualTo(1);
    }

    @Test
    @DisplayName("Ohne bekannt bleibt gemerkt, was vorher gemerkt war")
    void ohneAngabe() {
        speichere(0, blatt());
        neuEingestelltUndNeueAbteilung();
        setzeAktiv(max, false);
        loescheWerkstatt();
        for (OrganigrammBekannt ohne : Arrays.asList(null, KEINE_ANGABE)) {
            Aenderungen a = speichere(organigramm.lade(true).version(), blatt(), ohne).aenderungen();
            annaUndMontageSindNeu(a);
            assertThat(a.ausgeschieden()).isEqualTo(1);
            assertThat(a.entfallen()).isEqualTo(1);
        }
    }

    @Test
    @DisplayName("Fehlt nur eine Liste, gilt nur die andere")
    void eineListe() {
        speichere(0, blatt());
        neuEingestelltUndNeueAbteilung();
        Aenderungen a = speichere(1, blatt(), new OrganigrammBekannt(bausteineGeladen().mitarbeiterIds(), null)).aenderungen();
        assertThat(a.neueMitarbeiter()).isEmpty();
        assertThat(a.neueAbteilungen()).hasSize(1);
    }

    @Test
    @DisplayName("Was auf dem Blatt steht, ist bekannt: Scheidet die Person danach aus, wird es gemeldet")
    void aufDemBlatt() {
        speichere(0, blatt(), new OrganigrammBekannt(List.of(), List.of()));
        assertThat(aenderungen().neueAbteilungen()).extracting(IdName::id).doesNotContain(werkstatt);
        assertThat(aenderungen().neueMitarbeiter()).extracting(IdName::id).contains(erika).doesNotContain(max);
        setzeAktiv(max, false);
        assertThat(aenderungen().ausgeschieden()).isEqualTo(1);
    }

    @Test
    @DisplayName("Unbekannte, leere und verschwundene IDs fallen still weg, zu viele ergeben 400")
    void unsinn() {
        speichere(0, blatt());
        List<Long> ids = Arrays.asList(null, -1L, Long.MAX_VALUE, max, max);
        assertThat(speichere(1, blatt(), new OrganigrammBekannt(ids, ids)).version()).isEqualTo(2);
        var zuViele = new OrganigrammBekannt(Collections.nCopies(5001, max), List.of());
        assertThatThrownBy(() -> speichere(2, blatt(), zuViele)).isInstanceOf(UngueltigeEingabeException.class);
        assertThatThrownBy(() -> speichere(2, blatt(), new OrganigrammBekannt(null, Collections.nCopies(5001, werkstatt))))
                .isInstanceOf(UngueltigeEingabeException.class);
        assertThat(organigramm.lade(true).version()).isEqualTo(2);
    }

    @Test
    @DisplayName("Wiederherstellen bestätigt ebenfalls nur das Gesehene")
    void wiederherstellen() {
        speichere(0, blatt());
        Long stand = staende.festhalten(null, "Max").id();
        OrganigrammBekannt alt = bausteineGeladen();
        neuEingestelltUndNeueAbteilung();
        setzeAktiv(max, false);

        for (OrganigrammBekannt nichtGesehen : Arrays.asList(alt, null)) {
            Aenderungen a = stelleWiederHer(stand, organigramm.lade(true).version(), nichtGesehen).aenderungen();
            annaUndMontageSindNeu(a);
            assertThat(a.ausgeschieden()).isEqualTo(1);
        }
        assertThat(stelleWiederHer(stand, 3, bausteineGeladen()).aenderungen()).isEqualTo(Aenderungen.KEINE);
    }
}
