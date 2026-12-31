package org.example.kalkulationsprogramm.service.beleg;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.BelegQuelle;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.SachkontoTyp;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.service.ZahlungsartMapper;

/**
 * Was die Zahlungsart beim Prüfen eines Belegs nach sich zieht: ob er zur Kasse gehört, ob er ein Konto braucht und
 * ob er überhaupt offen sein kann. Verstöße sind {@code IllegalArgumentException} mit einer Meldung für den Nutzer
 * (HTTP 400).
 */
final class Zahlungsregeln {

    static final String KONTO_NUR_BAR = "Ein Konto gibt es nur bei Bargeld.";
    static final String KONTO_FEHLT = "Bar bezahlt: Wähl noch aus, wofür das war.";
    static final String IMMER_BEZAHLT = "Ein Kassenbon ist immer schon bezahlt. Wähl aus, womit.";

    static final String EINNAHME_BLEIBT_BAR = "Eine Bareinnahme bleibt in der Kasse. War es kein Bargeld, verwirf die "
            + "Buchung.";

    private Zahlungsregeln() {
    }

    /** Eine gesendete Zahlungsart entscheidet allein, die gesendete Kategorie zählt dann nicht. */
    static boolean zahlungsartEntscheidet(BelegDto.UpdateRequest req) {
        return req.getZahlungsart() != null && !req.getZahlungsart().isBlank();
    }

    /**
     * Kategorie, die zur Zahlungsart gehört. Buchungen ohne Papier (Umbuchung, Privateinlage, Privatentnahme) und
     * festgeschriebene Belege behalten ihre. Eine Einnahme bleibt beim Wechsel auf „Bar“ eine. Eine selbst angelegte
     * Zahlungsart, die niemand kennt, ist nie bar.
     */
    static BelegKategorie kategorie(Beleg beleg, String zahlungsart) {
        BelegKategorie bisher = beleg.getBelegKategorie();
        if (beleg.istFestgeschrieben() || Boolean.TRUE.equals(beleg.getIstUmbuchung())
                || bisher == BelegKategorie.PRIVATEINLAGE || bisher == BelegKategorie.PRIVATENTNAHME) {
            return bisher;
        }
        BelegKategorie abgeleitet = ZahlungsartMapper.zuKategorie(zahlungsart, !istEinnahme(beleg));
        return abgeleitet != null ? abgeleitet : BelegKategorie.SONSTIGER_BELEG;
    }

    /**
     * Alte Einnahmen, die noch auf eine andere Zahlungsart wechseln durften: Dort steht die Richtung nicht mehr in der Kategorie. Dann sagt sie das
     * Konto, das am Beleg stehen bleibt, ohne eindeutiges Konto die Kundenrechnung oder die Quittung vom Programm.
     */
    private static boolean istEinnahme(Beleg beleg) {
        if (BelegPlatz.istBar(beleg)) {
            return beleg.getBelegKategorie() == BelegKategorie.KASSE_EINNAHME;
        }
        SachkontoTyp konto = beleg.getSachkonto() == null ? null : beleg.getSachkonto().getKontoTyp();
        return konto == SachkontoTyp.ERTRAG || konto != SachkontoTyp.AUFWAND
                && (beleg.getAusgangsrechnungId() != null || beleg.getQuelle() == BelegQuelle.QUITTUNG);
    }

    /**
     * Eine Bareinnahme kann die Kasse nicht verlassen: Unter „Belege“ und in den Auswertungen ist alles, was nicht bar
     * ist, eine Ausgabe, die Einnahme zählte dort als Kosten.
     *
     * @param danach Kategorie nach dem Speichern
     */
    static void pruefeEinnahmeBleibtBar(Beleg beleg, BelegKategorie danach) {
        if (beleg.getBelegKategorie() == BelegKategorie.KASSE_EINNAHME && !danach.istKassenBewegung()) {
            throw new IllegalArgumentException(EINNAHME_BLEIBT_BAR);
        }
    }

    /** „Noch nicht bezahlt“ gibt es nur bei einer Rechnung, und nur mit Lieferant. */
    static void pruefeOffen(Beleg nachher) {
        if (BelegPlatz.istBar(nachher) || BelegPlatz.istKassenbon(nachher)) {
            throw new IllegalArgumentException(IMMER_BEZAHLT);
        }
        if (nachher.getLieferant() == null) {
            throw new IllegalArgumentException("Bitte wähle aus, von wem die Rechnung ist.");
        }
    }

    /** @param gewaehlt gesendetes Konto; dasselbe wie gespeichert und „keins“ (0) sind immer erlaubt */
    static void pruefeKontoErlaubt(Beleg nachher, Long gewaehlt) {
        Long gespeichert = nachher.getSachkonto() == null ? null : nachher.getSachkonto().getId();
        if (gewaehlt != null && gewaehlt > 0 && !gewaehlt.equals(gespeichert) && !BelegPlatz.istBar(nachher)) {
            throw new IllegalArgumentException(KONTO_NUR_BAR);
        }
    }

    /** Geprüft, bar ausgegeben und ohne Konto: So etwas gibt es nur noch aus alter Zeit. */
    static boolean fehltKonto(Beleg beleg) {
        return beleg.getStatus() == BelegStatus.VALIDIERT && beleg.getBelegKategorie() == BelegKategorie.KASSE_AUSGABE
                && beleg.getSachkonto() == null;
    }

    /**
     * Eine Barausgabe kommt nur mit Konto ins Kassenbuch, auch wenn der Beleg schon geprüft war und erst jetzt bar
     * wird oder sein Konto verliert.
     *
     * @param fehlteVorher {@link #fehltKonto} vor der Änderung: Solche alten Belege bleiben änderbar
     */
    static void pruefeKontoGewaehlt(Beleg nachher, boolean fehlteVorher) {
        if (!fehlteVorher && fehltKonto(nachher)) {
            throw new IllegalArgumentException(KONTO_FEHLT);
        }
    }
}
