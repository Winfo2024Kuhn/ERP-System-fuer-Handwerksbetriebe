package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailAbsender;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.repository.EmailAbsenderRepository;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.sun.mail.imap.IMAPFolder;

import jakarta.mail.Address;
import jakarta.mail.Message;
import jakarta.mail.internet.InternetAddress;

/** Bekannte Mail in einem weiteren Postfach: Zuordnung ergänzen und Abwesenheitsnotiz. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EmailPostfachErgaenzungTest {

    private static final String MESSAGE_ID = "<doppelt@example.org>";

    @Mock private EmailRepository emailRepository;
    @Mock private EmailAbsenderRepository emailAbsenderRepository;
    @Mock private OutOfOfficeResponder outOfOfficeResponder;

    private EmailPostfachErgaenzung ergaenzung;
    private final IMAPFolder ordner = mock(IMAPFolder.class);
    private final Message msg = mock(Message.class);
    private Email vorhanden;

    @BeforeEach
    void aufbauen() throws Exception {
        ergaenzung = new EmailPostfachErgaenzung(emailRepository, emailAbsenderRepository, outOfOfficeResponder);
        when(ordner.getFullName()).thenReturn("INBOX");
        when(ordner.getUID(msg)).thenReturn(42L);
        when(msg.getFrom()).thenReturn(new Address[] { new InternetAddress("max.mustermann@kunde.example") });
        when(msg.getSubject()).thenReturn("Anfrage Carport");
        when(msg.getHeader("Precedence")).thenReturn(new String[] { "bulk" });

        vorhanden = new Email();
        vorhanden.setId(11L);
        vorhanden.setDirection(EmailDirection.IN);
        vorhanden.setFromAddress("max.mustermann@kunde.example");
        vorhanden.setSubject("Anfrage Carport");
        when(emailRepository.findByMessageId(MESSAGE_ID)).thenReturn(Optional.of(vorhanden));
        EmailAbsender postfach = new EmailAbsender();
        postfach.setId(5L);
        when(emailAbsenderRepository.getReferenceById(5L)).thenReturn(postfach);
    }

    @Test
    @DisplayName("Ergänzt das Postfach und gibt Kopfzeilen für den Schleifenschutz an die Abwesenheitsnotiz")
    void ergaenztUndAntwortet() throws Exception {
        ergaenzung.ergaenze(MESSAGE_ID, 5L, ordner, msg, EmailDirection.IN);

        assertThat(vorhanden.getPostfachZuordnungen()).singleElement()
                .satisfies(z -> assertThat(z.getImapUid()).isEqualTo(42L));
        verify(emailRepository).save(vorhanden);
        verify(outOfOfficeResponder).handleIncomingEmail(argThat(m -> Long.valueOf(5L).equals(m.postfachId())
                && "max.mustermann@kunde.example".equals(m.fromAddress())
                && "bulk".equals(m.precedenceHeader())));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(value = org.example.kalkulationsprogramm.service.einordnung.EinordnungKategorie.class,
            names = { "SPAM", "NEWSLETTER" })
    @DisplayName("Spam und Newsletter bekommen auch im weiteren Postfach keine Abwesenheitsnotiz")
    void spamUndNewsletterOhneAbwesenheitsnotiz(
            org.example.kalkulationsprogramm.service.einordnung.EinordnungKategorie kategorie) throws Exception {
        org.example.kalkulationsprogramm.service.einordnung.EinordnungTestHilfe.setzeKategorie(vorhanden, kategorie);

        ergaenzung.ergaenze(MESSAGE_ID, 5L, ordner, msg, EmailDirection.IN);

        verify(emailRepository).save(vorhanden);
        verify(outOfOfficeResponder, org.mockito.Mockito.never()).handleIncomingEmail(any());
    }

    @Test
    @DisplayName("Fehler der Abwesenheitsnotiz bricht nicht ab")
    void responderFehlerWirdGeschluckt() throws Exception {
        doThrow(new IllegalStateException("SMTP weg")).when(outOfOfficeResponder).handleIncomingEmail(any());

        ergaenzung.ergaenze(MESSAGE_ID, 5L, ordner, msg, EmailDirection.IN);

        verify(emailRepository).save(vorhanden);
    }

    @Test
    @DisplayName("Ohne Postfach passiert nichts")
    void ohnePostfach() throws Exception {
        ergaenzung.ergaenze(MESSAGE_ID, null, ordner, msg, EmailDirection.IN);

        verify(emailRepository, never()).findByMessageId(any());
    }

    @Test
    @DisplayName("Anderer Betreff: keine Zuordnung, keine Notiz")
    void andererBetreff() throws Exception {
        when(msg.getSubject()).thenReturn("Rechnung");

        ergaenzung.ergaenze(MESSAGE_ID, 5L, ordner, msg, EmailDirection.IN);

        verify(emailRepository, never()).save(any());
        verify(outOfOfficeResponder, never()).handleIncomingEmail(any());
    }
}
