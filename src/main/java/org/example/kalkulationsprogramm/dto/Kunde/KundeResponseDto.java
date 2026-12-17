package org.example.kalkulationsprogramm.dto.Kunde;

import lombok.Data;
import java.util.List;

@Data
public class KundeResponseDto {
    private Long id;
    private String kundennummer;
    private String name;
    private String anrede;
    private String ansprechspartner;
    /** PRIVAT, FIRMA oder OEFFENTLICH (nie null). */
    private String kundenart;
    /** USt-IdNr. (nur Firma und öffentlicher Auftraggeber), sonst null. */
    private String ustIdNr;
    /** Leitweg-ID (nur öffentlicher Auftraggeber), sonst null. */
    private String leitwegId;
    private String strasse;
    private String plz;
    private String ort;
    private String telefon;
    private String mobiltelefon;
    private List<String> kundenEmails;
}
