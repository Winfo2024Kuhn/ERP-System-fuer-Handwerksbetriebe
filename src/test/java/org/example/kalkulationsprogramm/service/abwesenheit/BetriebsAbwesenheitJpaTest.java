package org.example.kalkulationsprogramm.service.abwesenheit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.example.kalkulationsprogramm.service.abwesenheit.AbwesenheitTestdaten.BIS;
import static org.example.kalkulationsprogramm.service.abwesenheit.AbwesenheitTestdaten.HEUTE;
import static org.example.kalkulationsprogramm.service.abwesenheit.AbwesenheitTestdaten.VON;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.EmailAbsender;
import org.example.kalkulationsprogramm.domain.EmailSignature;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.OutOfOfficeSchedule;
import org.example.kalkulationsprogramm.dto.Postfach.PostfachRefDto;
import org.example.kalkulationsprogramm.dto.abwesenheit.BetriebSpeichern;
import org.example.kalkulationsprogramm.dto.abwesenheit.BetriebsAbwesenheitDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.service.AngemeldetesProfil;
import org.example.kalkulationsprogramm.service.EmailSignatureService;
import org.example.kalkulationsprogramm.service.PostfachSichtbarkeit;
import org.example.kalkulationsprogramm.service.PostfachSichtbarkeitService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.server.ResponseStatusException;

/** Abwesenheit des Betriebs und die Auswahl der passenden Notiz mit echter Datenbank (H2); heute ist der 01.12.2026. */
@DataJpaTest(showSql = false)
@Import({ BetriebsAbwesenheitService.class, BetriebsPostfaecher.class, AbwesenheitSpeicherung.class, AbwesenheitSignatur.class,
        AbwesenheitAuswahl.class, AngemeldetesProfil.class, EmailSignatureService.class, FesteUhr.class })
public class BetriebsAbwesenheitJpaTest {

    private static final Authentication ADMIN = anmeldung("chef", "ROLE_ADMIN");
    private static final Authentication MAX = anmeldung("max", "ROLE_USER");

    @Autowired TestEntityManager em;
    @Autowired BetriebsAbwesenheitService service;
    @Autowired AbwesenheitAuswahl auswahl;
    @MockitoBean PostfachSichtbarkeitService sichtbarkeit;

    private EmailAbsender info;
    private EmailAbsender buero;
    private EmailAbsender maxPostfach;
    private FrontendUserProfile max;

    private static Authentication anmeldung(String name, String rolle) {
        return UsernamePasswordAuthenticationToken.authenticated(name, null, AuthorityUtils.createAuthorityList(rolle));
    }

    @BeforeEach
    void postfaecherAnlegen() {
        info = postfach("info@mustermann.example");
        buero = postfach("buero@mustermann.example");
        maxPostfach = postfach("max@mustermann.example");
        max = new FrontendUserProfile();
        max.setDisplayName("Max Mustermann");
        max.setUsername("max");
        max.setEmailAbsender(maxPostfach);
        em.persistAndFlush(max);
        // Max sieht info@ und sein eigenes, buero@ nicht.
        given(sichtbarkeit.fuer(any())).willReturn(new PostfachSichtbarkeit(false, Set.of(info.getId(), maxPostfach.getId())));
    }

    private EmailAbsender postfach(String adresse) {
        return em.persistAndFlush(AbwesenheitTestdaten.postfach(adresse));
    }

    private OutOfOfficeSchedule notiz(LocalDate von, EmailAbsender... postfaecher) {
        OutOfOfficeSchedule n = AbwesenheitTestdaten.notiz(von, BIS, true);
        n.getPostfaecher().addAll(List.of(postfaecher));
        return em.persistAndFlush(n);
    }

    private OutOfOfficeSchedule fuerAlle(LocalDate von) {
        OutOfOfficeSchedule n = AbwesenheitTestdaten.notiz(von, BIS, true);
        n.setAllePostfaecher(true);
        return em.persistAndFlush(n);
    }

    private OutOfOfficeSchedule persoenlich(LocalDate von) {
        OutOfOfficeSchedule n = AbwesenheitTestdaten.notiz(von, BIS, true);
        n.setBenutzer(max);
        return em.persistAndFlush(n);
    }

    private static BetriebSpeichern eingabe(Long id, String titel, boolean alle, Long... postfachIds) {
        return new BetriebSpeichern(id, VON, BIS, true, null, "<p>Wir haben zu.</p>", true, titel, alle, List.of(postfachIds));
    }

