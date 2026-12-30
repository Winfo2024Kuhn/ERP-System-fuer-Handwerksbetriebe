package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.service.EmailImportService.Abruf;
import org.example.kalkulationsprogramm.service.mail.PostfachZugang;
import org.example.kalkulationsprogramm.service.mail.PostfachZugangService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.sun.mail.imap.IMAPFolder;

import jakarta.mail.Folder;
import jakarta.mail.FolderClosedException;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Store;

/**
 * Fehler in einem einzelnen Ordner: Das Postfach meldet ihn, alles andere wird trotzdem abgerufen.
 * Postfach 1 hat einen kaputten oder besonderen Eingang, Postfach 2 ist gesund.
 */
class EmailImportOrdnerFehlerTest {

    private static final String GESENDET = EmailImapOrdner.gesendet(false).getFirst();
    private static final String FEHLERTEXT = "Abruf fehlgeschlagen – bitte die Verbindung testen.";

    private final PostfachService postfachService = mock(PostfachService.class);
    private final EmailImportService selbst = mock(EmailImportService.class);
    private final Store store = mock(Store.class);
    private final Store gesunderStore = mock(Store.class);
    private EmailImportService service;

    @BeforeEach
    void vorbereiten() throws Exception {
        PostfachZugangService zugaenge = mock(PostfachZugangService.class);
        service = spy(new EmailImportService(null, null, null, null, null, mock(SystemSettingsService.class), null,
                mock(BounceErkennungService.class), null, zugaenge, postfachService, null, null, null, null, null));
        service.setSelf(selbst);
        when(zugaenge.abrufbarePostfaecher()).thenReturn(List.of(zugang(1L), zugang(2L)));
        when(selbst.importMessage(any(), any(), any(), any())).thenReturn(true);
        doReturn(store).when(service).verbinde(argThat(z -> z != null && z.postfachId() == 1L));
        doReturn(gesunderStore).when(service).verbinde(argThat(z -> z != null && z.postfachId() == 2L));
        for (Store s : List.of(store, gesunderStore)) {
            IMAPFolder fehlt = mock(IMAPFolder.class);
            when(s.getFolder(anyString())).thenReturn(fehlt);
        }
        ordner(gesunderStore, "INBOX", 1);
    }

    private static PostfachZugang zugang(Long id) {
        return new PostfachZugang(id, "p" + id + "@example.com", null, "p" + id + "@example.com", "pw",
                "smtp.example.com", 465, "imap.example.com", 993, false);
    }

    private static IMAPFolder ordner(Store store, String name, int mails) throws MessagingException {
        IMAPFolder ordner = mock(IMAPFolder.class);
        Message[] nachrichten = new Message[mails];
        for (int i = 0; i < mails; i++) {
            nachrichten[i] = mock(Message.class);
            when(ordner.getUID(nachrichten[i])).thenReturn(i + 1L);
        }
        when(ordner.exists()).thenReturn(true);
        when(ordner.getType()).thenReturn(Folder.HOLDS_MESSAGES);
        when(ordner.isOpen()).thenReturn(true);
        when(ordner.getMessages()).thenReturn(nachrichten);
        when(store.getFolder(name)).thenReturn(ordner);
        return ordner;
    }

    @Test
    @DisplayName("Vorhandener Ordner lässt sich nicht öffnen: Postfach mit Fehler, Gesendet und Postfach 2 laufen weiter")
    void ordnerNichtLesbar() throws Exception {
        IMAPFolder eingang = ordner(store, "INBOX", 1);
        doThrow(new MessagingException("NO SELECT failed")).when(eingang).open(Folder.READ_ONLY);
        ordner(store, GESENDET, 2);

        assertThat(service.rufeAb()).isEqualTo(new Abruf(2, 1, 3));

        verify(postfachService).merkeAbruf(1L, FEHLERTEXT);
        verify(postfachService, never()).merkeAbruf(1L, null);
        verify(postfachService).merkeAbruf(2L, null);
    }

    @Test
    @DisplayName("Verbindung bricht mitten im Ordner ab: Fehler, die schon importierte Mail zählt")
    void abbruchMittenImOrdner() throws Exception {
        IMAPFolder eingang = ordner(store, "INBOX", 3);
        when(selbst.importMessage(any(), eq(eingang), eq(EmailDirection.IN), eq(1L)))
                .thenReturn(true).thenThrow(new FolderClosedException(eingang, "getrennt"));
        doThrow(new IllegalStateException("Folder is not open")).when(eingang).close(false);
        doThrow(new MessagingException("schon getrennt")).when(store).close();

        assertThat(service.rufeAb()).isEqualTo(new Abruf(2, 1, 2));

        verify(postfachService).merkeAbruf(1L, FEHLERTEXT);
    }

    @Test
    @DisplayName("Fehlende Ordner und reine Oberordner ohne Mails sind kein Fehler")
    void fehlenderOrdner() throws Exception {
        IMAPFolder oberordner = ordner(store, GESENDET, 0);
        when(oberordner.getType()).thenReturn(Folder.HOLDS_FOLDERS);
        doThrow(new MessagingException("NO SELECT failed")).when(oberordner).open(Folder.READ_ONLY);

        assertThat(service.rufeAb()).isEqualTo(new Abruf(2, 0, 1));

        verify(postfachService).merkeAbruf(1L, null);
    }

    @Test
    @DisplayName("Eine einzelne kaputte Mail ist kein Postfach-Fehler")
    void kaputteMail() throws Exception {
        IMAPFolder eingang = ordner(store, "INBOX", 2);
        when(selbst.importMessage(any(), eq(eingang), eq(EmailDirection.IN), eq(1L)))
                .thenThrow(new IllegalArgumentException("unlesbar")).thenReturn(true);

        assertThat(service.rufeAb()).isEqualTo(new Abruf(2, 0, 2));

        verify(postfachService).merkeAbruf(1L, null);
    }
}
