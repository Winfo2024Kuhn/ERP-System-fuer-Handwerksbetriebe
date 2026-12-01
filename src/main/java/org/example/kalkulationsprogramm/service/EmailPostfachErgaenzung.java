package org.example.kalkulationsprogramm.service;

import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.repository.EmailAbsenderRepository;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.springframework.stereotype.Component;

import com.sun.mail.imap.IMAPFolder;

import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Eine schon gespeicherte Mail taucht in einem weiteren Postfach auf (an info@ und max@ zugleich,
 * oder die eigene Gesendet-Kopie): Nur die Postfach-Zuordnung wird ergänzt – wenn Absender und
 * Betreff passen ({@link EmailWiedererkennung}) – und eine dort geltende Abwesenheitsnotiz
 * antwortet. Läuft in der Import-Transaktion von {@link EmailImportService}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EmailPostfachErgaenzung {

    private final EmailRepository emailRepository;
    private final EmailAbsenderRepository emailAbsenderRepository;
    private final OutOfOfficeResponder outOfOfficeResponder;

    /**
     * Bekannte Mail in einem weiteren Postfach gefunden (gleichzeitig an info@ und max@,
     * oder die eigene Gesendet-Kopie): nur die Zuordnung ergänzen, Inhalt bleibt unangetastet.
     *
     * <p>Schutz: Die Message-ID allein reicht nicht. Sonst könnte ein Externer eine fremde
     * Message-ID an ein anderes Postfach schicken und die Original-Mail dort sichtbar machen.
     * Ergänzt wird nur, wenn Absender-Adresse und Betreff zur gespeicherten Mail passen.</p>
     */
    void ergaenze(String messageId, Long postfachId, IMAPFolder folder, Message msg,
            EmailDirection direction)
            throws MessagingException {
        if (postfachId == null) {
            return;
        }
        Optional<Email> vorhanden = emailRepository.findByMessageId(messageId);
        if (vorhanden.isEmpty()) {
            return;
        }
        Email email = vorhanden.get();
        if (!EmailWiedererkennung.passtZurGespeichertenMail(email, msg)) {
            // Bewusst ohne Adressen, Betreff und Message-ID (DSGVO).
            log.warn("[EmailImport] Bekannte Message-ID mit anderem Absender oder Betreff in Postfach {} "
                    + "(gespeicherte Mail {}) – Zuordnung NICHT ergänzt", postfachId, email.getId());
            return;
        }
        if (email.ordnePostfachZu(emailAbsenderRepository.getReferenceById(postfachId),
                folder.getFullName(), folder.getUID(msg))) {
            emailRepository.save(email);
            if (direction == EmailDirection.IN) {
                // Nur ein Fund im Posteingang – nicht z. B. eine umgeleitete Kopie im Gesendet-Ordner.
                beantworteAbwesenheit(email, postfachId, msg);
            }
        }
    }

    /**
     * Dieselbe Mail ging auch an ein weiteres Postfach (z. B. an info@ und max@): Gilt dort eine
     * Abwesenheitsnotiz, antwortet sie ebenfalls – der Responder schreibt jedem Absender pro Notiz
     * nur einmal.
     */
    private void beantworteAbwesenheit(Email email, Long postfachId, Message msg) {
        if (email.getDirection() != EmailDirection.IN || email.isSpam() || email.isNewsletter()) {
            return;
        }
        try {
            outOfOfficeResponder.handleIncomingEmail(new OutOfOfficeResponder.IncomingMail(
                    postfachId,
                    email.getFromAddress(),
                    email.getSubject(),
                    email.getSentAt(),
                    email.isSpam(),
                    email.isNewsletter(),
                    EmailNachrichtLeser.firstHeader(msg, "Auto-Submitted"),
                    EmailNachrichtLeser.firstHeader(msg, "Precedence"),
                    EmailNachrichtLeser.firstHeader(msg, "List-Id")));
        } catch (Exception ex) {
            log.warn("[EmailImport] OOO-Auto-Reply für Email {} fehlgeschlagen: {}",
                    email.getId(), ex.getMessage());
        }
    }
}
