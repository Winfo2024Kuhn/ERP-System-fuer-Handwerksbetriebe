package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import org.example.email.EmailService;
import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.EmailSignature;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.dto.Projekt.ProjektEmailDto;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.service.mail.SmtpVersandFabrik;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

/** Versand über eine gemockte {@link SmtpVersandFabrik}: kein echter Mail-Server. */
@ExtendWith(MockitoExtension.class)
class LieferantEmailVersandServiceTest {

    @Mock
    EmailRepository emailRepository;
    @Mock
    SmtpVersandFabrik versandFabrik;
    @Mock
    EmailService smtp;
    @Mock
    EmailSignatureService signaturen;
    @Mock
    FrontendUserProfileService profile;
    @TempDir
    Path ablage;

    LieferantEmailVersandService service;

    @BeforeEach
    void setUp() {
        service = new LieferantEmailVersandService(emailRepository, versandFabrik, signaturen, profile,
                ablage.toString());
        when(versandFabrik.ausSystemEinstellungen()).thenReturn(smtp);
        lenient().when(emailRepository.save(any())).thenAnswer(a -> {
            Email email = a.getArgument(0);
            if (email.getId() == null) {
                email.setId(11L);
            }
            return email;
        });
    }

    @Test
    void sendetUndSpeichertMailMitAnhangUndNachrichtenId() throws Exception {
        when(smtp.sendEmailWithMultipleAttachments(eq("info@example.com,max@example.com"), isNull(),
                eq("buero@example.com"), eq("Anfrage"), eq("<p>Hallo</p>"), anyMap(), anyList()))
                .thenReturn("<id-1@example.com>");
        var anhang = new MockMultipartFile("attachments", "../../Angebot<1>.pdf", "application/pdf", new byte[] { 1, 2 });
        var leer = new MockMultipartFile("attachments", "leer.pdf", "application/pdf", new byte[0]);

        var ergebnis = service.sende(lieferant(), dto("Max Mustermann"), new MultipartFile[] { anhang, leer });

        assertThat(ergebnis).hasValueSatisfying(dto -> {
            assertThat(dto.getId()).isEqualTo(11L);
            assertThat(dto.getTo()).isEqualTo("info@example.com,max@example.com");
            assertThat(dto.getDirection()).isEqualTo(EmailDirection.OUT);
        });
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<EmailService.Attachment>> versendet = ArgumentCaptor.forClass(List.class);
        verify(smtp).sendEmailWithMultipleAttachments(any(), any(), any(), any(), any(), anyMap(), versendet.capture());
        assertThat(versendet.getValue()).singleElement()
                .satisfies(a -> assertThat(a.filename()).isEqualTo("Angebot_1_.pdf"));

        var gespeichert = ArgumentCaptor.forClass(Email.class);
        verify(emailRepository, atLeastOnce()).save(gespeichert.capture());
        Email email = gespeichert.getValue();
        assertThat(email.getMessageId()).isEqualTo("<id-1@example.com>");
        // Dieser Weg verschickt ohne Anzeigenamen, also wird auch keiner erfunden.
        assertThat(email.getFromAnzeigename()).isNull();
        assertThat(email.getBody()).contains("Hallo");
        assertThat(email.getAttachments()).singleElement().satisfies(a -> {
            assertThat(a.getOriginalFilename()).isEqualTo("Angebot_1_.pdf");
            assertThat(a.getStoredFilename()).endsWith("_Angebot_1_.pdf");
        });
        try (var dateien = Files.list(ablage.resolve("attachments").resolve("11"))) {
            assertThat(dateien.toList()).singleElement()
                    .satisfies(p -> assertThat(p.getFileName().toString()).endsWith("_Angebot_1_.pdf"));
        }
    }

    @Test
    void geratenerBrowserTypWirdBeimVersandUndBeimSpeichernBereinigt() throws Exception {
        var anhang = new MockMultipartFile("attachments", "Angebot.pdf", "application/x-pdf", new byte[] { 1 });

        service.sende(lieferant(), dto("Max Mustermann"), new MultipartFile[] { anhang });

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<EmailService.Attachment>> versendet = ArgumentCaptor.forClass(List.class);
        verify(smtp).sendEmailWithMultipleAttachments(any(), any(), any(), any(), any(), anyMap(), versendet.capture());
        assertThat(versendet.getValue()).singleElement()
                .satisfies(a -> assertThat(a.mimeType()).isEqualTo("application/pdf"));
        var gespeichert = ArgumentCaptor.forClass(Email.class);
        verify(emailRepository, atLeastOnce()).save(gespeichert.capture());
        assertThat(gespeichert.getValue().getAttachments()).singleElement()
                .satisfies(a -> assertThat(a.getMimeType()).isEqualTo("application/pdf"));
    }

    @Test
    void gescheiterterVersandLiefertLeerUndBehaeltDieAblage() throws Exception {
        when(smtp.sendEmailWithMultipleAttachments(any(), any(), any(), any(), any(), anyMap(), anyList()))
                .thenThrow(new jakarta.mail.MessagingException("Server nicht erreichbar"));

        assertThat(service.sende(lieferant(), dto("Max Mustermann"), null)).isEmpty();
        assertThat(ablage.resolve("attachments")).doesNotExist();
        verify(emailRepository).save(any());
    }

    @Test
    void signaturDesAbsendersWirdEingesetzt() throws Exception {
        var signatur = new EmailSignature();
        when(profile.findById(3L)).thenReturn(Optional.empty());
        when(signaturen.getVersandSignatur(3L, null)).thenReturn(Optional.of(signatur));
        when(signaturen.ensureSignaturePresentOnce("<p>Hallo</p>", signatur, null)).thenReturn("<p>Hallo</p><p>Gruß</p>");
        var dto = dto(null);
        dto.setFrontendUserId(3L);

        service.sende(lieferant(), dto, null);

        verify(smtp).sendEmailWithMultipleAttachments(any(), any(), any(), any(), eq("<p>Hallo</p><p>Gruß</p>"),
                any(), anyList());
    }

    @Test
    void ohneTextUndOhneSignaturLeererInhalt() throws Exception {
        var dto = dto("Max Mustermann");
        dto.setBody(null);

        service.sende(lieferant(), dto, null);

        verify(smtp).sendEmailWithMultipleAttachments(any(), any(), any(), any(), eq(""), anyMap(), anyList());
        verify(signaturen, never()).ensureSignaturePresentOnce(any(), any(), any());
    }

    private static Lieferanten lieferant() {
        var l = new Lieferanten();
        l.setId(7L);
        return l;
    }

    private static ProjektEmailDto dto(String benutzer) {
        var dto = new ProjektEmailDto();
        dto.setSender("buero@example.com");
        dto.setRecipients(List.of("info@example.com", "max@example.com"));
        dto.setSubject("Anfrage");
        dto.setBody("<p>Hallo</p>");
        dto.setBenutzer(benutzer);
        return dto;
    }
}