    private static void abgelehnt(org.assertj.core.api.ThrowableAssert.ThrowingCallable aufruf, int status, String meldung) {
        assertThatThrownBy(aufruf).isInstanceOfSatisfying(ResponseStatusException.class, e -> {
            assertThat(e.getStatusCode().value()).isEqualTo(status);
            assertThat(e.getReason()).isEqualTo(meldung);
        });
    }

    private static final String NICHT_DA = "Diese Abwesenheit gibt es nicht mehr.";

    @Test
    @DisplayName("Liste: Admin sieht alles außer persönlichen; Max nur Notizen, deren Postfächer er alle nutzen darf")
    void liste() {
        Long nurInfo = notiz(VON.plusDays(1), info).getId();
        Long gemischt = notiz(VON.plusDays(2), info, maxPostfach).getId();
        Long mitBuero = notiz(VON.plusDays(3), info, buero).getId();
        Long alle = fuerAlle(VON.plusDays(4)).getId();
        Long altOhne = notiz(VON).getId();
        persoenlich(VON);

        assertThat(service.liste(0, 25, ADMIN).eintraege()).extracting(BetriebsAbwesenheitDto::id)
                .containsExactly(alle, mitBuero, gemischt, nurInfo, altOhne);
        var seiteMax = service.liste(0, 1, MAX);
        assertThat(seiteMax.gesamt()).isEqualTo(2);
        assertThat(seiteMax.eintraege()).extracting(BetriebsAbwesenheitDto::id).containsExactly(gemischt);
        assertThat(service.liste(1, 1, MAX).eintraege()).extracting(BetriebsAbwesenheitDto::id).containsExactly(nurInfo);

        given(sichtbarkeit.fuer(any())).willReturn(new PostfachSichtbarkeit(false, Set.of()));
        max.setEmailAbsender(null);
        em.flush();
        assertThat(service.liste(0, 25, MAX).eintraege()).isEmpty();
    }

    @Test
    @DisplayName("Vorgaben: nur antwortende Postfächer ohne Besitzer, „alle“ nur für Admins, Signatur für automatische E-Mails")
    void vorgaben() {
        // PostgreSQL bringt aus dem Basis-Schema schon einen Platzhalter mit.
        em.getEntityManager().createQuery("UPDATE EmailSignature s SET s.isSystemDefault = false").executeUpdate();
        EmailSignature signatur = new EmailSignature();
        signatur.setName("Automatische E-Mails");
        signatur.setHtml("<p>Mustermann GmbH</p>");
        signatur.setSystemDefault(true);
        em.persist(signatur);
        buero.setLaeuftAus(true);
        EmailAbsender zentrale = postfach("zentrale@mustermann.example");

        var admin = service.vorgaben(ADMIN);
        assertThat(admin.allePostfaecherErlaubt()).isTrue();
        assertThat(admin.postfaecher()).extracting(PostfachRefDto::id).containsExactly(info.getId(), zentrale.getId());
        assertThat(admin.signaturHtml()).contains("Mustermann GmbH");
        assertThat(admin.vorschlag().nachricht()).contains("Unser Betrieb ist vom {{start}} bis {{ende}} geschlossen.");

        var benutzer = service.vorgaben(MAX);
        assertThat(benutzer.allePostfaecherErlaubt()).isFalse();
        assertThat(benutzer.postfaecher()).extracting(PostfachRefDto::id).containsExactly(info.getId());
    }

    @Test
    @DisplayName("Speichern: Titel-Vorgabe je Art, „alle“ ohne Postfach-Zeilen")
    void speichern() {
        BetriebsAbwesenheitDto alle = service.speichern(eingabe(null, " ", true, info.getId()), ADMIN);
        assertThat(alle.titel()).isEqualTo("Firmenurlaub");
        assertThat(alle.allePostfaecher()).isTrue();
        assertThat(alle.postfaecher()).isEmpty();

        BetriebsAbwesenheitDto einzeln = service.speichern(eingabe(null, null, false, info.getId(), info.getId()), MAX);
        assertThat(einzeln.titel()).isEqualTo("Abwesenheit");
        assertThat(einzeln.postfaecher()).extracting(PostfachRefDto::id).containsExactly(info.getId());

        BetriebsAbwesenheitDto umgestellt = service.speichern(eingabe(einzeln.id(), "Betriebsferien", true), ADMIN);
        assertThat(umgestellt.titel()).isEqualTo("Betriebsferien");
        assertThat(umgestellt.postfaecher()).isEmpty();
    }

