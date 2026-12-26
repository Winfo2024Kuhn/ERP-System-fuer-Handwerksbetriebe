package org.example.kalkulationsprogramm.service.signatur;

import java.util.Arrays;
import java.util.Optional;

/**
 * Platzhalter im eigenen Signatur-HTML, geschrieben als <code>{{NAME}}</code>. {@code *_LINK} sind fertige, geprüfte
 * Link-Ziele ({@code tel:}, {@code mailto:}, {@code https:}); Bilder gehören in das {@code src} eines Bildes.
 */
public enum SignaturPlatzhalter {
    NAME, POSITION, ABTEILUNG, TELEFON, TELEFON_LINK, MOBIL, MOBIL_LINK, FAX, EMAIL, EMAIL_LINK, FIRMA, ADRESSE,
    WEBSITE, WEBSITE_LINK, SLOGAN, ZUSATZ, FARBE, FOTO, LOGO, BANNER;

    /** Schreibweise im HTML. */
    public String marke() {
        return "{{" + name() + "}}";
    }

    public boolean istBild() {
        return this == FOTO || this == LOGO || this == BANNER;
    }

    public boolean istLink() {
        return name().endsWith("_LINK");
    }

    /** Genau diese Schreibweise, sonst leer. Leerzeichen darum herum (auch geschützte) stören nicht. */
    public static Optional<SignaturPlatzhalter> ausName(String name) {
        String sauber = name.replace('\u00A0', ' ').strip();
        return Arrays.stream(values()).filter(p -> p.name().equals(sauber)).findFirst();
    }
}
