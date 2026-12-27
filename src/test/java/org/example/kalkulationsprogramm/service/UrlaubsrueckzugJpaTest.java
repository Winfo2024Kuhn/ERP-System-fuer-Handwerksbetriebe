package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.service.langzeitkrankmeldung.FestgeschriebeneMonate;
import org.example.kalkulationsprogramm.service.langzeitkrankmeldung.Krankheitsstunden;
import org.example.kalkulationsprogramm.service.langzeitkrankmeldung.UrlaubBeiKrankheit;
import org.example.kalkulationsprogramm.config.MobilePrincipal;
import org.example.kalkulationsprogramm.domain.Abwesenheit;
import org.example.kalkulationsprogramm.domain.AbwesenheitsTyp;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag.RueckzugErgebnis;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag.Status;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag.Typ;
import org.example.kalkulationsprogramm.dto.AntragDto;
import org.example.kalkulationsprogramm.dto.RueckzugsanfrageDto;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.UrlaubsentscheidungDto;
import org.example.kalkulationsprogramm.dto.meinurlaub.Rueckzug;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.AbwesenheitRepository;
import org.example.kalkulationsprogramm.service.abwesenheit.AbwesenheitVorschlag;
import org.example.kalkulationsprogramm.service.abwesenheit.FesteUhr;
import org.example.kalkulationsprogramm.service.langzeitkrankmeldung.KrankheitstagZuordnung;
import org.example.kalkulationsprogramm.service.meinurlaub.MeinUrlaubService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.server.ResponseStatusException;

/** Anträge zurückziehen mit echter Datenbank (H2) und echter Storno- und Urlaubskonto-Rechnung. Heute: 01.12.2026. */
@DataJpaTest(showSql = false)
@Import({ MeinUrlaubService.class, UrlaubsrueckzugService.class, UrlaubsantragService.class, AntragSperre.class, KrankheitstagZuordnung.class,
        UrlaubskontoService.class, UrlaubstageRechner.class, WerktageRechner.class, AbwesenheitVorschlag.class, AngemeldetesProfil.class,
        EmailSignatureService.class, UrlaubBeiKrankheit.class, Krankheitsstunden.class, org.example.kalkulationsprogramm.service.langzeitkrankmeldung.KrankheitstageEintragen.class,
        FestgeschriebeneMonate.class, MonatsSaldoSperre.class, FesteUhr.class })
public class UrlaubsrueckzugJpaTest {

    private static final Authentication MAX = UsernamePasswordAuthenticationToken.authenticated("max", null, List.of());
    private static final LocalDate HEUTE = LocalDate.of(2026, 12, 1);
    private static final LocalDate VON = LocalDate.of(2026, 12, 28);
    private static final LocalDate BIS = LocalDate.of(2026, 12, 29);
    private static final String NICHTS_BEANTRAGT = "Für diesen Antrag ist kein Zurückziehen beantragt.";

    @Autowired TestEntityManager em;
    @Autowired MeinUrlaubService meinUrlaub;
    @Autowired UrlaubsrueckzugService rueckzuege;
    @Autowired UrlaubsantragService antraege;
    @Autowired AbwesenheitRepository abwesenheiten;
    @MockitoBean FeiertagService feiertage;
    @MockitoBean ZeitkontoService zeitkonto;
    @MockitoBean MonatsSaldoService monatsSaldo;
    @MockitoBean TagesSollService tagesSoll;
    @MockitoBean LangzeitkrankmeldungService langzeit;
    @MockitoBean ZeitkontoKorrekturService korrekturen;
    @MockitoBean UrlaubsverfallEinstellungService verfall;
    @MockitoBean UrlaubsantragPush push;

    private Mitarbeiter ich;
    private Mitarbeiter kollege;

