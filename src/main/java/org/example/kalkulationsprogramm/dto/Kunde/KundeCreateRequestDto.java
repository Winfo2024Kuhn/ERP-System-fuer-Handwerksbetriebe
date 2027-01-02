package org.example.kalkulationsprogramm.dto.Kunde;

import java.math.BigDecimal;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.util.List;

@Getter
@Setter
public class KundeCreateRequestDto {

    @Size(max = 64, message = "Kundennummer ist zu lang.")
    private String kundennummer;

    @NotBlank(message = "Name darf nicht leer sein.")
    @Size(max = 255, message = "Name ist zu lang.")
    private String name;

    @Size(max = 20, message = "Anrede ist zu lang.")
    private String anrede;

    /**
     * PRIVAT, FIRMA oder OEFFENTLICH. Fehlt sie: beim Anlegen PRIVAT, beim Ändern unverändert.
     * Prüfung und Regeln je Art: {@code util/kunde/KundenSteuerAngaben} (unbekannt, auch überlang → 400).
     */
    private String kundenart;

    /** USt-IdNr.; bei Privatkunden verworfen. */
    @Size(max = 50, message = "Die USt-IdNr. stimmt nicht. Sie beginnt mit dem Länderkürzel, z. B. DE123456789.")
    private String ustIdNr;

    /** Leitweg-ID; nur bei öffentlichen Auftraggebern gespeichert. */
    @Size(max = 100, message = "Die Leitweg-ID stimmt nicht. Sie steht im Auftrag der Behörde, z. B. 04011000-1234512345-06.")
    private String leitwegId;

    /** Geburtstag des Kunden selbst; erscheint im Kalender ohne Jahr und Alter. */
    @PastOrPresent(message = "Der Geburtstag darf nicht in der Zukunft liegen.")
    private LocalDate geburtstag;

    @Size(max = 255, message = "Straße ist zu lang.")
    private String strasse;

    @Size(max = 20, message = "PLZ ist zu lang.")
    private String plz;

    @Size(max = 255, message = "Ort ist zu lang.")
    private String ort;

    @Size(max = 50, message = "Telefonnummer ist zu lang.")
    private String telefon;

    @Size(max = 50, message = "Mobiltelefon ist zu lang.")
    private String mobiltelefon;

    /** Zahlungsziel in Tagen; leer = bisheriger Wert bleibt (neue Kunden: 8 Tage). */
    @Min(value = 1, message = "Das Zahlungsziel muss mindestens 1 Tag sein.")
    @Max(value = 365, message = "Das Zahlungsziel darf höchstens 365 Tage sein.")
    private Integer zahlungsziel;

    /**
     * STANDARD, EIGENES oder KEIN; leer = bisheriger Stand bleibt. Prüfung und Sperre in
     * {@code SkontoVorgaben#uebernimmAmKunden}.
     */
    private String skontoRegel;
    private BigDecimal skontoProzent;
    private Integer skontoTage;

    private List<@Email(message = "Ungültige E-Mail-Adresse.") @Size(max = 255, message = "E-Mail ist zu lang.") String> kundenEmails;

    public void setKundenEmails(List<String> kundenEmails) {
        if (kundenEmails == null) {
            this.kundenEmails = null;
            return;
        }
        this.kundenEmails = kundenEmails.stream()
                .map(email -> {
                    if (email == null) {
                        return null;
                    }
                    String trimmed = email.trim();
                    return trimmed.isEmpty() ? null : trimmed;
                })
                .toList();
    }
}
