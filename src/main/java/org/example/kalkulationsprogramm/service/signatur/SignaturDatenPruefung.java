package org.example.kalkulationsprogramm.service.signatur;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import org.example.kalkulationsprogramm.dto.signatur.SignaturDaten;
import org.example.kalkulationsprogramm.dto.signatur.SignaturPerson;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.util.SignaturHtmlPruefung;

/** Grenzen und Pflichtangaben für Signatur-Eingaben. Meldungen gehen unverändert in die Oberfläche. */
final class SignaturDatenPruefung {

    static final int MAX_TEXT = 300;
    static final int MAX_ZUSATZ = 2_000;
    private static final int MAX_LINK = 2_000;

    private SignaturDatenPruefung() {
    }

    /** Prüft Längen und Bilder – das gilt auch für die Vorschau. */
    static SignaturDaten grenzen(SignaturDaten d) {
        if (d == null) {
            throw new UngueltigeEingabeException("Es fehlen die Angaben zur Signatur.");
        }
        texte(d).forEach(SignaturDatenPruefung::pruefeText);
        if (d.zusatz().length() > MAX_ZUSATZ) {
            throw new UngueltigeEingabeException("Das Kleingedruckte ist zu lang (höchstens 2.000 Zeichen).");
        }
        pruefeBild("Das Foto", d.fotoUrl());
        pruefeBild("Das Logo", d.logoUrl());
        pruefeBild("Das Banner", d.bannerUrl());
        long gesamt = SignaturDatenJson.schreibe(d).length();
        if (gesamt > SignaturHtmlPruefung.MAX_ZEICHEN) {
            throw new UngueltigeEingabeException("Die Signatur ist insgesamt zu groß. Bitte nimm kleinere Bilder.");
        }
        return d;
    }

    /** Zusätzlich zu den Grenzen: Links, Farbe und eigenes HTML in Ordnung bringen, bevor gespeichert wird. */
    static SignaturDaten zumSpeichern(SignaturDaten eingabe) {
        SignaturDaten d = grenzen(eingabe);
        pruefeLink("Die Website", d.website(), SignaturSicherheit.link(d.website()));
        pruefeLink("Der Link zum Banner", d.bannerLink(), SignaturSicherheit.link(d.bannerLink()));
        pruefeLink("Die Angabe zu Facebook", d.social().facebook(), SignaturSicherheit.profilLink("https://x.example/", d.social().facebook()));
        pruefeLink("Die Angabe zu Instagram", d.social().instagram(), SignaturSicherheit.profilLink("https://x.example/", d.social().instagram()));
        pruefeLink("Die Angabe zu LinkedIn", d.social().linkedin(), SignaturSicherheit.profilLink("https://x.example/", d.social().linkedin()));
        pruefeLink("Die WhatsApp-Nummer", d.social().whatsapp(), SignaturSicherheit.whatsappLink(d.social().whatsapp()));
        boolean eigenes = SignaturAufbau.ausId(d.vorlage()) == SignaturAufbau.EIGENES_HTML;
        if (eigenes && d.eigenesHtml().isBlank()) {
            throw new UngueltigeEingabeException("Du hast „Eigenes HTML“ gewählt, aber noch kein HTML eingefügt.");
        }
        String html = d.eigenesHtml().isBlank() ? "" : EigenesHtmlPruefung.pruefe(d.eigenesHtml()).html();
        return d.toBuilder().akzentfarbe(SignaturSicherheit.farbe(d.akzentfarbe())).eigenesHtml(html).build();
    }

    /** Eigene Angaben eines Benutzers: Leerraum weg, {@code null} bleibt „automatisch“. */
    static SignaturPerson person(SignaturPerson p) {
        if (p == null) {
            throw new UngueltigeEingabeException("Es fehlen die Angaben zur Signatur.");
        }
        SignaturPerson sauber = new SignaturPerson(strip(p.name()), strip(p.position()), strip(p.abteilung()),
                strip(p.telefon()), strip(p.mobil()), strip(p.email()), strip(p.fotoUrl()));
        Map<String, String> texte = new LinkedHashMap<>();
        texte.put("Der Name", sauber.name());
        texte.put("Die Position", sauber.position());
        texte.put("Die Abteilung", sauber.abteilung());
        texte.put("Die Telefonnummer", sauber.telefon());
        texte.put("Die Handynummer", sauber.mobil());
        texte.put("Die E-Mail-Adresse", sauber.email());
        texte.forEach(SignaturDatenPruefung::pruefeText);
        pruefeBild("Das Foto", sauber.fotoUrl());
        return sauber;
    }

    private static Map<String, String> texte(SignaturDaten d) {
        Map<String, String> texte = new LinkedHashMap<>();
        texte.put("Der Name", d.name());
        texte.put("Die Position", d.position());
        texte.put("Die Abteilung", d.abteilung());
        texte.put("Der Firmenname", d.firma());
        texte.put("Die Telefonnummer", d.telefon());
        texte.put("Die Handynummer", d.mobil());
        texte.put("Die Faxnummer", d.fax());
        texte.put("Die E-Mail-Adresse", d.email());
        texte.put("Die Website", d.website());
        texte.put("Die Adresse", d.adresse());
        texte.put("Der Slogan", d.slogan());
        texte.put("Der Link zum Banner", d.bannerLink());
        texte.put("Die Farbe", d.akzentfarbe());
        texte.put("Die Angabe zu Facebook", d.social().facebook());
        texte.put("Die Angabe zu Instagram", d.social().instagram());
        texte.put("Die Angabe zu LinkedIn", d.social().linkedin());
        texte.put("Die WhatsApp-Nummer", d.social().whatsapp());
        return texte;
    }

    private static void pruefeText(String feld, String wert) {
        if (wert != null && wert.length() > MAX_TEXT) {
            throw new UngueltigeEingabeException(feld + " ist zu lang (höchstens " + MAX_TEXT + " Zeichen).");
        }
    }

    private static void pruefeBild(String feld, String wert) {
        if (wert == null || wert.isBlank() || !SignaturSicherheit.bild(wert).isEmpty()) {
            return;
        }
        String klein = wert.strip().substring(0, Math.min(40, wert.strip().length())).toLowerCase(Locale.ROOT);
        if (klein.startsWith("data:image/png") || klein.startsWith("data:image/jpeg") || klein.startsWith("data:image/gif")
                || klein.startsWith("data:image/webp")) {
            throw new UngueltigeEingabeException(feld + " ist zu groß (höchstens 1 MB) oder beschädigt. Bitte nimm ein anderes Bild.");
        }
        if (klein.startsWith("http://")) {
            throw new UngueltigeEingabeException(feld + " braucht einen sicheren Link: Er muss mit https:// beginnen, nicht http://. "
                    + "Oder lade das Bild hoch.");
        }
        throw new UngueltigeEingabeException(feld
                + " geht so nicht. Lade ein Bild hoch (PNG, JPG, GIF oder WebP) oder nimm einen Link, der mit https:// beginnt.");
    }

    private static void pruefeLink(String feld, String eingabe, String link) {
        if (!eingabe.isBlank() && (link.isEmpty() || link.length() > MAX_LINK)) {
            throw new UngueltigeEingabeException(feld + " ist kein gültiger Link. Bitte prüfe die Eingabe.");
        }
    }

    private static String strip(String wert) {
        return wert == null ? null : wert.strip();
    }
}