    @BeforeEach
    void anlegen() {
        ich = mitarbeiter("Max");
        kollege = mitarbeiter("Erika");
        FrontendUserProfile max = new FrontendUserProfile();
        max.setDisplayName("Max Mustermann");
        max.setUsername("max");
        max.setMitarbeiter(ich);
        em.persistAndFlush(max);
        given(verfall.regel()).willReturn(UrlaubsverfallEinstellungService.Verfallsregel.STANDARD);
        given(verfall.uebertragAbJahr()).willReturn(2026);
        given(korrekturen.summiereAktiveUrlaubsKorrekturen(anyLong(), anyInt())).willReturn(BigDecimal.ZERO);
        given(tagesSoll.arbeitsSollJeTag(anyLong(), any(), any())).willAnswer(i -> i.getArgument(1, LocalDate.class)
                .datesUntil(i.getArgument(2, LocalDate.class).plusDays(1))
                .collect(Collectors.toMap(tag -> tag, tag -> new BigDecimal("8.00"))));
    }

    private Mitarbeiter mitarbeiter(String vorname) {
        Mitarbeiter m = new Mitarbeiter();
        m.setVorname(vorname);
        m.setNachname("Mustermann");
        m.setJahresUrlaub(30);
        return em.persist(m);
    }

    private Authentication handy() {
        return UsernamePasswordAuthenticationToken.authenticated(new MobilePrincipal(ich.getId()), null, List.of());
    }

    private Urlaubsantrag antrag(Mitarbeiter m, Typ typ, Status status, LocalDate von, LocalDate bis) {
        Urlaubsantrag a = new Urlaubsantrag();
        a.setMitarbeiter(m);
        a.setTyp(typ);
        a.setStatus(status);
        a.setVonDatum(von);
        a.setBisDatum(bis);
        em.persistAndFlush(a);
        if (status == Status.GENEHMIGT) {
            von.datesUntil(bis.plusDays(1)).forEach(tag -> {
                Abwesenheit tagWeg = new Abwesenheit();
                tagWeg.setMitarbeiter(m);
                tagWeg.setUrlaubsantrag(a);
                tagWeg.setTyp(AbwesenheitsTyp.valueOf(typ.name()));
                tagWeg.setDatum(tag);
                tagWeg.setStunden(new BigDecimal("8.00"));
                em.persistAndFlush(tagWeg);
            });
        }
        return a;
    }

    private Urlaubsantrag neuGeladen(Urlaubsantrag a) {
        em.flush();
        em.clear();
        return em.find(Urlaubsantrag.class, a.getId());
    }

    private int tage(Mitarbeiter m) {
        return abwesenheiten.findByMitarbeiterIdAndDatumBetween(m.getId(), VON.minusYears(1), BIS).size();
    }

    private BigDecimal rest() {
        return antraege.getResturlaub(ich.getId(), 2026);
    }

    private static void nichts(org.assertj.core.api.ThrowableAssert.ThrowingCallable aufruf) {
        assertThatThrownBy(aufruf).isInstanceOf(UngueltigeEingabeException.class).hasMessage(NICHTS_BEANTRAGT);
    }

