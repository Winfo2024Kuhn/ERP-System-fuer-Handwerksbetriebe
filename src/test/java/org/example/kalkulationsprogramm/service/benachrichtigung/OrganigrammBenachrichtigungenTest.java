package org.example.kalkulationsprogramm.service.benachrichtigung;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungEintragDto;
import org.example.kalkulationsprogramm.service.austritt.AustrittAusfuehrung;
import org.example.kalkulationsprogramm.service.austritt.AustrittTageslauf;
import org.example.kalkulationsprogramm.service.organigramm.OrganigrammTestBasis;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

/** Glocke „Organigramm prüfen“. Dass nur Admins sie sehen, prüft {@link BenachrichtigungQuellenTest}. */
@Import({ OrganigrammBenachrichtigungen.class, AustrittTageslauf.class, AustrittAusfuehrung.class })
class OrganigrammBenachrichtigungenTest extends OrganigrammTestBasis {

    @Autowired private OrganigrammBenachrichtigungen glocke;
    @Autowired private AustrittTageslauf tageslauf;

    private List<BenachrichtigungEintragDto> eintraege() {
        return anzeige(glocke.organigramm());
    }

    private static <T> List<BenachrichtigungEintragDto> anzeige(BenachrichtigungService.Quelle<T> quelle) {
        assertThat(quelle.typ()).isEqualTo("ORGANIGRAMM");
        assertThat(quelle.label()).isEqualTo("Organigramm prüfen");
        return quelle.eintraege().stream().map(quelle.anzeige()).toList();
    }

    @Test
    @DisplayName("Ohne gespeichertes Organigramm meldet sich nichts, gleich nach dem Speichern auch nicht")
    void still() {
        assertThat(eintraege()).isEmpty();
        speichere(0, blatt());
        assertThat(eintraege()).isEmpty();
    }

    @Test
    @DisplayName("Neuer Mitarbeiter, neue und gelöschte Abteilung; nach dem Speichern ist alles weg")
    void neuUndEntfallen() {
        speichere(0, blatt());
        var vorDenAenderungen = bausteineGeladen();
        neuEingestelltUndNeueAbteilung();
        loescheWerkstatt();
        assertThat(eintraege()).extracting(BenachrichtigungEintragDto::title).containsExactlyInAnyOrder(
                "Neuer Mitarbeiter: Anna " + kennung, "Neue Abteilung: Montage " + kennung,
                "Abteilung im Organigramm gibt es nicht mehr: Werkstatt " + kennung);
        assertThat(eintraege()).allSatisfy(e -> {
            assertThat(e.id()).matches("[A-Z_]{1,40}+:[A-Za-z0-9_.-]{1,79}+");
            assertThat(e.link()).isEqualTo("/organigramm-editor");
        });
        speichere(1, blatt(), vorDenAenderungen);
        assertThat(eintraege()).as("der Editor hatte es noch nicht geladen").hasSize(3);
        speichere(2, blatt());
        assertThat(eintraege()).isEmpty();
    }

    @Test
    @DisplayName("Austrittsdatum läuft ab: Karte wird offen, die Glocke nennt die Rolle, nicht den Namen")
    void austritt() {
        speichere(0, blatt());
        tx.executeWithoutResult(s -> em.find(Mitarbeiter.class, max).setAustrittsdatum(HEUTE.minusDays(1)));
        tageslauf.taeglich();

        assertThat(organigramm.lade(false).inhalt().karten().getFirst().offen()).isTrue();
        assertThat(eintraege()).singleElement().satisfies(e -> {
            assertThat(e.title()).isEqualTo("Werkstattleiter " + kennung + " ist jetzt unbesetzt");
            assertThat(e.title() + e.subtitle()).doesNotContain("Mustermann");
            assertThat(e.timestamp()).startsWith(LocalDate.now().toString());
        });
    }

    @Test
    @DisplayName("Scheidet jemand nach einer Rückkehr erneut aus, ist das eine neue Meldung")
    void erneutAusgeschieden() throws InterruptedException {
        speichere(0, blatt());
        setzeAktiv(max, false);
        String erste = eintraege().getFirst().id();
        assertThat(eintraege().getFirst().id()).as("bleibt stabil, sonst käme Weggeklicktes wieder").isEqualTo(erste);
        setzeAktiv(max, true);
        assertThat(eintraege()).isEmpty();
        Thread.sleep(5);
        setzeAktiv(max, false);
        assertThat(eintraege().getFirst().id()).isNotEqualTo(erste);
    }

    @Test
    @DisplayName("Ohne Position heißt es „Eine Stelle ist jetzt unbesetzt“")
    void ohneRolle() {
        speichere(0, blatt());
        tx.executeWithoutResult(s -> {
            em.find(Mitarbeiter.class, max).setPosition(null);
            em.find(Mitarbeiter.class, max).setAktiv(false);
        });
        assertThat(eintraege()).extracting(BenachrichtigungEintragDto::title).containsExactly("Eine Stelle ist jetzt unbesetzt");
    }
}
