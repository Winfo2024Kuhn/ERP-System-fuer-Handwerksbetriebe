package org.example.kalkulationsprogramm.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailPostfachZuordnung;
import org.example.kalkulationsprogramm.repository.EmailPostfachZuordnungRepository;
import org.example.kalkulationsprogramm.service.mail.PostfachZugang;
import org.example.kalkulationsprogramm.service.mail.PostfachZugangService;
import org.springframework.stereotype.Service;

import com.sun.mail.imap.IMAPFolder;

import jakarta.mail.Flags;
import jakarta.mail.Folder;
import jakarta.mail.Message;
import jakarta.mail.Session;
import jakarta.mail.Store;
import jakarta.mail.search.HeaderTerm;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Löscht eine Mail endgültig auf dem IMAP-Server – in jedem Postfach, in dem sie liegt. Zuerst
 * gezielt über Ordner und UID (mit Prüfung der Message-ID), sonst per Suche nach der Message-ID
 * in den Abruf-Ordnern. Fehler werden nur protokolliert: Das Löschen im ERP hängt nicht davon ab.
 * IMAP-Zugangsdaten kommen – wie beim Abruf – aus den Postfächern bzw. den System-Einstellungen.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmailServerLoeschung {

    private final EmailPostfachZuordnungRepository emailPostfachZuordnungRepository;
    private final SystemSettingsService systemSettingsService;
    private final PostfachZugangService postfachZugangService;

    /** Löscht eine E-Mail permanent vom IMAP-Server. */
    public void deleteEmailFromServer(Email email) {
        if (email.getMessageId() == null) {
            log.warn("[EmailDeletion] Email {} hat null Message-ID, überspringe Server-Löschung", email.getId());
            return;
        }

        List<EmailPostfachZuordnung> zuordnungen =
                email.getId() == null ? List.of() : emailPostfachZuordnungRepository.findByEmailId(email.getId());
        if (zuordnungen.isEmpty()) {
            // Mail aus der Zeit vor den Postfächern: wie bisher im Hauptpostfach löschen.
            loescheAufServer(email, systemSettingsService.getStandardImapZugang(),
                    email.getImapFolder(), email.getImapUid(), true, false);
            return;
        }
        // Liegt die Mail in mehreren Postfächern, verschwindet sie aus allen.
        for (var zuordnung : zuordnungen) {
            PostfachZugang zugang = postfachZugangService.zugangVon(zuordnung.getPostfach());
            if (!zugang.hatAbrufZugang()) {
                log.debug("[EmailDeletion] Postfach {} ohne Zugang – Server-Löschung übersprungen",
                        zugang.postfachId());
                continue;
            }
            String ordner = zuordnung.getImapOrdner() != null ? zuordnung.getImapOrdner() : email.getImapFolder();
            Long uid = zuordnung.getImapUid() != null ? zuordnung.getImapUid() : email.getImapUid();
            loescheAufServer(email, zugang.imapZugang(), ordner, uid, zugang.hauptpostfach(),
                    nurImBekanntenOrdner(zuordnung, ordner));
        }
    }

    /**
     * Hat der Spam-Abgleich die Mail aus dem Posteingang bewegt, wird nur in dem Ordner gelöscht,
     * in den das ERP sie gelegt hat. Hat jemand sie am Handy in den Posteingang zurückgeholt,
     * darf die Ersatzsuche sie dort nicht finden und endgültig löschen.
     */
    static boolean nurImBekanntenOrdner(EmailPostfachZuordnung zuordnung, String ordner) {
        return zuordnung.getServerSpamStatus() != null && ordner != null && !"INBOX".equalsIgnoreCase(ordner);
    }

    private void loescheAufServer(Email email, SystemSettingsService.ImapZugang zugang, String imapOrdner,
            Long imapUid, boolean hauptpostfach, boolean nurBekannterOrdner) {
        String user = zugang.username();
        String pass = zugang.password();
        String host = zugang.host();
        int port = zugang.port();
        if (user == null || user.isBlank() || pass == null || pass.isBlank() || host == null || host.isBlank()) {
            log.debug("[EmailDeletion] IMAP-Zugangsdaten fehlen, überspringe Server-Löschung");
            return;
        }

        Properties props = new Properties();
        props.put("mail.store.protocol", "imaps");
        props.put("mail.imaps.ssl.enable", "true");
        props.put("mail.imaps.connectiontimeout", "5000");
        props.put("mail.imaps.timeout", "5000");

        try {
            Session session = Session.getInstance(props);
            Store store = session.getStore("imaps");
            if (port > 0) {
                store.connect(host, port, user, pass);
            } else {
                store.connect(host, user, pass);
            }

            // 1. VERSUCH: Direktzugriff über Folder + UID (Viel schneller & genauer)
            boolean deleted = imapOrdner != null && imapUid != null
                    && loescheUeberUid(store, email, imapOrdner, imapUid);
            if (deleted) {
                store.close();
                return;
            }

            // 2. VERSUCH: Fallback Suche über Message-ID in allen Ordnern
            log.debug("[EmailDeletion] Fallback: Suche nach Message-ID {} in allen Ordnern", email.getMessageId());
            List<String> foldersToCheck = new ArrayList<>();
            if (nurBekannterOrdner) {
                // Vom Spam-Abgleich verschoben: nur dort suchen, nie im Posteingang.
                foldersToCheck.add(imapOrdner);
            } else {
                foldersToCheck.addAll(EmailImapOrdner.eingang(hauptpostfach));
                foldersToCheck.addAll(EmailImapOrdner.gesendet(hauptpostfach));
            }
            for (String folderName : foldersToCheck) {
                try {
                    Folder folder = store.getFolder(folderName);
                    if (!folder.exists())
                        continue;
                    folder.open(Folder.READ_WRITE);
                    Message[] messages = folder.search(new HeaderTerm("Message-ID", email.getMessageId()));
                    if (messages != null) {
                        for (Message msg : messages) {
                            msg.setFlag(Flags.Flag.DELETED, true);
                            log.info("[EmailDeletion] E-Mail {} in Ordner {} über Suche gefunden und gelöscht",
                                    email.getMessageId(), folderName);
                            deleted = true;
                        }
                    }
                    // Schließen und Expunge (Löschung anwenden)
                    folder.close(true);
                    if (deleted)
                        break;
                } catch (Exception ex) {
                    log.warn("[EmailDeletion] Fehler beim Zugriff auf Ordner {}: {}", folderName, ex.getMessage());
                }
            }

            store.close();

            if (!deleted) {
                log.info("[EmailDeletion] E-Mail {} auf dem Server nicht gefunden (bereits gelöscht?)",
                        email.getMessageId());
            }

        } catch (Exception e) {
            log.error("[EmailDeletion] Fehler bei Server-Löschung: {}", e.getMessage());
        }
    }

    /**
     * Löscht über Ordner und UID – nur, wenn die Message-ID übereinstimmt (eine UID kann nach
     * einem Neuaufbau des Ordners für eine andere Mail stehen).
     */
    private static boolean loescheUeberUid(Store store, Email email, String imapOrdner, Long imapUid) {
        boolean deleted = false;
        try {
            Folder folder = store.getFolder(imapOrdner);
            if (folder.exists()) {
                folder.open(Folder.READ_WRITE);
                if (folder instanceof IMAPFolder imapFolder) {
                    Message msg = imapFolder.getMessageByUID(imapUid);
                    if (msg != null) {
                        String[] ids = msg.getHeader("Message-ID");
                        String tempMsgId = (ids != null && ids.length > 0) ? ids[0] : null;
                        if (tempMsgId != null && tempMsgId.equals(email.getMessageId())) {
                            msg.setFlag(Flags.Flag.DELETED, true);
                            deleted = true;
                            log.info("[EmailDeletion] E-Mail {} via UID {} in Ordner {} gelöscht",
                                    email.getMessageId(), imapUid, imapOrdner);
                        } else {
                            log.debug(
                                    "[EmailDeletion] UID-Treffer aber Message-ID Mismatch. Erwarte: {}, gefunden: {}",
                                    email.getMessageId(), tempMsgId);
                        }
                    }
                }
                folder.close(true); // Expunge
            }
        } catch (Exception e) {
            log.debug("[EmailDeletion] Direktzugriff fehlgeschlagen: {}", e.getMessage());
        }
        return deleted;
    }
}
