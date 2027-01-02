package org.example.kalkulationsprogramm.service.benachrichtigung;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungEintragDto;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MeldungsReihenfolgeTest {

    private static final LocalDate HEUTE = LocalDate.of(2026, 12, 15);

    private static BenachrichtigungEintragDto e(String id, String zeitpunkt) {
        String typ = id.substring(0, id.indexOf(':'));
        return MeldungsEinordnung.einordnen(new BenachrichtigungEintragDto(id, typ, "", "", zeitpunkt, ""), HEUTE);
    }

    private static List<String> sortiert(BenachrichtigungEintragDto... eintraege) {
        List<BenachrichtigungEintragDto> liste = new ArrayList<>(List.of(eintraege));
        liste.sort(MeldungsReihenfolge.VERGLEICH);
        return liste.stream().map(BenachrichtigungEintragDto::id).toList();
    }

    @Test
    @DisplayName("Dringendes (ältestes zuerst), übrige Aufgaben (jüngste zuerst), Termine (nächster zuerst), Neuigkeiten (jüngste zuerst)")
    void bloecke() {
        assertThat(sortiert(
                e("EMAIL:1", "2026-12-14T08:00"), e("LIEFERSCHEIN:1", "2026-12-15T09:00"),
                e("TERMIN:2", "2026-12-16"), e("TERMIN:1", "2026-12-15"),
                e("REKLAMATION:1", "2026-12-01T10:00"), e("URLAUBSANTRAG:1", "2026-12-23"),
                e("EINGANG_FAELLIG:1", "2026-12-15"), e("AUSGANG_UEBERFAELLIG:1", "2026-10-01"),
                e("EINGANG_FAELLIG:2", "2026-12-17")))
                .containsExactly("AUSGANG_UEBERFAELLIG:1", "EINGANG_FAELLIG:1",
                        "URLAUBSANTRAG:1", "EINGANG_FAELLIG:2", "REKLAMATION:1",
                        "TERMIN:1", "TERMIN:2",
                        "LIEFERSCHEIN:1", "EMAIL:1");
    }

    @Test
    @DisplayName("Leere Zeitpunkte stehen am Ende ihres Blocks")
    void leereZeitpunkteAmBlockende() {
        assertThat(sortiert(
                e("EMAIL:1", ""), e("EMAIL:2", "2026-12-01T08:00"), e("TERMIN:1", null), e("TERMIN:2", "2026-12-16"),
                e("ORGANIGRAMM:1", ""), e("REKLAMATION:1", "2026-12-01"), e("UPDATE:1", ""), e("SICHERUNG:1", "2026-12-15T02:00")))
                .containsExactly("SICHERUNG:1", "UPDATE:1", "REKLAMATION:1", "ORGANIGRAMM:1",
                        "TERMIN:2", "TERMIN:1", "EMAIL:2", "EMAIL:1");
    }

    @Test
    @DisplayName("Termine eines Tages behalten die Reihenfolge der Quelle (nach Uhrzeit)")
    void termineEinesTagesBleibenNachUhrzeit() {
        assertThat(sortiert(e("TERMIN:9", "2026-12-15"), e("TERMIN:3", "2026-12-15"), e("TERMIN:5", "2026-12-15")))
                .containsExactly("TERMIN:9", "TERMIN:3", "TERMIN:5");
    }
}