    @Test
    @DisplayName("Speichern: ohne Recht 403, ohne oder mit falschem Postfach 400")
    void speichernAbgelehnt() {
        abgelehnt(() -> service.speichern(eingabe(null, null, true), MAX), 403,
                "Firmenurlaub für alle Postfächer stellt ein Admin ein.");
        abgelehnt(() -> service.speichern(eingabe(null, null, false, info.getId(), buero.getId()), MAX), 403,
                "Dieses Postfach darfst du nicht auswählen.");
        for (BetriebSpeichern ohne : List.of(eingabe(null, null, false),
                new BetriebSpeichern(null, VON, BIS, true, null, "Text", true, null, false, null))) {
            assertThatThrownBy(() -> service.speichern(ohne, ADMIN)).isInstanceOf(UngueltigeEingabeException.class)
                    .hasMessage("Bitte wähl mindestens ein Postfach aus.");
        }
        buero.setAktiv(false);
        for (Long falsch : List.of(999_999L, buero.getId())) {
            assertThatThrownBy(() -> service.speichern(eingabe(null, null, false, falsch), ADMIN))
                    .isInstanceOf(UngueltigeEingabeException.class).hasMessage(
                            "Ein gewähltes Postfach gibt es nicht mehr oder es verschickt keine automatischen Antworten. Bitte wähl neu aus.");
        }
        assertThatThrownBy(() -> service.speichern(eingabe(null, null, false, maxPostfach.getId()), ADMIN))
                .isInstanceOf(UngueltigeEingabeException.class).hasMessageContaining("max@mustermann.example");
        assertThatThrownBy(() -> service.speichern(null, ADMIN)).isInstanceOf(UngueltigeEingabeException.class);
    }

    @Test
    @DisplayName("Altbestand: Postfächer, die schon dranhängen, dürfen bleiben – mit Besitzer oder ausgeschaltet")
    void vorhandenePostfaecherBleiben() {
        Long id = notiz(VON, info, maxPostfach, buero).getId();
        buero.setAktiv(false);

        assertThat(service.speichern(eingabe(id, "Urlaub", false, info.getId(), maxPostfach.getId(), buero.getId()), ADMIN)
                .postfaecher()).hasSize(3);

        Long gemischt = notiz(VON, info, maxPostfach).getId();
        assertThat(service.speichern(eingabe(gemischt, "Urlaub", false, info.getId(), maxPostfach.getId()), MAX)
                .postfaecher()).hasSize(2);
    }

    @Test
    @DisplayName("Altbestand ohne Postfach: Admin darf ihn ohne Auswahl speichern und umschalten; sonst bleibt ein Postfach Pflicht")
    void altbestandOhnePostfach() {
        Long alt = notiz(VON).getId();
        for (boolean aktiv : List.of(false, true)) {
            for (List<Long> ohne : Arrays.asList(List.<Long>of(), null)) {
                BetriebsAbwesenheitDto gespeichert = service.speichern(ohnePostfach(alt, aktiv, ohne), ADMIN);
                assertThat(gespeichert.aktiv()).isEqualTo(aktiv);
                assertThat(gespeichert.allePostfaecher()).isFalse();
                assertThat(gespeichert.postfaecher()).isEmpty();
            }
        }
        abgelehnt(() -> service.speichern(ohnePostfach(alt, false, List.of()), MAX), 404, NICHT_DA);

        Long mitPostfach = notiz(VON, info).getId();
        Long alle = fuerAlle(VON).getId();
        for (Long id : Arrays.asList(null, mitPostfach, alle)) {
            assertThatThrownBy(() -> service.speichern(ohnePostfach(id, false, List.of()), ADMIN))
                    .isInstanceOf(UngueltigeEingabeException.class).hasMessage("Bitte wähl mindestens ein Postfach aus.");
        }
    }

    private static BetriebSpeichern ohnePostfach(Long id, boolean aktiv, List<Long> postfachIds) {
        return new BetriebSpeichern(id, VON, BIS, aktiv, null, "<p>Wir haben zu.</p>", true, "Urlaub", false, postfachIds);
    }

