package org.example.kalkulationsprogramm.service.meinurlaub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.example.kalkulationsprogramm.domain.EmailAbsender;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.OutOfOfficeSchedule;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag.Status;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag.Typ;
import org.example.kalkulationsprogramm.dto.meinurlaub.MeinAntragDto;
import org.example.kalkulationsprogramm.dto.meinurlaub.MeinAntragSpeichern;
import org.example.kalkulationsprogramm.dto.meinurlaub.Rueckzug;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.service.AngemeldetesProfil;
import org.example.kalkulationsprogramm.service.EmailSignatureService;
import org.example.kalkulationsprogramm.service.Urlaubskonto;
import org.example.kalkulationsprogramm.service.UrlaubsantragService;
import org.example.kalkulationsprogramm.service.UrlaubsrueckzugService;
import org.example.kalkulationsprogramm.service.abwesenheit.AbwesenheitVorschlag;
import org.example.kalkulationsprogramm.service.abwesenheit.FesteUhr;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.server.ResponseStatusException;

/** „Meine Anträge“ mit echter Datenbank (H2); gerechnet wird wie am Handy im UrlaubsantragService. Heute: 01.12.2026. */
@DataJpaTest(showSql = false)
@Import({ MeinUrlaubService.class, AbwesenheitVorschlag.class, AngemeldetesProfil.class, EmailSignatureService.class, FesteUhr.class })
public class MeinUrlaubJpaTest {

    private static final Authentication MAX = UsernamePasswordAuthenticationToken.authenticated("max", null, List.of());
    private static final LocalDate VON = LocalDate.of(2026, 12, 23);
    private static final LocalDate BIS = LocalDate.of(2027, 1, 10);
    private static final String OHNE_MITARBEITER =
            "Dir ist noch kein Mitarbeiter zugeordnet. Das macht ein Admin in der Benutzerverwaltung.";

    @Autowired TestEntityManager em;
    @Autowired MeinUrlaubService service;
    @Autowired AbwesenheitVorschlag vorschlag;
    @MockitoBean UrlaubsantragService urlaubsantraege;
    /** Zurückziehen prüft der UrlaubsrueckzugJpaTest. */
    @MockitoBean UrlaubsrueckzugService rueckzuege;

    private FrontendUserProfile max;
    private Mitarbeiter ich;
    private Mitarbeiter kollege;

    @BeforeEach
    void anlegen() {
        ich = mitarbeiter("Max");
        kollege = mitarbeiter("Erika");
        EmailAbsender postfach = new EmailAbsender();
        postfach.setEmailAdresse("max@mustermann.example");
        em.persist(postfach);
        max = new FrontendUserProfile();
        max.setDisplayName("Max Mustermann");
        max.setUsername("max");
        max.setMitarbeiter(ich);
        max.setEmailAbsender(postfach);
        em.persistAndFlush(max);
    }

    private Mitarbeiter mitarbeiter(String vorname) {
        Mitarbeiter m = new Mitarbeiter();
        m.setVorname(vorname);
        m.setNachname("Mustermann");
        return em.persist(m);
    }

    private Urlaubsantrag antrag(Mitarbeiter m, Typ typ, Status status, LocalDate von, LocalDate bis) {
        Urlaubsantrag a = new Urlaubsantrag();
        a.setMitarbeiter(m);
        a.setTyp(typ);
        a.setStatus(status);
        a.setVonDatum(von);
        a.setBisDatum(bis);
        return em.persistAndFlush(a);
    }

    private OutOfOfficeSchedule notiz(FrontendUserProfile besitzer, LocalDate von, LocalDate bis) {
        OutOfOfficeSchedule n = new OutOfOfficeSchedule();
        n.setTitle("Abwesenheit");
        n.setBenutzer(besitzer);
        n.setStartAt(von);
        n.setEndAt(bis);
        n.setActive(false);
        return em.persistAndFlush(n);
    }

    private boolean vorgeschlagen(Urlaubsantrag a) {
        return service.antraege(null, 0, 100, MAX).eintraege().stream().filter(d -> d.id().equals(a.getId())).findFirst()
                .orElseThrow().abwesenheitVorschlagen();
    }

