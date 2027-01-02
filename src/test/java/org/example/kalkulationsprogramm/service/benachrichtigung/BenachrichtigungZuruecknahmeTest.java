package org.example.kalkulationsprogramm.service.benachrichtigung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.BenachrichtigungErledigt;
import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailAbsender;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.repository.BenachrichtigungErledigtRepository;
import org.example.kalkulationsprogramm.repository.EmailAbsenderRepository;
import org.example.kalkulationsprogramm.repository.EmailGelesenRepository;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.service.EmailGelesenService;
import org.example.kalkulationsprogramm.service.FrontendUserProfileService;
import org.example.kalkulationsprogramm.service.PostfachSichtbarkeitService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** „Rückgängig“ in der Glocke mit echter Datenbank und echter Postfach-Sichtbarkeit (H2). */
@DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({ BenachrichtigungZuruecknahme.class, BenachrichtigungErledigtService.class, EmailGelesenService.class,
        PostfachSichtbarkeitService.class })
class BenachrichtigungZuruecknahmeTest {

    @Autowired private BenachrichtigungZuruecknahme zuruecknahme;
    @Autowired private BenachrichtigungErledigtService erledigtService;
    @Autowired private BenachrichtigungErledigtRepository erledigtRepository;
    @Autowired private FrontendUserProfileRepository benutzerRepository;
    @Autowired private EmailRepository emailRepository;
    @Autowired private EmailAbsenderRepository postfachRepository;
    @Autowired private EmailGelesenRepository gelesenRepository;
    @MockitoBean private FrontendUserProfileService frontendUserProfileService;

    private final Authentication erika = UsernamePasswordAuthenticationToken.authenticated("erika", null,
            AuthorityUtils.createAuthorityList("ROLE_USER"));
    private Long erikaId;
    private Long maxId;

    @BeforeEach
    void benutzer() {
        erikaId = benutzer("erika", "EM");
        maxId = benutzer("max", "MM");
    }

    @AfterEach
    void aufraeumen() {
        gelesenRepository.deleteAll();
        erledigtRepository.deleteAll();
        emailRepository.deleteAll();
        postfachRepository.deleteAll();
        benutzerRepository.deleteAll();
    }

    private Long benutzer(String username, String kurz) {
        FrontendUserProfile profil = new FrontendUserProfile();
        profil.setDisplayName("Max Mustermann " + kurz);
        profil.setShortCode(kurz);
        profil.setUsername(username);
        FrontendUserProfile gespeichert = benutzerRepository.save(profil);
        given(frontendUserProfileService.findByUsername(username)).willReturn(Optional.of(gespeichert));
        return gespeichert.getId();
    }

    private Email mail(String adresse, boolean hauptpostfach, long uid) {
        EmailAbsender postfach = new EmailAbsender();
        postfach.setEmailAdresse(adresse);
        postfach.setHauptpostfach(hauptpostfach);
        postfach.setSichtbarFuerAlle(false);
        postfach = postfachRepository.save(postfach);
        Email e = new Email();
        e.setMessageId("<" + uid + "@example.org>");
        e.setFromAddress("kunde@example.org");
        e.setDirection(EmailDirection.IN);
        e.setSentAt(LocalDateTime.of(2026, 10, 12, 8, 0));
        e.setRead(true);
        e.setFirstViewedAt(LocalDateTime.of(2026, 10, 12, 9, 0));
        e.ordnePostfachZu(postfach, "INBOX", uid);
        return emailRepository.saveAndFlush(e);
    }

    @Test
    @DisplayName("Nur die eigenen Merker verschwinden; Unbekanntes und ein zweiter Klick stören nicht")
    void nimmtNurEigeneMerkerZurueck() {
        erledigtService.merken(erikaId, List.of("TERMIN:1", "REKLAMATION:2", "TERMIN:3"));
        erledigtService.merken(maxId, List.of("TERMIN:1"));

        List<String> ids = List.of("TERMIN:1", "REKLAMATION:2", "GIBT_ES_NICHT:9");
        zuruecknahme.zuruecknehmen(ids, erika);
        zuruecknahme.zuruecknehmen(ids, erika);

        assertThat(erledigtRepository.findByBenutzerId(erikaId)).extracting(BenachrichtigungErledigt::getSchluessel)
                .containsExactly("TERMIN:3");
        assertThat(erledigtRepository.findByBenutzerId(maxId)).hasSize(1);
    }

    @Test
    @DisplayName("Mail: nur für mich wieder ungelesen, für andere gelesen; „irgendwer hat sie geöffnet“ bleibt")
    void mailNurFuerMichWiederUngelesen() {
        Email mail = mail("info@musterbetrieb.example", true, 1);
        gelesenRepository.alsGelesenMerken(erikaId, List.of(mail.getId()), LocalDateTime.now());
        gelesenRepository.alsGelesenMerken(maxId, List.of(mail.getId()), LocalDateTime.now());

        List<String> ids = List.of("EMAIL:" + mail.getId(), "EMAIL:" + Long.MAX_VALUE, "EMAIL:abc");
        zuruecknahme.zuruecknehmen(ids, erika);
        zuruecknahme.zuruecknehmen(ids, erika);

        assertThat(gelesenRepository.findEmailIdsByBenutzerId(erikaId)).isEmpty();
        assertThat(gelesenRepository.findEmailIdsByBenutzerId(maxId)).containsExactly(mail.getId());
        assertThat(emailRepository.findById(mail.getId())).get().satisfies(e -> {
            assertThat(e.isRead()).isTrue();
            assertThat(e.getFirstViewedAt()).isNotNull();
        });
    }

    @Test
    @DisplayName("Eine Mail aus einem Postfach, das ich nicht sehe, bleibt unberührt")
    void unsichtbareMailBleibt() {
        mail("info@musterbetrieb.example", true, 1);
        Email fremd = mail("chef@musterbetrieb.example", false, 2);
        gelesenRepository.alsGelesenMerken(erikaId, List.of(fremd.getId()), LocalDateTime.now());

        zuruecknahme.zuruecknehmen(List.of("EMAIL:" + fremd.getId()), erika);

        assertThat(gelesenRepository.findEmailIdsByBenutzerId(erikaId)).containsExactly(fremd.getId());
    }

    @Test
    void ohneAnmeldungOderProfilGehtNicht() {
        Authentication geloescht = UsernamePasswordAuthenticationToken.authenticated("geloescht", null, List.of());
        given(frontendUserProfileService.findByUsername("geloescht")).willReturn(Optional.empty());
        assertThatThrownBy(() -> zuruecknahme.zuruecknehmen(List.of("TERMIN:1"), null))
                .isInstanceOf(BenachrichtigungService.NichtAngemeldetException.class);
        assertThatThrownBy(() -> zuruecknahme.zuruecknehmen(List.of("TERMIN:1"), geloescht))
                .isInstanceOf(BenachrichtigungService.NichtAngemeldetException.class);
    }
}
