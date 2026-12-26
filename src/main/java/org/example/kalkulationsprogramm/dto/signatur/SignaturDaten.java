package org.example.kalkulationsprogramm.dto.signatur;

import org.example.kalkulationsprogramm.service.signatur.SignaturAufbau;
import org.example.kalkulationsprogramm.service.signatur.SignaturSchrift;

import lombok.Builder;

/**
 * Alle Angaben, aus denen eine E-Mail-Signatur entsteht: Aufbau, Gestaltung, Firmen- und persönliche Angaben.
 * Fehlende Felder werden {@code ""}, ein unbekannter Aufbau und eine unbekannte Schrift fallen auf den Grundwert zurück.
 *
 * @param vorlage     Aufbau, siehe {@link SignaturAufbau}
 * @param zusatz      Kleingedrucktes, z. B. Handelsregister und Geschäftsführer; mehrzeilig
 * @param eigenesHtml vom Admin hochgeladenes HTML mit Platzhaltern; wirkt nur beim Aufbau „eigenes-html“, bleibt sonst gespeichert
 */
@Builder(toBuilder = true)
public record SignaturDaten(
        Integer version, String vorlage,
        String name, String position, String abteilung, String firma,
        String telefon, String mobil, String fax, String email, String website, String adresse,
        String slogan, String zusatz,
        String fotoUrl, String logoUrl, String bannerUrl, String bannerLink,
        Social social, String akzentfarbe, String schriftart, String eigenesHtml) {

    public static final int VERSION = 1;
    public static final String STANDARD_AKZENTFARBE = "#500010";

    /** Profile in sozialen Netzwerken: ganzer Link oder nur der Profilname, bei WhatsApp die Nummer. */
    public record Social(String facebook, String instagram, String linkedin, String whatsapp) {
        public static final Social LEER = new Social("", "", "", "");

        public Social {
            facebook = text(facebook);
            instagram = text(instagram);
            linkedin = text(linkedin);
            whatsapp = text(whatsapp);
        }
    }

    public SignaturDaten {
        version = VERSION;
        vorlage = SignaturAufbau.ausId(vorlage).id();
        name = text(name);
        position = text(position);
        abteilung = text(abteilung);
        firma = text(firma);
        telefon = text(telefon);
        mobil = text(mobil);
        fax = text(fax);
        email = text(email);
        website = text(website);
        adresse = text(adresse);
        slogan = text(slogan);
        zusatz = text(zusatz);
        fotoUrl = text(fotoUrl);
        logoUrl = text(logoUrl);
        bannerUrl = text(bannerUrl);
        bannerLink = text(bannerLink);
        social = social == null ? Social.LEER : social;
        akzentfarbe = akzentfarbe == null || akzentfarbe.isBlank() ? STANDARD_AKZENTFARBE : akzentfarbe;
        schriftart = SignaturSchrift.ausName(schriftart).anzeigename();
        eigenesHtml = text(eigenesHtml);
    }

    /** Leere Signatur mit den Grundwerten für Aufbau, Farbe und Schrift. */
    public static SignaturDaten leer() {
        return SignaturDaten.builder().build();
    }

    private static String text(String wert) {
        return wert == null ? "" : wert;
    }
}
