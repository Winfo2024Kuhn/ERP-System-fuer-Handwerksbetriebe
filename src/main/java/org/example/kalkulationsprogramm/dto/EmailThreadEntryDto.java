package org.example.kalkulationsprogramm.dto;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * Repräsentiert eine einzelne E-Mail im Konversationsverlauf.
 */
@Data
public class EmailThreadEntryDto {
    private Long id;
    private String subject;
    private String fromAddress;
    /**
     * Name, unter dem wir die Mail verschickt haben; nur bei direction "OUT", sonst immer null. Der Name einer
     * eingehenden Mail ist fremde Eingabe und könnte eine andere Firma vortäuschen.
     */
    private String fromAnzeigename;
    private String recipient;
    private String cc;
    /** Reply-To-Kopfzeile des Absenders; Antworten gehen dorthin statt an fromAddress. */
    private String replyToAddress;
    private String sentAt;          // ISO-8601 String, z.B. "2026-03-10T09:14:00"
    private String direction;       // "IN" oder "OUT"
    private String snippet;         // erste ~120 Zeichen des body für kollabierte Ansicht
    private String htmlBody;        // vollständiger HTML-Body (mit rewritten CID-URLs) für expandierte Ansicht
    private boolean forwarded;      // true wenn die E-Mail eine Weiterleitung ist (Fwd:/WG:)
    // ACHTUNG: @JsonProperty gehoert unmittelbar ueber isDraft. Kommentare oder
    // andere Felder dazwischen verschieben die Annotation stillschweigend auf
    // das falsche Feld — Jackson meldet das nicht, und der Thread-View bricht.
    @JsonProperty("isDraft")
    private boolean isDraft;        // true wenn dies ein gespeicherter Entwurf ist
    private Long draftId;           // ID des EmailDraft (nur wenn isDraft=true)

    /** "OFFEN" / "UNZUSTELLBAR" — nur bei direction "OUT" aussagekraeftig. */
    private String zustellStatus;
    /** Klartext-Grund der Ablehnung, z.B. "unknown user". */
    private String zustellFehler;
    private List<AttachmentDto> attachments;

    @Data
    public static class AttachmentDto {
        private Long id;
        private String originalFilename;
        private String mimeType;
        private Long sizeBytes;
        private String contentId;
        private boolean inline;
    }
}
