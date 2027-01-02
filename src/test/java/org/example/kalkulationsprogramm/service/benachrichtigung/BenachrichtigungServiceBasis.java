package org.example.kalkulationsprogramm.service.benachrichtigung;

import java.time.LocalDateTime;
import java.util.List;

import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungEintragDto;
import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.EmailZuordnungTyp;
import org.example.kalkulationsprogramm.repository.AnfrageDokumentRepository;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.DokumentFreigabeRepository;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.repository.KalenderEintragRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantReklamationRepository;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.example.kalkulationsprogramm.repository.ProjektNotizRepository;
import org.example.kalkulationsprogramm.repository.UrlaubsantragRepository;
import org.example.kalkulationsprogramm.repository.ZeitbuchungRepository;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

/**
 * Gemeinsamer Aufbau für Tests über die ganze Glocke: {@link BenachrichtigungService} mit echten Quellen auf gemockten
 * Repositories.
 *
 * <p>Bewusst kein {@code @SpringBootTest}: Der Service hat viele Repositories, der Spring-Kontext wäre teurer als nötig.
 * Mit {@code LENIENT} stubbt jeder Test nur, was er braucht; alle übrigen Quellen laufen leer durch (try/catch im Service).
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
abstract class BenachrichtigungServiceBasis {

    @Mock EmailRepository emailRepository;
    @Mock UrlaubsantragRepository urlaubsantragRepository;
    @Mock ProjektNotizRepository projektNotizRepository;
    @Mock LieferantGeschaeftsdokumentRepository lieferantGeschaeftsdokumentRepository;
    @Mock ProjektDokumentRepository projektDokumentRepository;
    @Mock KalenderEintragRepository kalenderEintragRepository;
    @Mock LieferantDokumentRepository lieferantDokumentRepository;
    @Mock LieferantReklamationRepository lieferantReklamationRepository;
    @Mock DokumentFreigabeRepository dokumentFreigabeRepository;
    @Mock AusgangsGeschaeftsDokumentRepository ausgangsGeschaeftsDokumentRepository;
    @Mock AnfrageDokumentRepository anfrageDokumentRepository;
    @Mock AnfrageRepository anfrageRepository;
    @Mock ZeitbuchungRepository zeitbuchungRepository;

    @Mock org.example.kalkulationsprogramm.repository.MonatsSaldoRepository monatsSaldoRepository;
    @Mock org.example.kalkulationsprogramm.service.MonatsabschlussBerechtigungService monatsabschlussBerechtigungService;
    @Mock org.example.kalkulationsprogramm.service.telefon.TelefonBerechtigungService telefonBerechtigungService;
    @Mock org.example.kalkulationsprogramm.service.telefon.TelefonBenachrichtigungService telefonBenachrichtigungService;
    @Mock org.example.kalkulationsprogramm.service.PostfachSichtbarkeitService postfachSichtbarkeitService;
    @Mock org.example.kalkulationsprogramm.service.ZeiterfassungEinstellungService zeiterfassungEinstellungService;
    @Mock org.example.kalkulationsprogramm.service.ZeiterfassungSichtbarkeitService zeiterfassungSichtbarkeitService;

    @Mock BenachrichtigungErledigtService erledigtService;
    @Mock BetriebsstatusService betriebsstatusService;
    @Mock org.example.kalkulationsprogramm.service.ZeitbuchungUeberschneidungService ueberschneidungService;
    @Mock ZeitenBenachrichtigungen zeitenBenachrichtigungen;
    @Mock EhegattengehaltBenachrichtigungen ehegattengehaltBenachrichtigungen;
    @Mock MeinUrlaubBenachrichtigungen meinUrlaubBenachrichtigungen;
    @Mock org.springframework.transaction.PlatformTransactionManager transactionManager;

    @Mock org.example.kalkulationsprogramm.service.EmailGelesenService emailGelesenService;

    @Mock LangeKrankheitBenachrichtigungen langeKrankheitBenachrichtigungen;
    @Mock OrganigrammBenachrichtigungen organigrammBenachrichtigungen;
    @Mock ZeugnisBenachrichtigungen zeugnisBenachrichtigungen;
    @Mock RechnungsAufteilungBenachrichtigungen rechnungsAufteilungBenachrichtigungen;
    BenachrichtigungService service;

    @org.junit.jupiter.api.BeforeEach
    void gelesenWieBisher() {
        // Die Quellen-Klassen laufen echt auf den Mocks oben; nur Zeiten und Ehegattengehalt sind gemockt.
        given(urlaubsantragRepository.findRueckzuege(any())).willReturn(org.springframework.data.domain.Page.empty());
        given(urlaubsantragRepository.findByStatus(any(), any())).willReturn(org.springframework.data.domain.Page.empty());
        given(langeKrankheitBenachrichtigungen.langeKrankheiten()).willReturn(BenachrichtigungService.Quelle.von("LANGE_KRANKHEIT",
                "Lange Krankheit", "Stethoscope", "/langzeitkrankmeldungen", List.of(), BenachrichtigungEintragDto::id, e -> e, 5));
        given(organigrammBenachrichtigungen.organigramm()).willReturn(BenachrichtigungService.Quelle.von("ORGANIGRAMM",
                "Organigramm prüfen", "Network", "/organigramm-editor", List.of(), BenachrichtigungEintragDto::id, e -> e, 5));
        service = new BenachrichtigungService(new UrlaubsantraegeBenachrichtigungen(urlaubsantragRepository), langeKrankheitBenachrichtigungen, organigrammBenachrichtigungen, projektNotizRepository,
                kalenderEintragRepository, anfrageRepository, monatsSaldoRepository,
                monatsabschlussBerechtigungService, zeiterfassungSichtbarkeitService, telefonBerechtigungService,
                telefonBenachrichtigungService, emailRepository, postfachSichtbarkeitService, emailGelesenService,
                zeiterfassungEinstellungService,
                new MailBenachrichtigungen(emailRepository, postfachSichtbarkeitService, emailGelesenService),
                new FinanzBenachrichtigungen(lieferantGeschaeftsdokumentRepository, projektDokumentRepository),
                new LieferantenBenachrichtigungen(lieferantDokumentRepository, lieferantReklamationRepository,
                        org.mockito.Mockito.mock(org.example.kalkulationsprogramm.repository.WareneingangKontrolleRepository.class)),
                org.mockito.Mockito.mock(BankverbindungBenachrichtigungen.class),
                zeugnisBenachrichtigungen,
                rechnungsAufteilungBenachrichtigungen,
                new FreigabeBenachrichtigungen(dokumentFreigabeRepository, ausgangsGeschaeftsDokumentRepository,
                        anfrageDokumentRepository, anfrageRepository),
                zeitenBenachrichtigungen, ehegattengehaltBenachrichtigungen, meinUrlaubBenachrichtigungen,
                erledigtService, betriebsstatusService, transactionManager);
        org.example.kalkulationsprogramm.service.GelesenTestHilfe.wieGemeinsam(emailGelesenService);
        // Standard: Zugang darf die Zeiterfassung sehen.
        given(zeiterfassungSichtbarkeitService.darfZeiterfassungSehen(org.mockito.ArgumentMatchers.any())).willReturn(true);
    }

    static Email email(String subject, String from, EmailDirection direction,
                        boolean read, EmailZuordnungTyp zuordnung) {
        Email e = new Email();
        e.setMessageId("msg-" + System.nanoTime() + "-" + subject.hashCode());
        e.setSubject(subject);
        e.setFromAddress(from);
        e.setDirection(direction);
        e.setRead(read);
        e.setZuordnungTyp(zuordnung);
        e.setSentAt(LocalDateTime.now().minusHours(1));
        return e;
    }

    static final org.springframework.security.core.Authentication MAX =
            org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated(
                    "max", null, org.springframework.security.core.authority.AuthorityUtils.createAuthorityList("ROLE_ADMIN"));

    void maxAngemeldet() {
        given(emailGelesenService.benutzerIdFuer(MAX)).willReturn(java.util.Optional.of(7L));
    }

    static org.example.kalkulationsprogramm.domain.Urlaubsantrag antrag(long id) {
        org.example.kalkulationsprogramm.domain.Urlaubsantrag a = new org.example.kalkulationsprogramm.domain.Urlaubsantrag();
        a.setId(id);
        a.setTyp(org.example.kalkulationsprogramm.domain.Urlaubsantrag.Typ.URLAUB);
        a.setStatus(org.example.kalkulationsprogramm.domain.Urlaubsantrag.Status.OFFEN);
        a.setVonDatum(java.time.LocalDate.of(2026, 12, 23));
        a.setBisDatum(java.time.LocalDate.of(2026, 12, 24));
        return a;
    }

    static org.example.kalkulationsprogramm.domain.KalenderEintrag termin(long id, String titel) {
        org.example.kalkulationsprogramm.domain.KalenderEintrag t = new org.example.kalkulationsprogramm.domain.KalenderEintrag();
        t.setId(id);
        t.setTitel(titel);
        t.setDatum(java.time.LocalDate.now().plusDays(1));
        t.setStartZeit(java.time.LocalTime.of(10, 0));
        return t;
    }
}