    @Test
    @DisplayName("Konto: dieses Jahr als Standard, Werte aus dem Urlaubskonto; ohne Mitarbeiter leer statt Fehler")
    void konto() {
        given(urlaubsantraege.getUrlaubskonto(ich.getId(), 2026)).willReturn(new Urlaubskonto(2026, BigDecimal.valueOf(30),
                BigDecimal.TWO, false, LocalDate.of(2026, 3, 31), BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.TEN, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.valueOf(21.5)));

        var konto = service.konto(null, MAX);
        assertThat(konto.mitarbeiterZugeordnet()).isTrue();
        assertThat(konto.jahr()).isEqualTo(2026);
        assertThat(konto.verbleibend()).isEqualByComparingTo("21.5");
        assertThat(konto.verfallen()).isEqualByComparingTo("1");
        assertThat(konto.verfallsdatum()).isEqualTo("2026-03-31");
        for (int jahr : new int[] { 1999, 2101, -1 }) {
            assertThatThrownBy(() -> service.konto(jahr, MAX)).isInstanceOf(UngueltigeEingabeException.class)
                    .hasMessage("Bitte wähl ein Jahr zwischen 2000 und 2100.");
        }

        max.setMitarbeiter(null);
        em.flush();
        var ohne = service.konto(2027, MAX);
        assertThat(ohne.mitarbeiterZugeordnet()).isFalse();
        assertThat(ohne.jahr()).isEqualTo(2027);
        assertThat(ohne.verbleibend()).isNull();
    }

