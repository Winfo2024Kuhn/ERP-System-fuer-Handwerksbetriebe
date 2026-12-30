package org.example.kalkulationsprogramm.service.nachkalkulation;

import java.math.BigDecimal;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.ArbeitsgangStundensatz;
import org.example.kalkulationsprogramm.domain.Artikel;
import org.example.kalkulationsprogramm.domain.ArtikelInProjekt;
import org.example.kalkulationsprogramm.domain.LieferantenArtikelPreise;
import org.example.kalkulationsprogramm.domain.Materialkosten;
import org.example.kalkulationsprogramm.domain.Verrechnungseinheit;
import org.example.kalkulationsprogramm.domain.Zeitbuchung;
import org.example.kalkulationsprogramm.repository.LieferantenanteilZeile;

/** Baut die Bestandteile einer Nachkalkulation für Tests (nur Dummy-Daten). */
public final class NachkalkulationTestDaten {

    private NachkalkulationTestDaten() {
    }

    public static Zeitbuchung zeit(String stunden, String satz) {
        Zeitbuchung zeit = new Zeitbuchung();
        zeit.setAnzahlInStunden(zahl(stunden));
        if (satz != null) {
            ArbeitsgangStundensatz stundensatz = new ArbeitsgangStundensatz();
            stundensatz.setSatz(zahl(satz));
            zeit.setArbeitsgangStundensatz(stundensatz);
        }
        return zeit;
    }

    public static Materialkosten handeintrag(String betrag) {
        Materialkosten material = new Materialkosten();
        material.setBetrag(zahl(betrag));
        return material;
    }

    /** Ware aus dem eigenen Lager; {@code preis} je Einheit. Gilt als erledigt ({@code bestellt}). */
    public static ArtikelInProjekt lagerartikel(int stueck, String preis) {
        ArtikelInProjekt artikel = artikel(Verrechnungseinheit.STUECK, preis);
        artikel.setStueckzahl(stueck);
        artikel.setBestellt(true);
        artikel.setAusLager(true);
        return artikel;
    }

    /** Abgehakte Bestellung: In {@code preisProStueck} steht schon die Summe. */
    public static ArtikelInProjekt bestellterArtikel(int stueck, String summe) {
        ArtikelInProjekt artikel = artikel(Verrechnungseinheit.STUECK, summe);
        artikel.setStueckzahl(stueck);
        artikel.setBestellt(true);
        return artikel;
    }

    public static ArtikelInProjekt artikel(Verrechnungseinheit einheit, String preis) {
        Artikel stamm = new Artikel();
        stamm.setVerrechnungseinheit(einheit);
        ArtikelInProjekt artikel = new ArtikelInProjekt();
        artikel.setArtikel(stamm);
        artikel.setPreisProStueck(zahl(preis));
        return artikel;
    }

    public static LieferantenArtikelPreise preisstand(String preis) {
        LieferantenArtikelPreise stand = new LieferantenArtikelPreise();
        stand.setPreis(zahl(preis));
        return stand;
    }

    public static LieferantenanteilZeile anteil(long projektId, long dokumentId, Integer prozent, String gespeichert,
            String netto) {
        return new LieferantenanteilZeile(projektId, dokumentId, prozent, zahl(gespeichert), zahl(netto),
                LieferantDokumentTyp.RECHNUNG);
    }

    private static BigDecimal zahl(String wert) {
        return wert == null ? null : new BigDecimal(wert);
    }
}
