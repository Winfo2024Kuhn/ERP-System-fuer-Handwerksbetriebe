package org.example.kalkulationsprogramm.service.mail.liste;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailOrdner;
import org.example.kalkulationsprogramm.dto.Email.UnifiedEmailDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.FristOrdnerAbfragen;
import org.example.kalkulationsprogramm.repository.FristOrdnerAbfragen.Leser;
import org.example.kalkulationsprogramm.service.EmailGelesenService;
import org.example.kalkulationsprogramm.service.GelesenStand;
import org.example.kalkulationsprogramm.service.PostfachSichtbarkeit;
import org.example.kalkulationsprogramm.service.PostfachSichtbarkeitService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

/** Spam, Newsletter, Papierkorb: eine Frist für Liste, Zähler und „alle gelesen“. */
@ExtendWith(MockitoExtension.class)
class FristOrdnerTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Berlin");
    private static final LocalDateTime JETZT = LocalDateTime.of(2026, 12, 13, 10, 0);
    private static final LocalDateTime AB = JETZT.minusDays(30);
    private static final Authentication MAX = UsernamePasswordAuthenticationToken.authenticated("max", null, List.of());

    @Mock private FristOrdnerAbfragen abfragen;
    @Mock private PostfachSichtbarkeitService postfachSichtbarkeitService;
    @Mock private EmailGelesenService emailGelesenService;
    @Mock private EmailListenDtoMapper mapper;

    private FristOrdner fristOrdner;

    @BeforeEach
    void aufbauen() {
        Clock clock = Clock.fixed(JETZT.atZone(ZONE).toInstant(), ZONE);
        fristOrdner = new FristOrdner(abfragen, postfachSichtbarkeitService, emailGelesenService, mapper, clock);
    }

    @Test
    void fristIst30Tage() {
        assertThat(FristOrdner.SICHTBAR_TAGE).isEqualTo(30);
        assertThat(fristOrdner.ab()).isEqualTo(AB);
    }

    @Test
    void seiteFragtMitFristSichtbarkeitUndBenutzerUndMapptMitGelesenStand() {
        maxSiehtPostfach7();
        GelesenStand gelesen = new GelesenStand(Set.of(1L), true);
        given(emailGelesenService.fuer(MAX)).willReturn(gelesen);
        Email mail = new Email();
        given(abfragen.seite(EmailOrdner.SPAM, AB, new Leser(5L, Set.of(7L)), true, 20, 50)).willReturn(List.of(mail));
        UnifiedEmailDto dto = new UnifiedEmailDto();
        given(mapper.listenDto(mail, gelesen)).willReturn(dto);

        assertThat(fristOrdner.seite(EmailOrdner.SPAM, 20, 50, true, MAX)).containsExactly(dto);
    }

    @Test
    void limitWirdAuf200Begrenzt() {
        adminSiehtAlles();
        given(emailGelesenService.fuer(MAX)).willReturn(GelesenStand.GEMEINSAM);

        fristOrdner.seite(EmailOrdner.TRASH, 0, 100_000, false, MAX);

        verify(abfragen).seite(EmailOrdner.TRASH, AB, new Leser(null, null), false, 0, FristOrdner.MAX_LIMIT);
        assertThat(FristOrdner.MAX_LIMIT).isEqualTo(200);
    }

    @ParameterizedTest
    @CsvSource({ "-1, 100", "0, 0", "0, -5", "-2147483648, 1" })
    void ungueltigeWerteSind400(int offset, int limit) {
        assertThatThrownBy(() -> fristOrdner.seite(EmailOrdner.SPAM, offset, limit, false, MAX))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessageNotContaining(String.valueOf(offset));
        verifyNoInteractions(abfragen);
    }

    @Test
    void ordnerOhneFristIstKeinFristOrdner() {
        assertThatThrownBy(() -> fristOrdner.seite(EmailOrdner.INBOX, 0, 10, false, MAX))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void zaehlerFuerAlleDreiOrdnerMitDerselbenFrist() {
        adminSiehtAlles();
        given(abfragen.zaehle(any(), eq(AB), eq(new Leser(null, null)), anyBoolean())).willAnswer(inv -> {
            EmailOrdner ordner = inv.getArgument(0);
            boolean ungelesen = inv.getArgument(3);
            return (long) (ordner.ordinal() * 10 + (ungelesen ? 1 : 0));
        });

        Map<EmailOrdner, FristOrdner.Zaehler> zaehler = fristOrdner.zaehler(MAX);

        assertThat(zaehler).containsOnlyKeys(EmailOrdner.SPAM, EmailOrdner.NEWSLETTER, EmailOrdner.TRASH);
        assertThat(zaehler.get(EmailOrdner.SPAM)).isEqualTo(
                new FristOrdner.Zaehler(EmailOrdner.SPAM.ordinal() * 10L, EmailOrdner.SPAM.ordinal() * 10L + 1));
    }

    @Test
    void alleAlsGelesenNurDieUngelesenenInnerhalbDerFrist() {
        maxSiehtPostfach7();
        Email a = new Email();
        Email b = new Email();
        given(abfragen.alleUngelesenen(EmailOrdner.NEWSLETTER, AB, new Leser(5L, Set.of(7L)))).willReturn(List.of(a, b));
        given(emailGelesenService.alsGelesenMarkieren(MAX, List.of(a, b))).willReturn(List.of(a, b));

        assertThat(fristOrdner.alleAlsGelesen(EmailOrdner.NEWSLETTER, MAX)).isEqualTo(2);
    }

    @Test
    void ohneAnmeldungGemeinsamesFeld() {
        given(postfachSichtbarkeitService.fuer(null)).willReturn(new PostfachSichtbarkeit(false, Set.of()));
        given(emailGelesenService.benutzerIdFuer(null)).willReturn(Optional.empty());
        given(abfragen.zaehle(any(), any(), any(), anyBoolean())).willReturn(0L);

        fristOrdner.zaehler(null);

        verify(abfragen).zaehle(EmailOrdner.SPAM, AB, new Leser(null, Set.of()), false);
    }

    private void maxSiehtPostfach7() {
        given(postfachSichtbarkeitService.fuer(MAX)).willReturn(new PostfachSichtbarkeit(false, Set.of(7L)));
        given(emailGelesenService.benutzerIdFuer(MAX)).willReturn(Optional.of(5L));
    }

    private void adminSiehtAlles() {
        given(postfachSichtbarkeitService.fuer(MAX)).willReturn(PostfachSichtbarkeit.ALLES);
        given(emailGelesenService.benutzerIdFuer(MAX)).willReturn(Optional.empty());
    }
}
