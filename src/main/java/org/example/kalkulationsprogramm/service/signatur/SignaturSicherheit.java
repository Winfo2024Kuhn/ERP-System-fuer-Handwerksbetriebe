package org.example.kalkulationsprogramm.service.signatur;

import java.net.IDN;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.example.kalkulationsprogramm.dto.signatur.SignaturDaten;
import org.example.kalkulationsprogramm.util.SignaturHtmlPruefung;

/**
 * Macht aus Eingaben sichere Bestandteile des Signatur-HTML: Text escaped, Links nur http/https/tel/mailto, Bilder nur
 * per https-Link oder als PNG/JPG/GIF/WebP, Farben nur als Hexwert. Was nicht passt, ergibt einen leeren Text.
 */
public final class SignaturSicherheit {

    private static final Pattern HAT_SCHEMA = Pattern.compile("^[a-zA-Z][a-zA-Z\\d+.-]*+:.*+", Pattern.DOTALL);
    private static final Pattern WEB_LINK = Pattern.compile("(?i)^(https?)://([^/?#\\\\]++)([^?#]*+)(\\?[^#]*+)?(#.*+)?$");
    private static final Pattern HOST = Pattern.compile("[a-z\\d](?:[a-z\\d._-]*+)(?::\\d{1,5}+)?+");
    private static final Pattern BASE64 = Pattern.compile("[A-Za-z\\d+/]++={0,2}+");
    private static final Set<String> BILD_KOEPFE = Set.of("data:image/png;base64", "data:image/jpeg;base64",
            "data:image/gif;base64", "data:image/webp;base64");
    private static final Pattern NICHT_IN_MAILADRESSE = Pattern.compile("[\\s<>\"'(),;:\\\\]");
    private static final Pattern HEX_LANG = Pattern.compile("#[\\da-f]{6}");
    private static final Pattern HEX_KURZ = Pattern.compile("#[\\da-f]{3}");
    private static final Pattern BUCHSTABE = Pattern.compile("[a-zA-Z]");

    private SignaturSicherheit() {
    }

    /** Text für HTML-Inhalt und Attribute. */
    static String escape(String text) {
        StringBuilder sb = new StringBuilder(text.length() + 16);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '"' -> sb.append("&quot;");
                case '\'' -> sb.append("&#39;");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }

    /** http/https-Link; ohne Schema wird {@code https://} ergänzt. Alles andere ({@code javascript:}, Pfade …) ergibt leer. */
    static String link(String eingabe) {
        String wert = eingabe.strip();
        if (wert.isEmpty() || wert.startsWith("/") || wert.startsWith("\\")) {
            return "";
        }
        return pruefeWebLink(HAT_SCHEMA.matcher(wert).matches() ? wert : "https://" + wert);
    }

