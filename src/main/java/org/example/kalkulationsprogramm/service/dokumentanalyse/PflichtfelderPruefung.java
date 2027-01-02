package org.example.kalkulationsprogramm.service.dokumentanalyse;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;

import lombok.extern.slf4j.Slf4j;

/** Welche Angaben ein Beleg je Belegart mindestens braucht, damit er nicht von Hand geprüft werden muss. */
@Slf4j
final class PflichtfelderPruefung {

    private PflichtfelderPruefung() {
    }

    /**
     * Typ, nach dem die Pflichtfelder geprüft werden. „Sonstiges“ hat keine Pflichtfelder –
     * dann wie bei unbekanntem Typ mindestens auf eine Nummer prüfen, damit eine falsch
     * eingeordnete Rechnung weiter in „Zu prüfen“ landet.
     */
    static LieferantDokumentTyp pruefTyp(LieferantGeschaeftsdokument gd) {
        LieferantDokumentTyp typ = gd.getDetectedTyp();
        return typ == LieferantDokumentTyp.SONSTIG ? null : typ;
    }

    /**
     * Validiert ob die extrahierten Geschäftsdaten vollständig sind basierend auf
     * dem Dokumenttyp.
     * 
     * Pflichtfelder je Typ:
     * - RECHNUNG: Dokumentnummer + (BetragBrutto ODER BetragNetto)
     * - LIEFERSCHEIN: Dokumentnummer
     * - WERKSTOFFZEUGNIS: Dokumentnummer ODER Lieferschein-Nr. (keine Beträge)
     * - ANGEBOT: Dokumentnummer + (BetragBrutto ODER BetragNetto)
     * - AUFTRAGSBESTAETIGUNG: Dokumentnummer
     * - GUTSCHRIFT: Dokumentnummer + (BetragBrutto ODER BetragNetto)
     * - SONSTIG: keine Pflichtfelder (darf null sein)
     */
    static boolean validiereGeschaeftsdaten(LieferantGeschaeftsdokument gd, LieferantDokumentTyp typ) {
        if (gd == null) {
            return false;
        }

        // Dokumentnummer ist für fast alle Typen Pflicht
        boolean hatDokumentNummer = gd.getDokumentNummer() != null && !gd.getDokumentNummer().isBlank();
        boolean hatBetrag = gd.getBetragBrutto() != null || gd.getBetragNetto() != null;

        if (typ == null) {
            // Wenn Typ unbekannt, mindestens Dokumentnummer prüfen
            if (!hatDokumentNummer) {
                log.debug("[Validierung] Fehlend: Dokumentnummer (Typ unbekannt)");
                return false;
            }
            return true;
        }

        switch (typ) {
            case RECHNUNG:
                // Rechnung: Dokumentnummer + Betrag erforderlich
                if (!hatDokumentNummer) {
                    log.debug("[Validierung] RECHNUNG: Dokumentnummer fehlt");
                    return false;
                }
                if (!hatBetrag) {
                    log.debug("[Validierung] RECHNUNG: Kein Betrag (Brutto oder Netto) erkannt");
                    return false;
                }
                return true;

            case LIEFERSCHEIN:
                // Lieferschein: Nur Dokumentnummer (keine Beträge)
                if (!hatDokumentNummer) {
                    log.debug("[Validierung] LIEFERSCHEIN: Dokumentnummer fehlt");
                    return false;
                }
                return true;

            case WERKSTOFFZEUGNIS:
                // Händler-Werkszeugnisse sind oft nur ein Begleitschreiben ohne eigene Nummer;
                // die Lieferschein-Nr. (referenzNummer) ordnet sie trotzdem eindeutig zu.
                boolean hatLieferscheinNummer = gd.getReferenzNummer() != null && !gd.getReferenzNummer().isBlank();
                if (!hatDokumentNummer && !hatLieferscheinNummer) {
                    log.debug("[Validierung] WERKSTOFFZEUGNIS: weder Zeugnis- noch Lieferschein-Nr.");
                    return false;
                }
                return true;

            case ANGEBOT:
                // Angebot: Dokumentnummer + Betrag (damit man vergleichen kann)
                if (!hatDokumentNummer) {
                    log.debug("[Validierung] ANGEBOT: Dokumentnummer fehlt");
                    return false;
                }
                if (!hatBetrag) {
                    log.debug("[Validierung] ANGEBOT: Kein Betrag erkannt");
                    return false;
                }
                return true;

            case AUFTRAGSBESTAETIGUNG:
                // AB: Dokumentnummer erforderlich
                if (!hatDokumentNummer) {
                    log.debug("[Validierung] AUFTRAGSBESTAETIGUNG: Dokumentnummer fehlt");
                    return false;
                }
                return true;

            case GUTSCHRIFT:
                // Gutschrift: Dokumentnummer + Betrag
                if (!hatDokumentNummer) {
                    log.debug("[Validierung] GUTSCHRIFT: Dokumentnummer fehlt");
                    return false;
                }
                if (!hatBetrag) {
                    log.debug("[Validierung] GUTSCHRIFT: Kein Betrag erkannt");
                    return false;
                }
                return true;

            case SONSTIG:
                // Sonstige Dokumente haben keine Pflichtfelder
                return true;

            default:
                // Unbekannter Typ - mindestens Dokumentnummer
                return hatDokumentNummer;
        }
    }
}
