package org.example.kalkulationsprogramm.service.signatur;

import java.util.Arrays;

/** Schriften, die auf jedem Rechner vorhanden sind – andere zeigt ein fremdes Mailprogramm nicht an. */
public enum SignaturSchrift {
    ARIAL("Arial", "Arial, Helvetica, sans-serif"),
    HELVETICA("Helvetica", "Helvetica, Arial, sans-serif"),
    GEORGIA("Georgia", "Georgia, 'Times New Roman', serif"),
    VERDANA("Verdana", "Verdana, Geneva, sans-serif"),
    TAHOMA("Tahoma", "Tahoma, Geneva, sans-serif"),
    TREBUCHET("Trebuchet MS", "'Trebuchet MS', Helvetica, sans-serif");

    private final String anzeigename;
    private final String css;

    SignaturSchrift(String anzeigename, String css) {
        this.anzeigename = anzeigename;
        this.css = css;
    }

    public String anzeigename() {
        return anzeigename;
    }

    public String css() {
        return css;
    }

    /** Unbekannte Namen ergeben Arial. */
    public static SignaturSchrift ausName(String name) {
        return Arrays.stream(values()).filter(s -> s.anzeigename.equals(name)).findFirst().orElse(ARIAL);
    }
}