    @Test
    @DisplayName("Fremde, unsichtbare und persönliche Notizen: 404 beim Ändern und Löschen")
    void fremdeNotizen() {
        Long mitBuero = notiz(VON, info, buero).getId();
        Long alle = fuerAlle(VON).getId();
        Long alt = notiz(VON).getId();
        Long persoenlich = persoenlich(VON).getId();

        for (Long id : List.of(mitBuero, alle, alt, persoenlich, 999_999L)) {
            abgelehnt(() -> service.speichern(eingabe(id, null, false, info.getId()), MAX), 404, NICHT_DA);
            abgelehnt(() -> service.loeschen(id, MAX), 404, NICHT_DA);
        }
        abgelehnt(() -> service.loeschen(persoenlich, ADMIN), 404, NICHT_DA);
        abgelehnt(() -> service.speichern(eingabe(persoenlich, null, true), ADMIN), 404, NICHT_DA);
        service.loeschen(alle, ADMIN);
        em.flush();
        assertThat(service.liste(0, 25, ADMIN).gesamt()).isEqualTo(2);
    }

    // ==================== Vorrang bei eingehender Mail ====================

    @Test
    @DisplayName("Vorrang: persönlich vor gewähltem Postfach vor allen Postfächern, je Stufe die zuletzt beginnende")
    void vorrang() {
        OutOfOfficeSchedule alle = fuerAlle(VON.plusDays(2));
        notiz(VON.plusDays(2)); // alte Notiz ohne Postfach: nur fürs Standard-Konto
        LocalDate tag = BIS;
        assertThat(gefunden(info, tag)).contains(alle);

        notiz(VON, info);
        OutOfOfficeSchedule infoSpaeter = notiz(VON.plusDays(1), info);
        OutOfOfficeSchedule maxAlt = notiz(VON, maxPostfach, info);
        assertThat(gefunden(info, tag)).contains(infoSpaeter);
        assertThat(gefunden(maxPostfach, tag)).contains(maxAlt);
        assertThat(gefunden(buero, tag)).contains(alle);

        OutOfOfficeSchedule maxEigen = persoenlich(VON);
        assertThat(gefunden(maxPostfach, tag)).contains(maxEigen);
        assertThat(gefunden(maxPostfach, VON.minusDays(1))).isEmpty();
        assertThat(gefunden(maxPostfach, BIS.plusDays(1))).isEmpty();

        maxEigen.setActive(false);
        em.flush();
        assertThat(gefunden(maxPostfach, tag)).contains(maxAlt);
    }

    @Test
    @DisplayName("Persönlich gilt dynamisch: neues Postfach zählt sofort, ausgeschaltete Benutzer nicht")
    void persoenlichDynamisch() {
        OutOfOfficeSchedule eigen = persoenlich(VON);
        max.setEmailAbsender(buero);
        em.flush();
        assertThat(gefunden(maxPostfach, VON)).isEmpty();
        assertThat(gefunden(buero, VON)).contains(eigen);

        max.setActive(false);
        em.flush();
        assertThat(gefunden(buero, VON)).isEmpty();
    }

    @Test
    @DisplayName("Standard-Konto ohne Postfach: „alle Postfächer“ vor dem Altbestand, nie eine persönliche")
    void standardKonto() {
        persoenlich(VON.plusDays(3));
        notiz(VON.plusDays(2), info);
        assertThat(auswahl.finde(Optional.empty(), BIS)).isEmpty();

        OutOfOfficeSchedule alt = notiz(VON.plusDays(1));
        assertThat(auswahl.finde(Optional.empty(), BIS)).contains(alt);
        OutOfOfficeSchedule alle = fuerAlle(VON);
        assertThat(auswahl.finde(Optional.empty(), BIS)).contains(alle);
    }

    @Test
    @DisplayName("Abgelaufene werden ausgeschaltet, der letzte Tag zählt noch mit")
    void abgelaufeneAusschalten() {
        OutOfOfficeSchedule vorbei = em.persist(AbwesenheitTestdaten.notiz(HEUTE.minusDays(9), HEUTE.minusDays(1), true));
        OutOfOfficeSchedule letzterTag = em.persist(AbwesenheitTestdaten.notiz(HEUTE.minusDays(9), HEUTE, true));

        assertThat(auswahl.schalteAbgelaufeneAus()).isEqualTo(1);
        em.clear();
        assertThat(em.find(OutOfOfficeSchedule.class, vorbei.getId()).isActive()).isFalse();
        assertThat(em.find(OutOfOfficeSchedule.class, letzterTag.getId()).isActive()).isTrue();
        assertThat(auswahl.schalteAbgelaufeneAus()).isZero();
    }

    private Optional<OutOfOfficeSchedule> gefunden(EmailAbsender postfach, LocalDate tag) {
        return auswahl.finde(Optional.of(postfach), tag);
    }
}
