package org.example.kalkulationsprogramm.dto.Kunde;

import java.math.BigDecimal;
import org.example.kalkulationsprogramm.domain.KundenSkontoRegel;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
public class KundeListItemDto {
    private Long id;
    private String kundennummer;
    private String name;
    private String anrede;
    /** Name des Hauptansprechpartners (abgeleitet, gepflegt unter {@code /api/kunden/{id}/ansprechpartner}). */
    private String ansprechspartner;
    /** Anrede für Dokumente und Mails: die des Hauptansprechpartners, ohne ihn die des Kunden; null = Damen und Herren. */
    private String anredeAnschreiben;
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
    private Integer zahlungsziel;
    private KundenSkontoRegel skontoRegel;
    /** Nur bei {@link KundenSkontoRegel#EIGENES}. */
    private BigDecimal skontoProzent;
    private Integer skontoTage;
    private List<String> kundenEmails;
    private boolean hatProjekte;
    /** Aus Datenschutzgründen gesperrt (Issue #264). */
    private boolean gesperrt;
}
