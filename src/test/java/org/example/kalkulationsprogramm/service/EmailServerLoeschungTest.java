package org.example.kalkulationsprogramm.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailAbsender;
import org.example.kalkulationsprogramm.domain.EmailPostfachZuordnung;
import org.example.kalkulationsprogramm.repository.EmailPostfachZuordnungRepository;
import org.example.kalkulationsprogramm.service.mail.PostfachZugang;
import org.example.kalkulationsprogramm.service.mail.PostfachZugangService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Endgültiges Löschen auf dem Mail-Server je Postfach. Ohne echten Mail-Server. */
@ExtendWith(MockitoExtension.class)
class EmailServerLoeschungTest {

    @Mock private EmailPostfachZuordnungRepository emailPostfachZuordnungRepository;
    @Mock private SystemSettingsService systemSettingsService;
    @Mock private PostfachZugangService postfachZugangService;

    @InjectMocks private EmailServerLoeschung loeschung;

    /** Port 1 auf localhost: Verbindung wird sofort abgewiesen, kein Netz nötig. */
    private static PostfachZugang unerreichbar(Long id, boolean haupt) {
        return new PostfachZugang(id, "p" + id + "@example.com", null, "p" + id + "@example.com", "pw",
                "127.0.0.1", 1, "127.0.0.1", 1, haupt);
    }

    private Email mail() {
        Email email = new Email();
        email.setId(9L);
        email.setMessageId("<loeschen@example.org>");
        email.setImapFolder("INBOX");
        email.setImapUid(3L);
        return email;
    }

    @Test
    void ohneMessageIdNichts() {
        Email email = mail();
        email.setMessageId(null);

        loeschung.deleteEmailFromServer(email);

        verify(emailPostfachZuordnungRepository, never()).findByEmailId(any());
    }

    @Test
    void alteMailOhnePostfachWieBisherImHauptkonto() {
        when(emailPostfachZuordnungRepository.findByEmailId(9L)).thenReturn(List.of());
        when(systemSettingsService.getStandardImapZugang())
                .thenReturn(new SystemSettingsService.ImapZugang("", 993, "", ""));

        loeschung.deleteEmailFromServer(mail());

        verify(systemSettingsService).getStandardImapZugang();
    }

    @Test
    void postfachOhneZugangWirdUebersprungenAndereVersucht() {
        EmailAbsender ohne = new EmailAbsender();
        ohne.setId(1L);
        EmailAbsender mit = new EmailAbsender();
        mit.setId(2L);
        EmailPostfachZuordnung z1 = new EmailPostfachZuordnung();
        z1.setPostfach(ohne);
        EmailPostfachZuordnung z2 = new EmailPostfachZuordnung();
        z2.setPostfach(mit);
        z2.setImapOrdner("INBOX");
        z2.setImapUid(4L);
        when(emailPostfachZuordnungRepository.findByEmailId(9L)).thenReturn(List.of(z1, z2));
        when(postfachZugangService.zugangVon(ohne)).thenReturn(new PostfachZugang(1L, "a@example.com", null,
                "a@example.com", null, null, 465, null, 993, true));
        when(postfachZugangService.zugangVon(mit)).thenReturn(unerreichbar(2L, false));

        loeschung.deleteEmailFromServer(mail());

        verify(postfachZugangService).zugangVon(mit);
        verify(systemSettingsService, never()).getStandardImapZugang();
    }

    @Test
    void zuordnungOhneOrdnerNimmtDenDerMail() {
        EmailAbsender mit = new EmailAbsender();
        mit.setId(2L);
        EmailPostfachZuordnung z = new EmailPostfachZuordnung();
        z.setPostfach(mit);
        when(emailPostfachZuordnungRepository.findByEmailId(9L)).thenReturn(List.of(z));
        when(postfachZugangService.zugangVon(mit)).thenReturn(unerreichbar(2L, true));

        loeschung.deleteEmailFromServer(mail());

        verify(postfachZugangService).zugangVon(mit);
    }
}
