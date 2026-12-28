package org.example.kalkulationsprogramm.service.anfragezugang;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.AnfrageZugangMail;
import org.example.kalkulationsprogramm.repository.AnfrageZugangMailRepository;
import org.example.kalkulationsprogramm.service.mail.AnfrageMailVersand;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class WartendeZugangMailsTest {

    private static final Instant JETZT = Instant.parse("2026-12-28T10:00:00Z");
    private static final AnfrageMailVersand.Mail MAIL = new AnfrageMailVersand.Mail("max@example.com", "Neu", "<p>Neu</p>");

    private final AnfrageZugangMailRepository repository = mock(AnfrageZugangMailRepository.class);
    private final WartendeZugangMails wartende = new WartendeZugangMails(repository, Clock.fixed(JETZT, ZoneOffset.UTC));

    private AnfrageZugangMail eintrag(Instant naechster, int versuche) {
        AnfrageZugangMail eintrag = new AnfrageZugangMail();
        eintrag.setId(1L);
        eintrag.setEmail("Max@example.com");
        eintrag.setNaechsterVersuch(naechster);
        eintrag.setVersuche(versuche);
        given(repository.findById(1L)).willReturn(Optional.of(eintrag));
        return eintrag;
    }

    @Test
    void merktSichMailMitZeitpunkt() {
        wartende.merke(42L, 9L, MAIL, Duration.ofMinutes(5));

        ArgumentCaptor<AnfrageZugangMail> neu = ArgumentCaptor.forClass(AnfrageZugangMail.class);
        verify(repository).save(neu.capture());
        assertThat(neu.getValue().getAnfrageId()).isEqualTo(42L);
        assertThat(neu.getValue().getMitarbeiterId()).isEqualTo(9L);
        assertThat(neu.getValue().getEmail()).isEqualTo("max@example.com");
        assertThat(neu.getValue().getBetreff()).isEqualTo("Neu");
        assertThat(neu.getValue().getHtml()).isEqualTo("<p>Neu</p>");
        assertThat(neu.getValue().getNaechsterVersuch()).isEqualTo(JETZT.plusSeconds(300));
    }

    /** Neue Zeile statt geänderter: Die ID steht für genau eine Mail (siehe ZugangMailZeitgeber). */
    @Test
    void ersetztDieSchonWartendeDurchEineNeueZeile() {
        wartende.merke(42L, 9L, MAIL, Duration.ofMinutes(5));

        var reihenfolge = inOrder(repository);
        reihenfolge.verify(repository).loesche(42L, "max@example.com");
        reihenfolge.verify(repository).save(any());
    }

    @Test
    void geplantJeKleingeschriebenerAdresse() {
        AnfrageZugangMail eintrag = eintrag(JETZT, 0);
        given(repository.findByAnfrageId(42L)).willReturn(List.of(eintrag));

        assertThat(wartende.geplant(42L)).isEqualTo(Map.of("max@example.com", JETZT));
    }

    @Test
    void versuchZaehltUndMerktDenNaechstenInFuenfMinutenVor() {
        eintrag(JETZT, 0);

        var versuch = wartende.beginneVersuch(1L).orElseThrow();

        assertThat(versuch.sendbar()).isTrue();
        assertThat(versuch.istLetzter()).isFalse();
        assertThat(versuch.mail().getVersuche()).isEqualTo(1);
        assertThat(versuch.mail().getNaechsterVersuch()).isEqualTo(JETZT.plusSeconds(300));
    }

    @Test
    void derDritteIstDerLetzteUndDanachWirdNichtMehrGesendet() {
        eintrag(JETZT, 2);
        var dritter = wartende.beginneVersuch(1L).orElseThrow();
        assertThat(dritter.sendbar()).isTrue();
        assertThat(dritter.istLetzter()).isTrue();

        // Abgebrochen mitten im dritten Versuch: nur noch aufgeben.
        eintrag(JETZT, 3);
        var danach = wartende.beginneVersuch(1L).orElseThrow();
        assertThat(danach.sendbar()).isFalse();
        assertThat(danach.istLetzter()).isTrue();
    }

    @Test
    void nachUeberEinemTagWirdNichtMehrGesendet() {
        eintrag(JETZT.minus(Duration.ofHours(23)), 0);
        assertThat(wartende.beginneVersuch(1L).orElseThrow().sendbar()).isTrue();

        eintrag(JETZT.minus(Duration.ofHours(24)), 0);
        assertThat(wartende.beginneVersuch(1L).orElseThrow().sendbar()).isFalse();
    }

    @Test
    void geloeschteOderVerschobeneMailBeginntKeinenVersuch() {
        assertThat(wartende.beginneVersuch(1L)).isEmpty();

        AnfrageZugangMail verschoben = eintrag(JETZT.plusSeconds(1), 0);
        assertThat(wartende.beginneVersuch(1L)).isEmpty();
        assertThat(verschoben.getVersuche()).isZero();
    }
}