    private static void status(int erwartet, org.assertj.core.api.ThrowableAssert.ThrowingCallable aufruf) {
        assertThatThrownBy(aufruf).isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode().value()).isEqualTo(erwartet));
    }

    @ParameterizedTest
    @EnumSource(names = { "URLAUB", "ZEITAUSGLEICH", "FORTBILDUNG", "KRANKHEIT" })
    @DisplayName("Genehmigt: Nach dem Klick bleibt alles stehen, erst mit Zustimmung sind Tage und Resturlaub zurück")
    void erstMitZustimmung(Typ typ) {
        Urlaubsantrag a = antrag(ich, typ, Status.GENEHMIGT, VON, BIS);
        antrag(kollege, typ, Status.GENEHMIGT, VON, BIS);
        BigDecimal vorher = rest();
        assertThat(vorher).isEqualByComparingTo(typ == Typ.URLAUB ? "28" : "30");

        var dto = meinUrlaub.zurueckziehen(a.getId(), MAX);

        assertThat(dto.rueckzug()).isEqualTo(Rueckzug.BEANTRAGT);
        assertThat(dto.status()).isEqualTo(Status.GENEHMIGT);
        assertThat(neuGeladen(a).getRueckzugBeantragtAm()).isEqualTo("2026-12-01T00:30");
        assertThat(tage(ich)).isEqualTo(2);
        assertThat(rest()).isEqualByComparingTo(vorher);
        verifyNoInteractions(push);

        rueckzuege.genehmigen(a.getId());

        Urlaubsantrag danach = neuGeladen(a);
        assertThat(danach.getStatus()).isEqualTo(Status.STORNIERT);
        assertThat(danach.getRueckzugBeantragtAm()).isNull();
        assertThat(danach.getRueckzugErgebnis()).isEqualTo(RueckzugErgebnis.GENEHMIGT);
        assertThat(danach.getEntschiedenAm()).isNotNull();
        assertThat(tage(ich)).isZero();
        assertThat(tage(kollege)).isEqualTo(2);
        assertThat(rest()).isEqualByComparingTo("30");
        verify(push).rueckzugGenehmigt(any());
    }

    @Test
    @DisplayName("Ablehnen lässt Antrag, Tage und Resturlaub stehen; danach darf man erneut anfragen")
    void ablehnen() {
        Urlaubsantrag a = antrag(ich, Typ.URLAUB, Status.GENEHMIGT, VON, BIS);
        meinUrlaub.zurueckziehen(a.getId(), MAX);

        rueckzuege.ablehnen(a.getId());

        Urlaubsantrag danach = neuGeladen(a);
        assertThat(danach.getStatus()).isEqualTo(Status.GENEHMIGT);
        assertThat(danach.getRueckzugBeantragtAm()).isNull();
        assertThat(danach.getRueckzugErgebnis()).isEqualTo(RueckzugErgebnis.ABGELEHNT);
        assertThat(tage(ich)).isEqualTo(2);
        assertThat(rest()).isEqualByComparingTo("28");
        verify(push).rueckzugAbgelehnt(any());
        nichts(() -> rueckzuege.ablehnen(a.getId()));
        nichts(() -> rueckzuege.genehmigen(a.getId()));

        assertThat(meinUrlaub.zurueckziehen(a.getId(), MAX).rueckzug()).isEqualTo(Rueckzug.BEANTRAGT);
        assertThat(neuGeladen(a).getRueckzugErgebnis()).as("alte Ablehnung gilt nicht mehr").isNull();
    }

    @Test
    @DisplayName("Offen: sofort storniert, ohne Admin")
    void offenSofort() {
        Urlaubsantrag a = antrag(ich, Typ.FORTBILDUNG, Status.OFFEN, VON, BIS);

        var dto = meinUrlaub.zurueckziehen(a.getId(), MAX);

        assertThat(dto.status()).isEqualTo(Status.STORNIERT);
        assertThat(dto.rueckzug()).isNull();
        assertThat(neuGeladen(a).getRueckzugBeantragtAm()).isNull();
        assertThat(antraege.neueEntscheidungen(ich.getId())).isEmpty();
        nichts(() -> rueckzuege.genehmigen(a.getId()));
    }

    @Test
    @DisplayName("Geschäftsführer: auch genehmigte sofort storniert, ohne Meldung an sich selbst")
    void geschaeftsfuehrerSofort() {
        ich.setIstGeschaeftsfuehrer(true);
        Urlaubsantrag a = antrag(ich, Typ.URLAUB, Status.GENEHMIGT, VON, BIS);
        a.setEntschiedenAm(LocalDateTime.of(2026, 11, 30, 9, 0));
        a.setEntscheidungGesehen(false);
        assertThat(meinUrlaub.antraege(null, 0, 25, MAX).eintraege().getFirst().rueckzug()).isEqualTo(Rueckzug.SOFORT);

        assertThat(meinUrlaub.zurueckziehen(a.getId(), MAX).status()).isEqualTo(Status.STORNIERT);

        Urlaubsantrag danach = neuGeladen(a);
        assertThat(danach.getEntschiedenAm()).isNull();
        assertThat(danach.isEntscheidungGesehen()).isTrue();
        assertThat(tage(ich)).isZero();
        verifyNoInteractions(push);
    }

    @Test
    @DisplayName("Läuft die Anfrage schon oder ist der Antrag abgelehnt/storniert: 400")
    void gehtNicht() {
        Urlaubsantrag laeuft = antrag(ich, Typ.URLAUB, Status.GENEHMIGT, VON, BIS);
        meinUrlaub.zurueckziehen(laeuft.getId(), MAX);
        assertThatThrownBy(() -> meinUrlaub.zurueckziehen(laeuft.getId(), MAX)).isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Das Zurückziehen ist schon beantragt. Ein Admin entscheidet darüber.");
        for (Status status : List.of(Status.ABGELEHNT, Status.STORNIERT)) {
            Urlaubsantrag a = antrag(ich, Typ.URLAUB, status, VON, BIS);
            assertThatThrownBy(() -> meinUrlaub.zurueckziehen(a.getId(), MAX)).isInstanceOf(UngueltigeEingabeException.class);
            assertThat(neuGeladen(a).getStatus()).isEqualTo(status);
        }
    }

    @Test
    @DisplayName("Fremder oder unbekannter Antrag: 404 am PC und am Handy, nichts passiert")
    void fremd() {
        Urlaubsantrag fremd = antrag(kollege, Typ.URLAUB, Status.GENEHMIGT, VON, BIS);
        for (Long id : List.of(fremd.getId(), 999_999L)) {
            for (Authentication anmeldung : List.of(MAX, handy())) {
                assertThatThrownBy(() -> meinUrlaub.zurueckziehen(id, anmeldung)).isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode().value()).isEqualTo(404);
                    assertThat(e.getReason()).isEqualTo("Antrag nicht gefunden.");
                });
            }
        }
        assertThat(neuGeladen(fremd).getRueckzugBeantragtAm()).isNull();
        status(404, () -> rueckzuege.genehmigen(999_999L));
        status(404, () -> rueckzuege.ablehnen(999_999L));
    }

    @Test
    @DisplayName("Festgeschriebener Monat: Anfragen geht, Genehmigen 409, die Anfrage bleibt offen")
    void festgeschrieben() {
        Urlaubsantrag a = antrag(ich, Typ.URLAUB, Status.GENEHMIGT, VON, BIS);
        given(monatsSaldo.isMonatFestgeschrieben(ich.getId(), 2026, 12)).willReturn(true);
        meinUrlaub.zurueckziehen(a.getId(), MAX);

        status(409, () -> rueckzuege.genehmigen(a.getId()));

        assertThat(tage(ich)).isEqualTo(2);
        assertThat(rueckzuege.liste(0, 25).gesamt()).isEqualTo(1);
        verifyNoInteractions(push);
    }

    @Test
    @DisplayName("Storno durch den Admin geht weiter direkt und nimmt die Anfrage mit; der alte Handy-Weg nur für offene")
    void direktesStorno() {
        Urlaubsantrag a = antrag(ich, Typ.URLAUB, Status.GENEHMIGT, VON, BIS);
        meinUrlaub.zurueckziehen(a.getId(), MAX);
        assertThatThrownBy(() -> antraege.ziehEigenenAntragZurueck(a.getId(), ich.getId())).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Büro");
        assertThat(neuGeladen(a).getStatus()).isEqualTo(Status.GENEHMIGT);

        antraege.stornoAntrag(a.getId());

        Urlaubsantrag danach = neuGeladen(a);
        assertThat(danach.getStatus()).isEqualTo(Status.STORNIERT);
        assertThat(danach.getRueckzugBeantragtAm()).isNull();
        assertThat(danach.getRueckzugErgebnis()).isNull();
        assertThat(rueckzuege.liste(0, 25).eintraege()).isEmpty();
    }

    @Test
    @DisplayName("Liste für Admins: älteste Anfrage zuerst, seitenweise; ab dem ersten Tag „schon begonnen“ (deutsche Zeit)")
    void liste() {
        Urlaubsantrag spaeter = antrag(ich, Typ.URLAUB, Status.GENEHMIGT, HEUTE.plusDays(1), BIS);
        spaeter.setRueckzugBeantragtAm(LocalDateTime.of(2026, 11, 30, 9, 0));
        Urlaubsantrag frueher = antrag(kollege, Typ.FORTBILDUNG, Status.GENEHMIGT, HEUTE, HEUTE);
        frueher.setBemerkung("Kurs");
        frueher.setRueckzugBeantragtAm(LocalDateTime.of(2026, 11, 29, 9, 0));
        antrag(ich, Typ.URLAUB, Status.GENEHMIGT, VON.minusDays(60), VON.minusDays(59));
        em.flush();

        var seite = rueckzuege.liste(0, 1);
        assertThat(seite.gesamt()).isEqualTo(2);
        assertThat(seite.eintraege()).containsExactly(new RueckzugsanfrageDto(frueher.getId(), kollege.getId(), "Erika Mustermann",
                Typ.FORTBILDUNG, HEUTE, HEUTE, "Kurs", LocalDateTime.of(2026, 11, 29, 9, 0), true));
        assertThat(rueckzuege.liste(1, 1).eintraege()).extracting(RueckzugsanfrageDto::schonBegonnen).containsExactly(false);
        assertThat(rueckzuege.liste(0, 9999).seitenGroesse()).isEqualTo(100);
    }

    @Test
    @DisplayName("Anträge aller Mitarbeiter: offene mit ältestem Beginn zuerst, sonst neuester zuerst, bei Gleichstand id; seitenweise")
    void alleAntraege() {
        kollege.setNachname("Musterfrau");
        kollege.setJahresUrlaub(null);
        for (Status status : List.of(Status.OFFEN, Status.STORNIERT)) {
            Long spaeter = antrag(ich, Typ.URLAUB, status, VON, BIS).getId();
            Long gleich = antrag(ich, Typ.FORTBILDUNG, status, VON, VON).getId();
            Long frueher = antrag(kollege, Typ.ZEITAUSGLEICH, status, HEUTE, HEUTE).getId();
            assertThat(antraege.antraege(status, 0, 25).eintraege()).extracting(AntragDto::id).containsExactlyElementsOf(
                    status == Status.OFFEN ? List.of(frueher, spaeter, gleich) : List.of(spaeter, gleich, frueher));

            var zweite = antraege.antraege(status, 1, 2);
            assertThat(zweite.gesamt()).isEqualTo(3);
            assertThat(zweite.seite()).isEqualTo(1);
            assertThat(zweite.eintraege()).hasSize(1);
        }
        assertThat(antraege.antraege(Status.OFFEN, 0, 1).eintraege()).singleElement().satisfies(a -> {
            assertThat(a.mitarbeiterId()).isEqualTo(kollege.getId());
            assertThat(a.mitarbeiterName()).isEqualTo("Erika Musterfrau");
            assertThat(a.jahresUrlaub()).isNull();
            assertThat(a.rueckzugBeantragt()).isFalse();
        });
        assertThat(antraege.antraege(Status.ABGELEHNT, -1, 9999)).isEqualTo(new Seite<>(List.of(), 0, 0, 100));

        Urlaubsantrag a = antrag(ich, Typ.URLAUB, Status.GENEHMIGT, VON, BIS);
        meinUrlaub.zurueckziehen(a.getId(), MAX);
        assertThat(antraege.antraege(Status.GENEHMIGT, 0, 25).eintraege()).containsExactly(new AntragDto(a.getId(), ich.getId(),
                "Max Mustermann", 30, Typ.URLAUB, VON, BIS, null, Status.GENEHMIGT, true, 0));
    }

    @Test
    @DisplayName("Meine Anträge: jeder Stand sichtbar und filterbar, auch vergangene; begonnene lassen sich anfragen")
    void moeglichkeiten() {
        Urlaubsantrag vorbei = antrag(ich, Typ.URLAUB, Status.GENEHMIGT, VON.minusYears(1), BIS.minusYears(1));
        antrag(ich, Typ.URLAUB, Status.ABGELEHNT, VON.minusYears(2), VON.minusYears(2));
        antrag(ich, Typ.ZEITAUSGLEICH, Status.OFFEN, VON, BIS);
        antrag(kollege, Typ.URLAUB, Status.OFFEN, VON, BIS);
        assertThat(meinUrlaub.antraege(null, 0, 25, MAX).eintraege()).extracting(d -> d.rueckzug())
                .containsExactly(Rueckzug.SOFORT, Rueckzug.MIT_GENEHMIGUNG, null);
        assertThat(Map.of(Status.GENEHMIGT, 1L, Status.ABGELEHNT, 1L, Status.OFFEN, 1L, Status.STORNIERT, 0L))
                .allSatisfy((status, anzahl) -> assertThat(meinUrlaub.antraege(status, 0, 25, MAX).gesamt()).isEqualTo(anzahl));
        assertThat(meinUrlaub.zurueckziehen(vorbei.getId(), MAX).rueckzug()).isEqualTo(Rueckzug.BEANTRAGT);
    }

    @Test
    @DisplayName("Handy: dieselbe Liste und Regel wie am PC, ohne Benutzerprofil; genehmigt wird nur angefragt")
    void amHandy() {
        em.getEntityManager().createQuery("DELETE FROM FrontendUserProfile").executeUpdate();
        Urlaubsantrag genehmigt = antrag(ich, Typ.URLAUB, Status.GENEHMIGT, VON, BIS);
        Urlaubsantrag offen = antrag(ich, Typ.ZEITAUSGLEICH, Status.OFFEN, VON.minusDays(9), VON.minusDays(9));
        antrag(kollege, Typ.URLAUB, Status.GENEHMIGT, VON, BIS);

        assertThat(meinUrlaub.antraege(null, 0, 25, handy()).eintraege()).satisfiesExactly(
                a -> assertThat(a.rueckzug()).isEqualTo(Rueckzug.MIT_GENEHMIGUNG),
                a -> assertThat(a.rueckzug()).isEqualTo(Rueckzug.SOFORT)).allMatch(a -> !a.abwesenheitVorschlagen());
        var angefragt = meinUrlaub.zurueckziehen(genehmigt.getId(), handy());
        assertThat(angefragt.status()).isEqualTo(Status.GENEHMIGT);
        assertThat(angefragt.rueckzug()).isEqualTo(Rueckzug.BEANTRAGT);
        assertThat(tage(ich)).isEqualTo(2);
        assertThat(meinUrlaub.zurueckziehen(offen.getId(), handy()).status()).isEqualTo(Status.STORNIERT);
    }

    @Test
    @DisplayName("Handy-Glocke: Entscheidung über den Rückzug mit Ergebnis, bis sie gelesen ist; eine neue Anfrage räumt Altes weg")
    void neueEntscheidungen() {
        Urlaubsantrag a = antrag(ich, Typ.URLAUB, Status.GENEHMIGT, VON, BIS);
        a.setEntscheidungGesehen(false);
        assertThat(antraege.neueEntscheidungen(ich.getId())).extracting(UrlaubsentscheidungDto::rueckzugErgebnis).containsOnlyNulls();
        meinUrlaub.zurueckziehen(a.getId(), handy());
        assertThat(antraege.neueEntscheidungen(ich.getId())).as("wer zurückzieht, kennt die Genehmigung").isEmpty();

        rueckzuege.ablehnen(a.getId());
        assertThat(antraege.neueEntscheidungen(ich.getId())).singleElement().satisfies(e -> {
            assertThat(e.rueckzugErgebnis()).isEqualTo(RueckzugErgebnis.ABGELEHNT);
            assertThat(e.status()).isEqualTo(Status.GENEHMIGT);
        });
        antraege.eigeneEntscheidungGesehen(a.getId(), ich.getId());
        assertThat(antraege.neueEntscheidungen(ich.getId())).isEmpty();

        meinUrlaub.zurueckziehen(a.getId(), handy());
        rueckzuege.genehmigen(a.getId());
        assertThat(antraege.neueEntscheidungen(ich.getId())).extracting(UrlaubsentscheidungDto::rueckzugErgebnis)
                .containsExactly(RueckzugErgebnis.GENEHMIGT);
        antraege.eigeneEntscheidungGesehen(a.getId(), ich.getId());
        assertThat(antraege.neueEntscheidungen(ich.getId())).isEmpty();
    }
}
