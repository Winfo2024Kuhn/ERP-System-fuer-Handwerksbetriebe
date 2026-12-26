package org.example.kalkulationsprogramm.service.benachrichtigung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag.RueckzugErgebnis;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag.Status;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag.Typ;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungEintragDto;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.repository.UrlaubsantragRepository;
import org.example.kalkulationsprogramm.service.AngemeldetesProfil;
import org.example.kalkulationsprogramm.service.abwesenheit.AbwesenheitVorschlag;
import org.example.kalkulationsprogramm.service.abwesenheit.EigeneAbwesenheitGespeichert;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

/** Glocke „Meine Anträge“: Vorschlag zur Abwesenheit und Entscheidungen; heute ist der 01.12.2026. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MeinUrlaubBenachrichtigungenTest {

    private static final Authentication MAX = UsernamePasswordAuthenticationToken.authenticated("max", null, List.of());
    private static final LocalDate VON = LocalDate.of(2026, 12, 23);
    private static final LocalDate BIS = LocalDate.of(2027, 1, 10);
    private static final LocalDateTime GESTERN = LocalDateTime.of(2026, 11, 30, 9, 0);

    @Mock AngemeldetesProfil angemeldet;
    @Mock FrontendUserProfileRepository profile;
    @Mock UrlaubsantragRepository antraege;
    @Mock AbwesenheitVorschlag vorschlag;
    @Mock BenachrichtigungErledigtService erledigt;

    private MeinUrlaubBenachrichtigungen glocke;
    private final FrontendUserProfile max = new FrontendUserProfile();

    @BeforeEach
    void aufbauen() {
        Mitarbeiter ich = new Mitarbeiter();
        ich.setId(4L);
        max.setId(7L);
        max.setMitarbeiter(ich);
        given(angemeldet.finde(MAX)).willReturn(Optional.of(max));
        given(profile.findById(7L)).willReturn(Optional.of(max));
        glocke = new MeinUrlaubBenachrichtigungen(angemeldet, profile, antraege, vorschlag, erledigt,
                Clock.fixed(Instant.parse("2026-12-01T09:00:00Z"), ZoneOffset.UTC));
    }

    private static Urlaubsantrag antrag(Long id, Typ typ, Status status, LocalDateTime entschiedenAm) {
        Urlaubsantrag a = new Urlaubsantrag();
        a.setId(id);
        a.setTyp(typ);
        a.setStatus(status);
        a.setVonDatum(VON);
        a.setBisDatum(BIS);
        a.setEntschiedenAm(entschiedenAm);
        return a;
    }

    private void gefunden(Urlaubsantrag... liste) {
        given(antraege.findFuerGlocke(eq(4L), eq(LocalDate.of(2026, 12, 1)), eq(LocalDateTime.of(2026, 11, 1, 0, 0)), any()))
                .willReturn(List.of(liste));
    }

    private List<BenachrichtigungEintragDto> eintraege() {
        return anzeigen(glocke.meinUrlaub(MAX));
    }

    private static <T> List<BenachrichtigungEintragDto> anzeigen(BenachrichtigungService.Quelle<T> quelle) {
        assertThat(quelle.typ()).isEqualTo("MEIN_URLAUB");
        assertThat(quelle.label()).isEqualTo("Meine Anträge");
        assertThat(quelle.icon()).isEqualTo("Plane");
        assertThat(quelle.link().apply(quelle.eintraege())).isEqualTo("/urlaubsantraege?ansicht=meine");
        List<BenachrichtigungEintragDto> dtos = quelle.eintraege().stream().map(quelle.anzeige()).toList();
        assertThat(dtos).extracting(BenachrichtigungEintragDto::id)
                .isEqualTo(quelle.eintraege().stream().map(quelle.schluessel()).toList());
        return dtos;
    }

    @Test
    @DisplayName("Vorschlag statt Entscheidung, mit Link auf die vorbelegte Abwesenheit")
    void vorschlagZeigen() {
        gefunden(antrag(12L, Typ.URLAUB, Status.GENEHMIGT, GESTERN));
        given(vorschlag.antragIds(eq(max), any())).willReturn(Set.of(12L));

        assertThat(eintraege()).containsExactly(new BenachrichtigungEintragDto("ABWESENHEIT_VORSCHLAG:12", "ABWESENHEIT_VORSCHLAG",
                "Dein Urlaub ist genehmigt", "23.12.2026 bis 10.01.2027. Abwesenheit einstellen?", "2026-11-30T09:00",
                "/email-einstellungen?reiter=abwesenheit&von=2026-12-23&bis=2027-01-10"));
    }

    @Test
    @DisplayName("Entscheidungen: genehmigt, abgelehnt und vom Büro storniert")
    void entscheidungen() {
        gefunden(antrag(1L, Typ.FORTBILDUNG, Status.GENEHMIGT, GESTERN), antrag(2L, Typ.URLAUB, Status.ABGELEHNT, GESTERN),
                antrag(3L, Typ.ZEITAUSGLEICH, Status.STORNIERT, GESTERN));

        assertThat(eintraege()).extracting(BenachrichtigungEintragDto::id, BenachrichtigungEintragDto::title)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("MEIN_URLAUB_ENTSCHEIDUNG:1:GENEHMIGT", "Deine Fortbildung ist genehmigt"),
                        org.assertj.core.groups.Tuple.tuple("MEIN_URLAUB_ENTSCHEIDUNG:2:ABGELEHNT", "Dein Urlaub wurde abgelehnt"),
                        org.assertj.core.groups.Tuple.tuple("MEIN_URLAUB_ENTSCHEIDUNG:3:STORNIERT", "Dein Zeitausgleich wurde vom Büro storniert"));
        assertThat(eintraege()).allSatisfy(e -> {
            assertThat(e.type()).isEqualTo("MEIN_URLAUB_ENTSCHEIDUNG");
            assertThat(e.subtitle()).isEqualTo("23.12.2026 bis 10.01.2027");
            assertThat(e.link()).isEqualTo("/urlaubsantraege?ansicht=meine");
        });
    }

    @Test
    @DisplayName("Genehmigter Urlaub ohne Entscheidungsdatum (Geschäftsführer) oder vor über 30 Tagen: keine Entscheidung")
    void alteEntscheidungen() {
        gefunden(antrag(1L, Typ.URLAUB, Status.GENEHMIGT, null),
                antrag(2L, Typ.URLAUB, Status.GENEHMIGT, LocalDateTime.of(2026, 10, 31, 12, 0)));

        assertThat(eintraege()).isEmpty();
    }

    @Test
    @DisplayName("Vorschlag weggeklickt: Danach kommt nicht noch die Entscheidung, ein Storno schon")
    void weggeklickterVorschlag() {
        given(erledigt.erledigteSchluessel(7L)).willReturn(Set.of("ABWESENHEIT_VORSCHLAG:1", "ABWESENHEIT_VORSCHLAG:2"));
        gefunden(antrag(1L, Typ.URLAUB, Status.GENEHMIGT, GESTERN), antrag(2L, Typ.URLAUB, Status.STORNIERT, GESTERN));

        assertThat(eintraege()).extracting(BenachrichtigungEintragDto::id).containsExactly("MEIN_URLAUB_ENTSCHEIDUNG:2:STORNIERT");
    }

    private static Urlaubsantrag rueckzug(Long id, Status status, RueckzugErgebnis ergebnis, LocalDateTime am) {
        Urlaubsantrag a = antrag(id, Typ.URLAUB, status, am);
        a.setRueckzugErgebnis(ergebnis);
        return a;
    }

    @Test
    @DisplayName("Zurückziehen genehmigt: eigener Text statt „vom Büro storniert“; mit eingeschalteter Notiz Hinweis und Link dorthin")
    void rueckzugGenehmigt() {
        gefunden(rueckzug(1L, Status.STORNIERT, RueckzugErgebnis.GENEHMIGT, GESTERN),
                rueckzug(2L, Status.STORNIERT, RueckzugErgebnis.GENEHMIGT, GESTERN));
        given(vorschlag.mitEingeschalteterNotiz(eq(max), any())).willReturn(Set.of(2L));

        assertThat(eintraege()).containsExactly(
                new BenachrichtigungEintragDto("MEIN_URLAUB_ENTSCHEIDUNG:1:ZURUECKGEZOGEN", "MEIN_URLAUB_ENTSCHEIDUNG",
                        "Dein Urlaub wurde zurückgezogen", "23.12.2026 bis 10.01.2027", "2026-11-30T09:00", "/urlaubsantraege?ansicht=meine"),
                new BenachrichtigungEintragDto("MEIN_URLAUB_ENTSCHEIDUNG:2:ZURUECKGEZOGEN", "MEIN_URLAUB_ENTSCHEIDUNG",
                        "Dein Urlaub wurde zurückgezogen", "Deine Abwesenheitsnotiz ist noch eingeschaltet. Bitte prüfen.",
                        "2026-11-30T09:00", "/email-einstellungen?reiter=abwesenheit"));
    }

    @Test
    @DisplayName("Zurückziehen abgelehnt: 30 Tage, vor dem Vorschlag; weggeklickt kommt der Vorschlag, nie wieder „ist genehmigt“")
    void rueckzugAbgelehnt() {
        gefunden(rueckzug(1L, Status.GENEHMIGT, RueckzugErgebnis.ABGELEHNT, GESTERN));
        given(vorschlag.antragIds(eq(max), any())).willReturn(Set.of(1L));
        String schluessel = "MEIN_URLAUB_ENTSCHEIDUNG:1:RUECKZUG_ABGELEHNT:2026-11-30T09:00";
        assertThat(eintraege()).containsExactly(new BenachrichtigungEintragDto(schluessel, "MEIN_URLAUB_ENTSCHEIDUNG",
                "Zurückziehen abgelehnt, dein Urlaub bleibt bestehen", "23.12.2026 bis 10.01.2027", "2026-11-30T09:00",
                "/urlaubsantraege?ansicht=meine"));

        given(erledigt.erledigteSchluessel(7L)).willReturn(Set.of(schluessel));
        assertThat(eintraege()).extracting(BenachrichtigungEintragDto::type).containsExactly("ABWESENHEIT_VORSCHLAG");
        given(vorschlag.antragIds(eq(max), any())).willReturn(Set.of());
        assertThat(eintraege()).extracting(BenachrichtigungEintragDto::id).as("schon weggeklickt, die Glocke filtert ihn").containsExactly(schluessel);

        gefunden(rueckzug(1L, Status.GENEHMIGT, RueckzugErgebnis.ABGELEHNT, LocalDateTime.of(2026, 10, 31, 12, 0)));
        assertThat(eintraege()).isEmpty();
    }

    @Test
    @DisplayName("Solange das Zurückziehen beantragt ist, taucht „ist genehmigt“ nicht neu auf")
    void rueckzugLaeuft() {
        Urlaubsantrag a = antrag(1L, Typ.URLAUB, Status.GENEHMIGT, GESTERN);
        a.setRueckzugBeantragtAm(GESTERN);
        gefunden(a);
        assertThat(eintraege()).isEmpty();
    }

    @Test
    void ohneMitarbeiterOderProfilNichts() {
        max.setMitarbeiter(null);
        assertThat(glocke.meinUrlaub(MAX)).isNull();
        given(angemeldet.finde(MAX)).willReturn(Optional.empty());
        assertThat(glocke.meinUrlaub(MAX)).isNull();
        verifyNoInteractions(antraege, vorschlag);
    }

    @Test
    @DisplayName("Eigene Abwesenheit gespeichert: Die Entscheidung dazu ist erledigt, nichts Neues taucht auf")
    void nachDemSpeichern() {
        given(antraege.findOverlapping(4L, VON, BIS)).willReturn(List.of(antrag(1L, Typ.URLAUB, Status.GENEHMIGT, GESTERN),
                antrag(2L, Typ.FORTBILDUNG, Status.GENEHMIGT, GESTERN), antrag(3L, Typ.URLAUB, Status.OFFEN, null)));

        glocke.abwesenheitGespeichert(new EigeneAbwesenheitGespeichert(7L, VON, BIS));

        verify(erledigt).merken(7L, List.of("MEIN_URLAUB_ENTSCHEIDUNG:1:GENEHMIGT"));
    }

    @Test
    void nachDemSpeichernOhneMitarbeiter() {
        max.setMitarbeiter(null);
        glocke.abwesenheitGespeichert(new EigeneAbwesenheitGespeichert(7L, VON, BIS));
        verify(erledigt, never()).merken(anyLong(), any());
    }
}
