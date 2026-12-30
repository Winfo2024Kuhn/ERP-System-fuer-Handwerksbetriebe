package org.example.kalkulationsprogramm.service.gutschrift;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentPosition;
import org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.PositionsArt;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.service.gutschrift.GutschriftAufteilung.Beleg;

/** Erfundene Rechnungen und Gutschriften, ohne Datenbank. */
final class GutschriftTestdaten {

    static final long RECHNUNG = 10;
    static final long GUTSCHRIFT = 20;

    private GutschriftTestdaten() {
    }

    static BigDecimal zahl(String wert) {
        return wert == null ? null : new BigDecimal(wert);
    }

    static Beleg beleg(long id, LieferantDokumentTyp typ, String netto, String brutto) {
        Lieferanten lieferant = new Lieferanten();
        lieferant.setId(5L);
        LieferantDokument d = new LieferantDokument();
        d.setId(id);
        d.setTyp(typ);
        d.setLieferant(lieferant);
        LieferantGeschaeftsdokument gd = new LieferantGeschaeftsdokument();
        gd.setId(id);
        gd.setDokument(d);
        gd.setDokumentNummer((typ == LieferantDokumentTyp.RECHNUNG ? "RE-" : "GU-") + id);
        gd.setDokumentDatum(LocalDate.of(2026, 3, 1).plusDays(id));
        gd.setBetragNetto(zahl(netto));
        gd.setBetragBrutto(zahl(brutto));
        d.setGeschaeftsdaten(gd);
        return new Beleg(d, new ArrayList<>(), new ArrayList<>());
    }

    static Beleg rechnung(String netto, String brutto) {
        return beleg(RECHNUNG, LieferantDokumentTyp.RECHNUNG, netto, brutto);
    }

    static Beleg gutschrift(String netto, String brutto) {
        return beleg(GUTSCHRIFT, LieferantDokumentTyp.GUTSCHRIFT, netto, brutto);
    }

    static Projekt projekt(long id) {
        Projekt p = new Projekt();
        p.setId(id);
        p.setBauvorhaben("Musterstraße " + id);
        return p;
    }

    static Kostenstelle kostenstelle(long id) {
        Kostenstelle k = new Kostenstelle();
        k.setId(id);
        k.setBezeichnung("Werkstatt " + id);
        return k;
    }

    static LieferantDokumentProjektAnteil anteil(Beleg beleg, Projekt projekt, Kostenstelle kostenstelle,
            String betrag, Integer prozent) {
        LieferantDokumentProjektAnteil a = new LieferantDokumentProjektAnteil();
        a.setDokument(beleg.dokument());
        a.setProjekt(projekt);
        a.setKostenstelle(kostenstelle);
        a.setProzent(prozent);
        a.setBerechneterBetrag(zahl(betrag));
        beleg.anteile().add(a);
        return a;
    }

    static LieferantDokumentPosition position(Beleg beleg, PositionsArt art, String bezeichnung, String summe,
            Projekt ziel) {
        LieferantDokumentPosition p = new LieferantDokumentPosition();
        List<LieferantDokumentPosition> liste = beleg.positionen();
        p.setId(beleg.dokument().getId() * 100 + liste.size());
        p.setGeschaeftsdokument(beleg.dokument().getGeschaeftsdaten());
        p.setPositionsArt(art);
        p.setBezeichnung(bezeichnung);
        p.setGesamtpreisNetto(zahl(summe));
        p.setProjekt(ziel);
        liste.add(p);
        return p;
    }
}
