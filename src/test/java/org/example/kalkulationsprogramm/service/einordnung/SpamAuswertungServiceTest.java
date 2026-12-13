package org.example.kalkulationsprogramm.service.einordnung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

import org.example.kalkulationsprogramm.dto.Email.SpamAuswertungDto;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.repository.SpamUrteilRepository;
import org.example.kalkulationsprogramm.service.einordnung.SpamUrteil.SpamUrteilArt;
import org.example.kalkulationsprogramm.service.einordnung.SpamUrteil.UrteilQuelle;
import org.example.kalkulationsprogramm.service.ki.KiFunktion;
import org.example.kalkulationsprogramm.service.ki.KiTagesgrenze;
import org.junit.jupiter.api.Test;

/** Spam-Auswertung: nur Zahlen, Zeitraum in deutschen Kalendertagen, heute eingeschlossen. */
class SpamAuswertungServiceTest {

    private final EmailRepository emails = mock(EmailRepository.class);
    private final SpamUrteilRepository urteile = mock(SpamUrteilRepository.class);
    private final KiTagesgrenze tagesgrenze = mock(KiTagesgrenze.class);
    private final Clock uhr = Clock.fixed(Instant.parse("2026-12-13T10:00:00Z"), ZoneId.of("Europe/Berlin"));
    private final SpamAuswertungService service = new SpamAuswertungService(emails, urteile, tagesgrenze, uhr);

    @Test
    void zaehltDieLetzten30Tage() {
        LocalDateTime ab = LocalDateTime.of(2026, 11, 14, 0, 0);
        when(urteile.zaehleAb(UrteilQuelle.HAND, SpamUrteilArt.SPAM, ab)).thenReturn(4L);
        when(urteile.zaehleAb(UrteilQuelle.HAND, SpamUrteilArt.KEIN_SPAM, ab)).thenReturn(2L);
        when(emails.zaehleAutomatischSpamAb(ab)).thenReturn(57L);
        when(tagesgrenze.verbrauchDerLetztenTage(KiFunktion.SPAM_PRUEFUNG, 30)).thenReturn(11L);
        when(emails.zaehleVielleichtSpamOffen()).thenReturn(3L);

        assertThat(service.auswerten(30)).isEqualTo(new SpamAuswertungDto(30, 4, 2, 57, 11, 3));
    }

    @Test
    void einTagHeisstNurHeute() {
        LocalDateTime heute = LocalDateTime.of(2026, 12, 13, 0, 0);
        when(urteile.zaehleAb(UrteilQuelle.HAND, SpamUrteilArt.SPAM, heute)).thenReturn(1L);

        assertThat(service.auswerten(1).istSpamVonHand()).isEqualTo(1);
    }

    @Test
    void zeitraumAusserhalbWirdAbgewiesen() {
        for (int tage : new int[] { 0, -1, 366, Integer.MAX_VALUE }) {
            assertThatThrownBy(() -> service.auswerten(tage))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Bitte einen Zeitraum zwischen 1 und 365 Tagen wählen.");
        }
        verifyNoInteractions(emails, urteile, tagesgrenze);
    }
}
