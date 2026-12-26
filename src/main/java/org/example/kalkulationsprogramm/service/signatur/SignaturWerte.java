package org.example.kalkulationsprogramm.service.signatur;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.dto.signatur.SignaturDaten;

/**
 * Die geprüften Werte einer Signatur, einer je {@link SignaturPlatzhalter}. Es gibt sie in zwei Arten: mit den echten
 * Angaben ({@link #aus}) oder mit den Platzhaltern selbst ({@link #alsPlatzhalter}) – so entsteht aus denselben
 * Aufbauten auch das HTML, das der Admin als Ausgangspunkt für sein eigenes bekommt.
 */
final class SignaturWerte {

    /** Knopf bzw. Link zu einem sozialen Netzwerk. */
    record SozialLink(String titel, String href) {
    }

    private final Map<SignaturPlatzhalter, String> werte;
    private final boolean vorlage;
    private final List<SozialLink> sozialeLinks;
    private final String bannerLink;
    private final String kontrast;
    private final String schrift;

    private SignaturWerte(SignaturDaten d, Map<SignaturPlatzhalter, String> werte, boolean vorlage) {
        this.werte = werte;
        this.vorlage = vorlage;
        this.sozialeLinks = Stream.of(
                new SozialLink("Facebook", SignaturSicherheit.profilLink("https://www.facebook.com/", d.social().facebook())),
                new SozialLink("Instagram", SignaturSicherheit.profilLink("https://www.instagram.com/", d.social().instagram())),
                new SozialLink("LinkedIn", SignaturSicherheit.profilLink("https://www.linkedin.com/in/", d.social().linkedin())),
                new SozialLink("WhatsApp", SignaturSicherheit.whatsappLink(d.social().whatsapp())))
                .filter(l -> !l.href().isEmpty()).toList();
        this.bannerLink = SignaturSicherheit.link(d.bannerLink());
        this.kontrast = SignaturSicherheit.kontrastFarbe(d.akzentfarbe());
        this.schrift = SignaturSchrift.ausName(d.schriftart()).css();
    }

    static SignaturWerte aus(SignaturDaten d) {
        Map<SignaturPlatzhalter, String> w = new EnumMap<>(SignaturPlatzhalter.class);
        w.put(SignaturPlatzhalter.NAME, d.name().strip());
        w.put(SignaturPlatzhalter.POSITION, d.position().strip());
        w.put(SignaturPlatzhalter.ABTEILUNG, d.abteilung().strip());
        w.put(SignaturPlatzhalter.TELEFON, d.telefon().strip());
        w.put(SignaturPlatzhalter.TELEFON_LINK, SignaturSicherheit.telefonLink(d.telefon()));
        w.put(SignaturPlatzhalter.MOBIL, d.mobil().strip());
        w.put(SignaturPlatzhalter.MOBIL_LINK, SignaturSicherheit.telefonLink(d.mobil()));
        w.put(SignaturPlatzhalter.FAX, d.fax().strip());
        w.put(SignaturPlatzhalter.EMAIL, d.email().strip());
        w.put(SignaturPlatzhalter.EMAIL_LINK, SignaturSicherheit.mailLink(d.email()));
        w.put(SignaturPlatzhalter.FIRMA, d.firma().strip());
        w.put(SignaturPlatzhalter.ADRESSE, d.adresse().strip());
        String website = SignaturSicherheit.link(d.website());
        w.put(SignaturPlatzhalter.WEBSITE, website.isEmpty() ? "" : SignaturSicherheit.websiteAnzeige(d.website()));
        w.put(SignaturPlatzhalter.WEBSITE_LINK, website);
        w.put(SignaturPlatzhalter.SLOGAN, d.slogan().strip());
        w.put(SignaturPlatzhalter.ZUSATZ, d.zusatz().strip());
        w.put(SignaturPlatzhalter.FARBE, SignaturSicherheit.farbe(d.akzentfarbe()));
        w.put(SignaturPlatzhalter.FOTO, SignaturSicherheit.bild(d.fotoUrl()));
        w.put(SignaturPlatzhalter.LOGO, SignaturSicherheit.bild(d.logoUrl()));
        w.put(SignaturPlatzhalter.BANNER, SignaturSicherheit.bild(d.bannerUrl()));
        return new SignaturWerte(d, w, false);
    }

    /** Platzhalter statt Werte; Profile, Banner-Link und Schrift haben keinen Platzhalter und bleiben fest. */
    static SignaturWerte alsPlatzhalter(SignaturDaten d) {
        Map<SignaturPlatzhalter, String> w = new EnumMap<>(SignaturPlatzhalter.class);
        for (SignaturPlatzhalter p : SignaturPlatzhalter.values()) {
            w.put(p, p.marke());
        }
        return new SignaturWerte(d, w, true);
    }

    String wert(SignaturPlatzhalter p) {
        return werte.get(p);
    }

    /** Wert, escaped für HTML-Text und Attribute. */
    String html(SignaturPlatzhalter p) {
        return SignaturSicherheit.escape(werte.get(p));
    }

    boolean hat(SignaturPlatzhalter p) {
        return !werte.get(p).isEmpty();
    }

    /** Attribut, mit dem ein Element bei leerer Angabe wegfällt – nur in der Vorlage, sonst leer. */
    String wenn(SignaturPlatzhalter p) {
        return vorlage && p != null ? " " + EigenesHtmlEinsetzer.DATA_WENN + "=\"" + p.name() + "\"" : "";
    }

    boolean istVorlage() {
        return vorlage;
    }

    List<SozialLink> sozialeLinks() {
        return sozialeLinks;
    }

    String bannerLink() {
        return bannerLink;
    }

    String farbe() {
        return werte.get(SignaturPlatzhalter.FARBE);
    }

    String kontrast() {
        return kontrast;
    }

    String schrift() {
        return schrift;
    }
}
