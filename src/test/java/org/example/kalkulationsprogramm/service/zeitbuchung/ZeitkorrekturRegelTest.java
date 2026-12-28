package org.example.kalkulationsprogramm.service.zeitbuchung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.example.kalkulationsprogramm.service.ZeiterfassungEinstellungService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.web.server.ResponseStatusException;

/** Wer darf am PC Zeiten welcher Tage ändern? „Heute“ ist der Tag in Deutschland, auch bei UTC-Uhr. */
@ExtendWith(MockitoExtension.class)
class ZeitkorrekturRegelTest {

    private static final LocalDate HEUTE = LocalDate.of(2026, 12, 28);

    @Mock private ZeiterfassungEinstellungService einstellungen;

    private ZeitkorrekturRegel regel(String utc) {
        return new ZeitkorrekturRegel(einstellungen, Clock.fixed(Instant.parse(utc), ZoneOffset.UTC));
    }

    private static Authentication angemeldet(String rolle) {
        return UsernamePasswordAuthenticationToken.authenticated("max", null, AuthorityUtils.createAuthorityList(rolle));
    }

    @ParameterizedTest
    @CsvSource({ "2026-12-27T22:59:59Z,2026-12-27", "2026-12-27T23:00:00Z,2026-12-28", "2026-12-27T23:30:00Z,2026-12-28",
            "2026-07-01T21:59:59Z,2026-07-01", "2026-07-01T22:00:00Z,2026-07-02", "2026-12-31T23:30:00Z,2027-01-01" })
    void heuteIstDerTagInDeutschland(String utc, LocalDate erwartet) {
        assertThat(regel(utc).fuer(angemeldet("ROLE_USER")).heute()).isEqualTo(erwartet);
    }

    @ParameterizedTest
    @CsvSource({ "ROLE_USER,false,true", "ROLE_USER,true,false", "ROLE_ADMIN,false,false", "ROLE_ADMIN,true,false" })
    void nurHeuteGiltOhneAdminRolleUndOhneFreigabe(String rolle, boolean erlaubt, boolean nurHeute) {
        org.mockito.Mockito.lenient().when(einstellungen.nachtraeglicheKorrekturErlaubt()).thenReturn(erlaubt);
        assertThat(regel("2026-12-28T10:00:00Z").fuer(angemeldet(rolle)).nurHeute()).isEqualTo(nurHeute);
    }

    @Test
    void ohneAnmeldungGiltDieStrengeRegel() {
        given(einstellungen.nachtraeglicheKorrekturErlaubt()).willReturn(false);
        assertThat(regel("2026-12-28T10:00:00Z").fuer(null).nurHeute()).isTrue();
    }

    // ==================== Prüfung der Zeitpunkte ====================

    private static final ZeitkorrekturRecht NUR_HEUTE = new ZeitkorrekturRecht(HEUTE, true);

    private static void abgelehnt(ThrowingCallable aufruf) {
        assertThatThrownBy(aufruf).isInstanceOfSatisfying(ResponseStatusException.class, e -> {
            assertThat(e.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
            assertThat(e.getReason()).isEqualTo("Zeiten für andere Tage als heute kann nur ein Admin ändern. "
                    + "Bitte melde dich bei einem Admin.");
        });
    }

    @Test
    @DisplayName("Der ganze heutige Tag ist erlaubt, von 0:00 bis 23:59:59")
    void heuteErlaubt() {
        LocalDateTime beginn = HEUTE.atStartOfDay();
        assertThatCode(() -> NUR_HEUTE.pruefe(beginn, HEUTE.atTime(23, 59, 59))).doesNotThrowAnyException();
        assertThatCode(() -> NUR_HEUTE.pruefe(beginn, null)).doesNotThrowAnyException();
    }

    @Test
    void andereTageUndFehlenderBeginnWerdenAbgelehnt() {
        LocalDateTime acht = HEUTE.atTime(8, 0);
        abgelehnt(() -> NUR_HEUTE.pruefe(acht.minusDays(1), null));
        abgelehnt(() -> NUR_HEUTE.pruefe(acht.plusDays(1), null));
        abgelehnt(() -> NUR_HEUTE.pruefe(HEUTE.atStartOfDay().minusSeconds(1), acht));
        abgelehnt(() -> NUR_HEUTE.pruefe(acht, HEUTE.plusDays(1).atStartOfDay()));
        abgelehnt(() -> NUR_HEUTE.pruefe(null, null));
    }

    @Test
    void ohneTagesgrenzeIstAllesErlaubt() {
        ZeitkorrekturRecht frei = new ZeitkorrekturRecht(HEUTE, false);
        assertThatCode(() -> frei.pruefe(HEUTE.minusYears(1).atTime(8, 0), HEUTE.plusDays(3).atTime(9, 0)))
                .doesNotThrowAnyException();
        assertThatCode(() -> frei.pruefe(null, null)).doesNotThrowAnyException();
    }
}