    private static String pruefeWebLink(String wert) {
        Matcher teile = WEB_LINK.matcher(wert);
        if (!teile.matches()) {
            return "";
        }
        String host;
        try {
            host = IDN.toASCII(teile.group(2).toLowerCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return "";
        }
        // Kein „@“ im Host: „https://bank.example@boese.example“ führt woanders hin, als es aussieht.
        if (!HOST.matcher(host).matches()) {
            return "";
        }
        String pfad = teile.group(3).isEmpty() ? "/" : teile.group(3).replace('\\', '/');
        return teile.group(1).toLowerCase(Locale.ROOT) + "://" + host + kodiere(pfad)
                + kodiere(teile.group(4) == null ? "" : teile.group(4))
                + kodiere(teile.group(5) == null ? "" : teile.group(5));
    }

    /** Leerzeichen, Anführungszeichen, spitze Klammern und Umlaute im Link prozent-kodieren; der Rest bleibt. */
    private static String kodiere(String teil) {
        StringBuilder sb = new StringBuilder(teil.length());
        teil.codePoints().forEach(c -> {
            if (c <= 0x20 || c >= 0x7F || "\"'<>`{}".indexOf(c) >= 0) {
                for (byte b : Character.toString(c).getBytes(StandardCharsets.UTF_8)) {
                    sb.append('%').append(String.format(Locale.ROOT, "%02X", b & 0xFF));
                }
            } else {
                sb.appendCodePoint(c);
            }
        });
        return sb.toString();
    }

    /** Bildquelle: https-Link mit Schema oder erlaubtes eingebettetes Bild bis 1 MB, sonst leer. */
    static String bild(String eingabe) {
        String wert = eingabe.strip();
        if (wert.startsWith("data:")) {
            return istErlaubtesDatenBild(wert) ? wert : "";
        }
        return wert.regionMatches(true, 0, "https:", 0, 6) ? link(wert) : "";
    }

    private static boolean istErlaubtesDatenBild(String wert) {
        int komma = wert.indexOf(',');
        if (komma < 0 || !BILD_KOEPFE.contains(wert.substring(0, komma).toLowerCase(Locale.ROOT))) {
            return false;
        }
        String daten = wert.substring(komma + 1);
        return BASE64.matcher(daten).matches() && bytes(daten) <= SignaturHtmlPruefung.MAX_BILD_BYTES;
    }

    private static long bytes(String base64) {
        int polster = base64.endsWith("==") ? 2 : base64.endsWith("=") ? 1 : 0;
        return base64.length() * 3L / 4 - polster;
    }

    /** {@code tel:}-Link aus Ziffern und einem führenden Plus. */
    static String telefonLink(String nummer) {
        String wert = nummer.strip();
        String ziffern = ziffern(wert);
        return ziffern.isEmpty() ? "" : "tel:" + (wert.startsWith("+") ? "+" : "") + ziffern;
    }

    /** {@code mailto:}-Link, wenn die Adresse plausibel aussieht. */
    static String mailLink(String email) {
        String wert = email.strip();
        int at = wert.indexOf('@');
        if (at <= 0 || at != wert.lastIndexOf('@') || NICHT_IN_MAILADRESSE.matcher(wert).find()) {
            return "";
        }
        String domain = wert.substring(at + 1);
        return domain.contains(".") && !domain.startsWith(".") && !domain.endsWith(".") ? "mailto:" + wert : "";
    }

    /** WhatsApp-Link aus Nummer oder Link; deutsche Nummern mit führender 0 bekommen die Vorwahl 49. */
    static String whatsappLink(String eingabe) {
        String wert = eingabe.strip();
        if (HAT_SCHEMA.matcher(wert).matches()) {
            return link(wert);
        }
        if (BUCHSTABE.matcher(wert).find()) {
            String link = link(wert);
            return istWhatsapp(link) ? link : "";
        }
        String ziffern = ziffern(wert);
        if (ziffern.isEmpty()) {
            return "";
        }
        if (wert.startsWith("00")) {
            ziffern = ziffern.substring(2);
        } else if (!wert.startsWith("+") && ziffern.startsWith("0")) {
            ziffern = "49" + ziffern.substring(1);
        }
        return "https://wa.me/" + ziffern;
    }

    /** Geprüft wird der Host, nicht ob „wa.me“ irgendwo im Link steht. */
    private static boolean istWhatsapp(String link) {
        Matcher teile = WEB_LINK.matcher(link);
        if (!teile.matches()) {
            return false;
        }
        String host = teile.group(2);
        return host.equals("wa.me") || host.equals("whatsapp.com") || host.endsWith(".whatsapp.com");
    }

    /** Profil-Link: ganzer Link oder nur der Profilname („@mustermann“). */
    static String profilLink(String basis, String eingabe) {
        String wert = eingabe.strip();
        if (wert.isEmpty()) {
            return "";
        }
        if (HAT_SCHEMA.matcher(wert).matches() || wert.contains(".") || wert.contains("/")) {
            return link(wert);
        }
        String profil = wert.startsWith("@") ? wert.substring(1) : wert;
        return profil.isEmpty() ? "" : basis + URLEncoder.encode(profil, StandardCharsets.UTF_8).replace("+", "%20");
    }

    /** Website ohne Schema und Schrägstrich am Ende. */
    static String websiteAnzeige(String eingabe) {
        String wert = eingabe.strip();
        for (String schema : new String[] { "https://", "http://" }) {
            if (wert.regionMatches(true, 0, schema, 0, schema.length())) {
                wert = wert.substring(schema.length());
                break;
            }
        }
        return wert.endsWith("/") ? wert.substring(0, wert.length() - 1) : wert;
    }

    static boolean istFarbe(String wert) {
        String farbe = wert == null ? "" : wert.strip().toLowerCase(Locale.ROOT);
        return HEX_LANG.matcher(farbe).matches() || HEX_KURZ.matcher(farbe).matches();
    }

    /** Hexfarbe als {@code #rrggbb}, sonst die Standardfarbe. */
    static String farbe(String wert) {
        if (!istFarbe(wert)) {
            return SignaturDaten.STANDARD_AKZENTFARBE;
        }
        String farbe = wert.strip().toLowerCase(Locale.ROOT);
        if (farbe.length() == 7) {
            return farbe;
        }
        StringBuilder lang = new StringBuilder("#");
        farbe.substring(1).chars().forEach(c -> lang.append((char) c).append((char) c));
        return lang.toString();
    }

    /** Lesbare Schriftfarbe auf der Akzentfarbe: weiß auf dunkel, dunkel auf hell. */
    static String kontrastFarbe(String hintergrund) {
        String hex = farbe(hintergrund);
        double helligkeit = 0.2126 * kanal(hex, 1) + 0.7152 * kanal(hex, 3) + 0.0722 * kanal(hex, 5);
        return helligkeit > 0.45 ? "#1f2937" : "#ffffff";
    }

    private static double kanal(String hex, int start) {
        double wert = Integer.parseInt(hex.substring(start, start + 2), 16) / 255.0;
        return wert <= 0.03928 ? wert / 12.92 : Math.pow((wert + 0.055) / 1.055, 2.4);
    }

    /** Nur die Ziffern, z. B. um zwei Schreibweisen einer Nummer zu vergleichen. */
    static String ziffern(String wert) {
        StringBuilder sb = new StringBuilder();
        wert.chars().filter(c -> c >= '0' && c <= '9').forEach(c -> sb.append((char) c));
        return sb.toString();
    }
}
