package org.example.kalkulationsprogramm.service.offeneposten;

import java.util.List;
import java.util.Objects;

import org.example.kalkulationsprogramm.domain.LieferantBankverbindung;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;

/**
 * Kann eine Eingangsrechnung in die Sammelüberweisung – und auf welches Konto? Rein, ohne Spring;
 * die aktiven Bankverbindungen des Lieferanten lädt der Aufrufer gesammelt.
 *
 * <p>Sperrgründe (Texte und Reihenfolge sind Teil der API, {@code ueberweisungSperrgrund} bzw.
 * {@code sperrgrund}): schon bezahlt, Gutschrift, kein Rechnungs-Beleg, nicht genehmigt, andere Zahlungsart,
 * Betrag fehlt, zurückgestellt (Ware noch klären), mehrere Bankverbindungen ohne Standard, keine
 * Bankverbindung, deaktivierte Bankverbindung auf der Rechnung, Bankverbindung nicht bestätigt.
 *
 * <p>Konto: die Verbindung, die auf der Rechnung stand (unbestätigt = Sperre; deaktiviert = Sperre, kein
 * Ausweichen auf den Standard – das Konto könnte gefälscht oder aufgelöst sein); hat die Rechnung keine,
 * die bestätigte Standard-Verbindung, sonst die einzige bestätigte. Mehrere bestätigte ohne
 * Standard sperren mit eigenem Grund (bitte Standard festlegen) – das Programm rät kein Konto.
 * Unbestätigte Verbindungen kommen nie in die Datei.
 */
public final class UeberweisungsPruefung {

    public static final String SCHON_BEZAHLT = "Schon bezahlt";
    public static final String GUTSCHRIFT = "Gutschrift – wird nicht überwiesen";
    public static final String NUR_RECHNUNGEN = "Nur Rechnungen können überwiesen werden";
    public static final String NICHT_GENEHMIGT = "Noch nicht genehmigt";
    public static final String ANDERE_ZAHLUNGSART = "Wird per Lastschrift, Vorauskasse oder Karte bezahlt";
    public static final String BETRAG_FEHLT = "Betrag fehlt";
    public static final String ZURUECKGESTELLT = "Zurückgestellt – Ware noch klären";
    // react-pc-frontend/src/features/offenePosten/bankWeg.ts vergleicht die folgenden vier Texte wörtlich – nur zusammen ändern.
    public static final String MEHRERE_OHNE_STANDARD = "Mehrere Bankverbindungen – bitte eine als Standard festlegen";
    public static final String KEINE_VERBINDUNG = "Keine Bankverbindung beim Lieferanten";
    public static final String DEAKTIVIERT = "Rechnung nennt eine deaktivierte Bankverbindung";
    public static final String NICHT_BESTAETIGT = "Bankverbindung noch nicht bestätigt";

    private static final String UEBERWEISUNG = "UEBERWEISUNG";

    private UeberweisungsPruefung() {
    }

    /** Ergebnis: entweder ein Konto (überweisbar) oder ein Sperrgrund. */
    public record Ergebnis(LieferantBankverbindung konto, String sperrgrund) {
        static Ergebnis gesperrt(String grund) {
            return new Ergebnis(null, grund);
        }
    }

    /**
     * @param aktiveVerbindungen alle aktiven Bankverbindungen des Lieferanten der Rechnung
     * @param zurueckgestellt    die Rechnung steht in {@code RechnungsRueckstellung.fuer(...)}
     */
    public static Ergebnis pruefe(LieferantGeschaeftsdokument gd, List<LieferantBankverbindung> aktiveVerbindungen,
            boolean zurueckgestellt) {
        String grund = sperrgrundDerRechnung(gd);
        if (grund != null) {
            return Ergebnis.gesperrt(grund);
        }
        if (zurueckgestellt) {
            return Ergebnis.gesperrt(ZURUECKGESTELLT);
        }
        return konto(gd, aktiveVerbindungen);
    }

    private static String sperrgrundDerRechnung(LieferantGeschaeftsdokument gd) {
        if (Boolean.TRUE.equals(gd.getBezahlt())) {
            return SCHON_BEZAHLT;
        }
        LieferantDokumentTyp typ = gd.getDokument() == null ? null : gd.getDokument().getTyp();
        if (typ == LieferantDokumentTyp.GUTSCHRIFT) {
            return GUTSCHRIFT;
        }
        if (typ != LieferantDokumentTyp.RECHNUNG) {
            return NUR_RECHNUNGEN;
        }
        if (!Boolean.TRUE.equals(gd.getGenehmigt())) {
            return NICHT_GENEHMIGT;
        }
        String zahlungsart = gd.getZahlungsart();
        if (zahlungsart != null && !zahlungsart.isBlank() && !UEBERWEISUNG.equals(zahlungsart.trim())) {
            return ANDERE_ZAHLUNGSART;
        }
        if (gd.getBetragBrutto() == null || gd.getBetragBrutto().signum() <= 0) {
            return BETRAG_FEHLT;
        }
        return null;
    }

    private static Ergebnis konto(LieferantGeschaeftsdokument gd, List<LieferantBankverbindung> aktive) {
        if (gd.getBankverbindung() != null) {
            LieferantBankverbindung aufRechnung = aufDerRechnung(gd, aktive);
            if (aufRechnung == null) {
                return Ergebnis.gesperrt(DEAKTIVIERT);
            }
            return aufRechnung.isBestaetigt() ? new Ergebnis(aufRechnung, null) : Ergebnis.gesperrt(NICHT_BESTAETIGT);
        }
        List<LieferantBankverbindung> bestaetigte = aktive.stream().filter(LieferantBankverbindung::isBestaetigt)
                .toList();
        LieferantBankverbindung standard = bestaetigte.stream().filter(LieferantBankverbindung::isStandard)
                .findFirst().orElse(null);
        if (standard != null) {
            return new Ergebnis(standard, null);
        }
        if (bestaetigte.size() == 1) {
            return new Ergebnis(bestaetigte.get(0), null);
        }
        if (bestaetigte.size() > 1) {
            return Ergebnis.gesperrt(MEHRERE_OHNE_STANDARD);
        }
        if (bestaetigte.isEmpty() && !aktive.isEmpty()) {
            return Ergebnis.gesperrt(NICHT_BESTAETIGT);
        }
        return Ergebnis.gesperrt(KEINE_VERBINDUNG);
    }

    /**
     * Die aktive Verbindung, auf die die Rechnung zeigt (über die ID, ohne den Proxy zu laden); {@code null},
     * wenn sie nicht unter den aktiven ist – also deaktiviert (Verbindungen gehören immer zum Lieferanten
     * der Rechnung, gelöscht wird nie).
     */
    public static LieferantBankverbindung aufDerRechnung(LieferantGeschaeftsdokument gd,
            List<LieferantBankverbindung> aktive) {
        if (gd.getBankverbindung() == null) {
            return null;
        }
        Long id = gd.getBankverbindung().getId();
        return aktive.stream().filter(b -> Objects.equals(b.getId(), id) && b.isAktiv()).findFirst().orElse(null);
    }
}
