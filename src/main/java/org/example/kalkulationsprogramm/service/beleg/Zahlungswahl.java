package org.example.kalkulationsprogramm.service.beleg;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.service.ZahlungsartMapper;

import java.time.LocalDate;

/**
 * „Bezahlt“ oder „noch nicht bezahlt“ aus dem Prüf-Fenster. Schlägt immer, was KI oder Vorauskasse gesetzt haben.
 *
 * @param bezahltAm gewähltes Zahldatum; {@code null}, wenn keins gesendet wurde
 */
record Zahlungswahl(boolean bezahlt, LocalDate bezahltAm) {

    /**
     * @return {@code null}, wenn nichts gewählt wurde
     * @throws IllegalArgumentException bei einem anderen Wert als BEZAHLT oder OFFEN
     */
    static Zahlungswahl aus(BelegDto.UpdateRequest req) {
        if (req.getZahlungsstatus() == null) {
            return null;
        }
        return switch (req.getZahlungsstatus()) {
            case "BEZAHLT" -> new Zahlungswahl(true, req.getBezahltAm());
            case "OFFEN" -> new Zahlungswahl(false, null);
            default -> throw new IllegalArgumentException("Zahlungsstatus muss BEZAHLT oder OFFEN sein.");
        };
    }

    /** Setzt den Zahlstatus an Rechnung oder Gutschrift; andere Arten sind nie bezahlt und bleiben, wie sie sind. */
    void wendeAn(Beleg beleg, LieferantDokument dokument, BelegAenderungen aenderungen) {
        LieferantGeschaeftsdokument rechnung = dokument.getGeschaeftsdaten();
        if (rechnung == null || !KettenStand.istZahlbar(dokument.getTyp())) {
            return;
        }
        aenderungen.merke("Bezahlt", rechnung.getBezahlt(), bezahlt);
        LocalDate am = bezahlt ? zahldatum(beleg) : null;
        aenderungen.merke("Bezahlt am", rechnung.getBezahltAm(), am);
        if (bezahlt) {
            boolean warOffen = !Boolean.TRUE.equals(rechnung.getBezahlt());
            rechnung.setzeBezahltVonHand(true);
            rechnung.setBezahltAm(am);
            if (warOffen) {
                trageGezahltEin(beleg, rechnung, am);
            }
        } else {
            aenderungen.merke("Bereits gezahlt (KI)", Boolean.TRUE.equals(rechnung.getBereitsGezahlt()), false);
            rechnung.nimmBezahltZurueck();
        }
    }

    /**
     * Wie beim Bezahlen in den Offenen Posten gehört zum Haken der gezahlte Betrag, sonst zählte die Erfolgsanalyse bei
     * Skonto zu viel. Bares und Kassenbons sind voll bezahlt. Sonst ist es ein Vorschlag zum Zahldatum; nennt die
     * Rechnung Skonto, fragen die Offenen Posten nach.
     */
    private static void trageGezahltEin(Beleg beleg, LieferantGeschaeftsdokument rechnung, LocalDate am) {
        if (rechnung.getTatsaechlichGezahlt() != null || rechnung.getBetragBrutto() == null || rechnung.istGutschrift()) {
            return;
        }
        boolean voll = BelegZahlstand.istImmerBezahlt(beleg);
        rechnung.aendereGezahlt(voll ? rechnung.getBetragBrutto() : rechnung.vorschlagGezahlt(am));
        rechnung.setGezahltBestaetigen(!voll && rechnung.hatSkonto());
    }

    /** Die am Beleg festgehaltene Wahl, z. B. von vor dem Prüfen; {@code null}, wenn es keine gibt. */
    static Zahlungswahl gespeichert(Beleg beleg) {
        return beleg.getBezahlt() == null ? null : new Zahlungswahl(beleg.getBezahlt(), beleg.getBezahltAm());
    }

    /** Ohne Datum: Bar, Karte und jeder Kassenbon sind am Tag des Belegs gezahlt, alles andere gilt ab heute. */
    LocalDate zahldatum(Beleg beleg) {
        if (bezahltAm != null) {
            return bezahltAm;
        }
        boolean sofort = beleg.getBelegKategorie() == BelegKategorie.KASSE_AUSGABE
                || BelegPlatz.istKassenbon(beleg)
                || ZahlungsartMapper.giltAlsBezahlt(beleg.getZahlungsart());
        return sofort && beleg.getBelegDatum() != null ? beleg.getBelegDatum() : LocalDate.now();
    }
}
