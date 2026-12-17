package org.example.kalkulationsprogramm.dto.Anfrage;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import org.example.kalkulationsprogramm.domain.KundenArt;

import java.util.List;

/**
 * Eingehende Funnel-Anfrage von der öffentlichen Marketing-Webseite.
 * Wird per Server-zu-Server-Call (Cloudflare-Tunnel + Access Service Token)
 * an das ERP übergeben.
 */
@Getter
@Setter
public class AnfrageFunnelRequestDto {

    @NotBlank
    @Size(max = 50)
    private String serviceTyp;

    @Size(max = 20)
    private List<@Size(max = 100) String> projektarten;

    @NotBlank
    @Size(max = 5000)
    private String nachricht;

    @NotBlank
    @Size(max = 100)
    private String vorname;

    @NotBlank
    @Size(max = 100)
    private String nachname;

    @NotBlank
    @Email
    @Size(max = 255)
    private String email;

    @Size(max = 50)
    private String telefon;

    @Size(max = 500)
    private String projektAnschrift;

    /**
     * Rechnungs-/Hauptadresse des Kunden. Landet auf {@code Kunde.strasse/plz/ort}.
     * Wenn {@link #rechnungsAnschriftGleichProjekt} true ist, wird stattdessen
     * {@link #projektAnschrift} als Rechnungsadresse übernommen.
     */
    @Size(max = 500)
    private String rechnungsAnschrift;

    private boolean rechnungsAnschriftGleichProjekt;

    private boolean datenschutzAkzeptiert;

    @Size(max = 50)
    private String consentIp;

    @Size(max = 50)
    private String datenschutzVersion;

    /**
     * Optional (ältere Website schickt es nicht): PRIVAT, FIRMA oder OEFFENTLICH. Fehlt es oder ist es
     * unbekannt, gilt Privatkunde – eine Anfrage wird deswegen nie abgelehnt. Darum bewusst ohne
     * {@code @Size}: eine Längengrenze würde überlange Werte mit 400 ablehnen. Gespeichert wird nur das
     * Enum, der Rohtext landet nirgends.
     */
    private String kundenart;

    /** Firmenname; Pflicht bei Firma und öffentlichem Auftraggeber, dann Name des neuen Kunden. */
    @Size(max = 200)
    private String firmenname;

    /** Gewählte Kundenart, ohne oder bei unbekannter Angabe {@link KundenArt#PRIVAT}. */
    public KundenArt gewaehlteKundenart() {
        KundenArt art = KundenArt.ausText(kundenart);
        return art != null ? art : KundenArt.PRIVAT;
    }

    @JsonIgnore
    @AssertTrue(message = "Bitte geben Sie den Firmennamen an.")
    public boolean isFirmennameAngegeben() {
        return !gewaehlteKundenart().istGeschaeftskunde() || (firmenname != null && !firmenname.isBlank());
    }

    @AssertTrue(message = "Datenschutz muss akzeptiert werden")
    public boolean isDatenschutzAkzeptiert() {
        return datenschutzAkzeptiert;
    }
}
