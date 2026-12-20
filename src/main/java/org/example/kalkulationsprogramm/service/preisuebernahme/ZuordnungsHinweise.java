package org.example.kalkulationsprogramm.service.preisuebernahme;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Verrechnungseinheit;

/**
 * Texte für die Antwort beim Zuordnen einer neuen Artikelnummer ({@link ArtikelnummerZuordnung}) – in
 * Handwerker-Sprache, damit der Betrieb sieht, warum ein Preis stehen bleibt. Rein, ohne Spring.
 */
final class ZuordnungsHinweise {

    static final String PREIS_BLEIBT = "Der Preis bleibt unverändert.";
    static final String NICHT_ZUGEORDNET = "Die Nummer wurde nicht zugeordnet, bitte einen passenden Artikel wählen.";
    static final String SCHON_EINGETRAGEN = "Der Preis aus dem neuesten Beleg ist schon eingetragen.";
    static final String GESPEICHERT_NEUER = "Der gespeicherte Preis ist neuer als die Belege und bleibt unverändert.";
    static final String KEIN_PREIS = "Aus den Belegen ließ sich kein Preis übernehmen. Der Preis bleibt unverändert.";
    static final String KEIN_BELEG = "Kein Beleg mit Datum und Preis zu dieser Nummer gefunden. "
            + "Die Nummer wurde nicht zugeordnet.";

    private ZuordnungsHinweise() {
    }

    /**
     * „Die Rechnung nennt einen Stückpreis, der Artikel wird in Kilogramm geführt.“
     *
     * @param belegEinheit   die Einheit, die der Beleg nennt
     * @param artikelEinheit die Einheit des Artikels
     */
    static String einheitenWiderspruch(LieferantDokumentTyp typ, Verrechnungseinheit belegEinheit,
            Verrechnungseinheit artikelEinheit) {
        return beleg(typ) + " nennt einen " + preisWort(belegEinheit) + ", der Artikel wird in "
                + einheitImDativ(artikelEinheit) + " geführt.";
    }

    private static String beleg(LieferantDokumentTyp typ) {
        if (typ == null) {
            return "Der Beleg";
        }
        return switch (typ) {
            case RECHNUNG -> "Die Rechnung";
            case ANGEBOT -> "Das Angebot";
            case AUFTRAGSBESTAETIGUNG -> "Die Auftragsbestätigung";
            default -> "Der Beleg";
        };
    }

    private static String preisWort(Verrechnungseinheit einheit) {
        if (einheit == null) {
            return "Preis in anderer Einheit";
        }
        return switch (einheit) {
            case STUECK -> "Stückpreis";
            case KILOGRAMM -> "Kilopreis";
            case LAUFENDE_METER -> "Meterpreis";
            case QUADRATMETER -> "Quadratmeterpreis";
        };
    }

    private static String einheitImDativ(Verrechnungseinheit einheit) {
        if (einheit == null) {
            return "einer anderen Einheit";
        }
        return switch (einheit) {
            case STUECK -> "Stück";
            case KILOGRAMM -> "Kilogramm";
            case LAUFENDE_METER -> "Metern";
            case QUADRATMETER -> "Quadratmetern";
        };
    }
}