    @Test
    @DisplayName("Ohne Mitarbeiter: alles außer dem Konto ist 400; ohne Profil 404")
    void ohneMitarbeiter() {
        max.setMitarbeiter(null);
        em.flush();
        List<org.assertj.core.api.ThrowableAssert.ThrowingCallable> aufrufe = List.of(() -> service.antraege(null, 0, 25, MAX),
                () -> service.vorschau(VON, BIS, MAX), () -> service.zurueckziehen(1L, MAX),
                () -> service.stellen(new MeinAntragSpeichern(Typ.URLAUB, VON, BIS, null), MAX));
        for (var aufruf : aufrufe) {
            assertThatThrownBy(aufruf).isInstanceOf(UngueltigeEingabeException.class).hasMessage(OHNE_MITARBEITER);
        }
        verifyNoInteractions(urlaubsantraege, rueckzuege);
        Authentication fremd = UsernamePasswordAuthenticationToken.authenticated("' OR 1=1 --", null, List.of());
        assertThatThrownBy(() -> service.konto(null, fremd)).isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode().value()).isEqualTo(404));
    }

    @Test
    @DisplayName("Anträge: nur eigene, neueste zuerst, seitenweise")
    void antraege() {
        antrag(ich, Typ.URLAUB, Status.GENEHMIGT, VON.minusYears(1), BIS.minusYears(1));
        antrag(ich, Typ.KRANKHEIT, Status.OFFEN, VON, BIS);
        antrag(ich, Typ.URLAUB, Status.ABGELEHNT, VON.minusDays(9), VON.minusDays(9));
        antrag(kollege, Typ.URLAUB, Status.OFFEN, VON, BIS);

        var seite = service.antraege(null, 0, 2, MAX);

        assertThat(seite.gesamt()).isEqualTo(3);
        assertThat(seite.eintraege()).extracting(MeinAntragDto::typ).containsExactly(Typ.KRANKHEIT, Typ.URLAUB);
        assertThat(seite.eintraege()).extracting(MeinAntragDto::rueckzug).containsExactly(Rueckzug.SOFORT, null);
        assertThat(service.antraege(null, 0, 9999, MAX).seitenGroesse()).isEqualTo(100);
    }

    @Test
    @DisplayName("Stellen: immer für den eigenen Mitarbeiter; Regelverstoß wird 400 mit dem Klartext des Dienstes")
    void stellen() {
        given(urlaubsantraege.createAntrag(ich.getId(), VON, BIS, "Skiurlaub", Typ.URLAUB))
                .willAnswer(i -> antrag(ich, Typ.URLAUB, Status.OFFEN, VON, BIS));
        MeinAntragDto dto = service.stellen(new MeinAntragSpeichern(Typ.URLAUB, VON, BIS, " Skiurlaub "), MAX);
        assertThat(dto.status()).isEqualTo(Status.OFFEN);
        assertThat(dto.rueckzug()).isEqualTo(Rueckzug.SOFORT);
        assertThat(dto.abwesenheitVorschlagen()).isFalse();

        given(urlaubsantraege.createAntrag(any(), any(), any(), any(), any())).willThrow(new IllegalStateException("Nicht genügend Urlaubstage."));
        assertThatThrownBy(() -> service.stellen(new MeinAntragSpeichern(Typ.URLAUB, VON, BIS, " "), MAX))
                .isInstanceOf(UngueltigeEingabeException.class).hasMessage("Nicht genügend Urlaubstage.");
        verify(urlaubsantraege).createAntrag(ich.getId(), VON, BIS, null, Typ.URLAUB);
    }

    @Test
    void stellenUngueltig() {
        for (Typ typ : new Typ[] { null, Typ.ARBEIT, Typ.PAUSE }) {
            assertThatThrownBy(() -> service.stellen(new MeinAntragSpeichern(typ, VON, BIS, null), MAX))
                    .isInstanceOf(UngueltigeEingabeException.class).hasMessage("Bitte wähl aus, was du beantragen willst.");
        }
        assertThatThrownBy(() -> service.stellen(null, MAX)).isInstanceOf(UngueltigeEingabeException.class);
        assertThatThrownBy(() -> service.stellen(new MeinAntragSpeichern(Typ.URLAUB, VON, BIS, "x".repeat(2001)), MAX))
                .isInstanceOf(UngueltigeEingabeException.class).hasMessage("Die Bemerkung ist zu lang (höchstens 2000 Zeichen).");
        verifyNoInteractions(urlaubsantraege);
    }

    @Test
    @DisplayName("Noch eingeschaltete Notiz zu einem Zeitraum: nur eigene, eingeschaltete, nicht vergangene, die ihn berühren")
    void eingeschalteteNotiz() {
        Urlaubsantrag urlaub = antrag(ich, Typ.URLAUB, Status.STORNIERT, VON, BIS);
        OutOfOfficeSchedule eigene = notiz(max, BIS, BIS.plusDays(5));
        notiz(null, VON, BIS).setActive(true);
        notiz(max, BIS.plusDays(1), BIS.plusDays(5)).setActive(true);
        em.flush();
        assertThat(vorschlag.mitEingeschalteterNotiz(max, List.of(urlaub))).isEmpty();

        eigene.setActive(true);
        em.flush();
        assertThat(vorschlag.mitEingeschalteterNotiz(max, List.of(urlaub))).containsExactly(urlaub.getId());
        assertThat(vorschlag.mitEingeschalteterNotiz(max, List.of())).isEmpty();
    }

    @Test
    void vorschau() {
        var erwartet = new UrlaubsantragService.UrlaubsVorschau(BigDecimal.TEN, BigDecimal.TWO, false);
        given(urlaubsantraege.vorschau(ich.getId(), VON, BIS)).willReturn(erwartet);
        assertThat(service.vorschau(VON, BIS, MAX)).isEqualTo(erwartet);
    }

    @Test
    @DisplayName("Abwesenheit vorschlagen: nur genehmigter Urlaub, der noch nicht vorbei ist")
    void vorschlagNurGenehmigterUrlaub() {
        LocalDate heute = LocalDate.of(2026, 12, 1);
        assertThat(vorgeschlagen(antrag(ich, Typ.URLAUB, Status.GENEHMIGT, VON, BIS))).isTrue();
        Urlaubsantrag rueckzug = antrag(ich, Typ.URLAUB, Status.GENEHMIGT, VON, BIS);
        rueckzug.setRueckzugBeantragtAm(heute.atStartOfDay());
        assertThat(vorgeschlagen(rueckzug)).as("Zurückziehen ist beantragt").isFalse();
        assertThat(vorgeschlagen(antrag(ich, Typ.URLAUB, Status.GENEHMIGT, heute.minusDays(5), heute))).isTrue();
        assertThat(vorgeschlagen(antrag(ich, Typ.URLAUB, Status.GENEHMIGT, heute.minusDays(9), heute.minusDays(1)))).isFalse();
        assertThat(vorgeschlagen(antrag(ich, Typ.URLAUB, Status.OFFEN, VON, BIS))).isFalse();
        assertThat(vorgeschlagen(antrag(ich, Typ.FORTBILDUNG, Status.GENEHMIGT, VON, BIS))).isFalse();
    }

    @Test
    @DisplayName("Abwesenheit vorschlagen: nicht, wenn schon eine eigene (auch ausgeschaltete) Notiz überschneidet oder das Postfach schweigt")
    void vorschlagNichtDoppelt() {
        Urlaubsantrag urlaub = antrag(ich, Typ.URLAUB, Status.GENEHMIGT, VON, BIS);
        notiz(null, VON, BIS);
        notiz(max, BIS.plusDays(1), BIS.plusDays(5));
        assertThat(vorgeschlagen(urlaub)).isTrue();

        OutOfOfficeSchedule eigene = notiz(max, BIS, BIS);
        assertThat(vorgeschlagen(urlaub)).isFalse();
        em.remove(eigene);
        max.getEmailAbsender().setAktiv(false);
        em.flush();
        assertThat(vorgeschlagen(urlaub)).isFalse();
        max.setEmailAbsender(null);
        em.flush();
        assertThat(vorgeschlagen(urlaub)).isFalse();
    }
}
