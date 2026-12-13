package org.example.kalkulationsprogramm.service.einordnung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import java.time.LocalDateTime;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.service.einordnung.OrdnerVerschiebung.Ziel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OrdnerVerschiebungTest {

    private static final String NUTZER = "max.mustermann";

    @Mock private EinordnungService kern;

    private OrdnerVerschiebung verschiebung;

    @BeforeEach
    void setUp() {
        verschiebung = new OrdnerVerschiebung(kern);
    }

    private static Email mail(EinordnungKategorie kategorie) {
        Email email = new Email();
        if (kategorie != null) {
            email.getEinordnung().setze(kategorie, EinordnungQuelle.AUTOMATISCH, "ALT", null,
                    LocalDateTime.of(2026, 12, 1, 8, 0));
        }
        return email;
    }

    @Test
    void zielWorteDerOberflaeche() {
        assertThat(Ziel.von("inbox")).contains(Ziel.INBOX);
        assertThat(Ziel.von("trash")).contains(Ziel.TRASH);
        assertThat(Ziel.von("spam")).contains(Ziel.SPAM);
        assertThat(Ziel.von("newsletter")).contains(Ziel.NEWSLETTER);
        assertThat(Ziel.von("INBOX")).isEmpty();
        assertThat(Ziel.von("'; DROP TABLE email; --")).isEmpty();
        assertThat(Ziel.von(null)).isEmpty();
    }

    @Test
    void zugeordneteMailsWerdenBeimVerschiebenNachSpamStillUebergangen() {
        Email frei = mail(EinordnungKategorie.POSTEINGANG);
        Email projektMail = mail(EinordnungKategorie.POSTEINGANG);
        projektMail.assignToProjekt(new org.example.kalkulationsprogramm.domain.Projekt());
        projektMail.setDeletedAt(LocalDateTime.of(2026, 12, 10, 9, 0));

        int verschoben = verschiebung.verschiebe(List.of(frei, projektMail), Ziel.SPAM, NUTZER);

        assertThat(verschoben).as("nur die freie Mail zählt").isEqualTo(1);
        verify(kern).entscheideVonHand(frei, HandEntscheidung.SPAM, NUTZER);
        verify(kern, never()).entscheideVonHand(projektMail, HandEntscheidung.SPAM, NUTZER);
        verify(kern, never()).stelleWiederHer(projektMail);
    }

    @Test
    void spamInDenPosteingangIstKeinSpam() {
        Email spam = mail(EinordnungKategorie.SPAM);

        int verschoben = verschiebung.verschiebe(List.of(spam), Ziel.INBOX, NUTZER);

        assertThat(verschoben).isEqualTo(1);
        verify(kern).entscheideVonHand(spam, HandEntscheidung.KEIN_SPAM, NUTZER);
        verify(kern, never()).stelleWiederHer(any());
    }

    @Test
    void newsletterInDenPosteingangIstKeinNewsletter() {
        Email newsletter = mail(EinordnungKategorie.NEWSLETTER);

        verschiebung.verschiebe(List.of(newsletter), Ziel.INBOX, NUTZER);

        verify(kern).entscheideVonHand(newsletter, HandEntscheidung.KEIN_NEWSLETTER, NUTZER);
    }

    @Test
    void geloeschteMailAusDemPosteingangKommtNurZurueck() {
        Email geloescht = mail(EinordnungKategorie.POSTEINGANG);
        geloescht.setDeletedAt(LocalDateTime.of(2026, 12, 10, 9, 0));

        verschiebung.verschiebe(List.of(geloescht), Ziel.INBOX, NUTZER);

        verify(kern).stelleWiederHer(geloescht);
        verifyNoMoreInteractions(kern);
    }

    @Test
    void nachSpamHoltZurueckUndEntscheidetVonHand() {
        Email email = mail(EinordnungKategorie.POSTEINGANG);

        verschiebung.verschiebe(List.of(email), Ziel.SPAM, NUTZER);

        InOrder reihenfolge = inOrder(kern);
        reihenfolge.verify(kern).stelleWiederHer(email);
        reihenfolge.verify(kern).entscheideVonHand(email, HandEntscheidung.SPAM, NUTZER);
    }

    @Test
    void nachNewsletterEntscheidetVonHand() {
        Email email = mail(EinordnungKategorie.POSTEINGANG);

        verschiebung.verschiebe(List.of(email), Ziel.NEWSLETTER, NUTZER);

        verify(kern).entscheideVonHand(email, HandEntscheidung.NEWSLETTER, NUTZER);
    }

    @Test
    void papierkorbLoeschtNurWeich() {
        Email a = mail(EinordnungKategorie.SPAM);
        Email b = mail(null);

        int verschoben = verschiebung.verschiebe(List.of(a, b), Ziel.TRASH, NUTZER);

        assertThat(verschoben).isEqualTo(2);
        verify(kern).loesche(a);
        verify(kern).loesche(b);
        verifyNoMoreInteractions(kern);
    }
}
