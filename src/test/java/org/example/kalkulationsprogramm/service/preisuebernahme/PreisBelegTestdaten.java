package org.example.kalkulationsprogramm.service.preisuebernahme;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;

import org.example.kalkulationsprogramm.domain.Artikel;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentPosition;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.LieferantenArtikelPreise;
import org.example.kalkulationsprogramm.domain.PositionsArt;
import org.example.kalkulationsprogramm.domain.PreisQuelle;
import org.example.kalkulationsprogramm.domain.Verrechnungseinheit;

import jakarta.persistence.EntityManager;

/**
 * Legt Lieferanten, Artikel mit Preisstand und gespeicherte Belege samt Positionen an – für die
 * Datenbank-Tests der Preisübernahme (H2 und PostgreSQL). Nur Dummy-Daten.
 */
public final class PreisBelegTestdaten {

    private final EntityManager em;

    public PreisBelegTestdaten(EntityManager em) {
        this.em = em;
    }

    public Lieferanten lieferant(String name) {
        Lieferanten lieferant = new Lieferanten();
        lieferant.setLieferantenname(name);
        em.persist(lieferant);
        return lieferant;
    }

    public Artikel artikel(String name, Verrechnungseinheit einheit) {
        Artikel artikel = new Artikel();
        artikel.setProduktname(name);
        artikel.setVerrechnungseinheit(einheit);
        em.persist(artikel);
        return artikel;
    }

    /** Aktueller Preisstand des Lieferanten für den Artikel. */
    public LieferantenArtikelPreise preis(Artikel artikel, Lieferanten lieferant, String nummer, String preis,
            LocalDate stand) {
        LieferantenArtikelPreise zeile = new LieferantenArtikelPreise();
        zeile.setArtikel(artikel);
        zeile.setLieferant(lieferant);
        zeile.setExterneArtikelnummer(nummer);
        zeile.setPreis(new BigDecimal(preis));
        zeile.setPreisAenderungsdatum(datum(stand));
        zeile.setQuelle(PreisQuelle.MANUELL);
        zeile.setAktuell(true);
        em.persist(zeile);
        return zeile;
    }

    /** Gespeicherter Beleg mit Geschäftsdaten; eingegangen am Belegdatum. */
    public LieferantDokument beleg(Lieferanten lieferant, LieferantDokumentTyp typ, String nummer,
            LocalDate belegDatum) {
        return beleg(lieferant, typ, nummer, belegDatum, belegDatum == null ? LocalDateTime.of(2026, 9, 1, 8, 0)
                : belegDatum.atTime(8, 0));
    }

    public LieferantDokument beleg(Lieferanten lieferant, LieferantDokumentTyp typ, String nummer,
            LocalDate belegDatum, LocalDateTime eingang) {
        LieferantDokument dokument = new LieferantDokument();
        dokument.setLieferant(lieferant);
        dokument.setTyp(typ);
        dokument.setUploadDatum(eingang);
        dokument.setOriginalDateiname("beleg.pdf");
        LieferantGeschaeftsdokument gd = new LieferantGeschaeftsdokument();
        gd.setDokument(dokument);
        gd.setDokumentNummer(nummer);
        gd.setDokumentDatum(belegDatum);
        dokument.setGeschaeftsdaten(gd);
        em.persist(dokument);
        return dokument;
    }

    public LieferantDokumentPosition position(LieferantDokument beleg, int nr, PositionsArt art, String nummer,
            String bezeichnung, String preis, String preiseinheit) {
        LieferantDokumentPosition position = new LieferantDokumentPosition();
        position.setGeschaeftsdokument(beleg.getGeschaeftsdaten());
        position.setPositionNr(nr);
        position.setPositionsArt(art);
        position.setExterneArtikelnummer(nummer);
        position.setBezeichnung(bezeichnung);
        position.setEinzelpreis(preis == null ? null : new BigDecimal(preis));
        position.setPreiseinheit(preiseinheit);
        position.setMengeneinheit("kg");
        em.persist(position);
        return position;
    }

    public LieferantDokumentPosition ware(LieferantDokument beleg, String nummer, String bezeichnung, String preis) {
        return position(beleg, 1, PositionsArt.WARE, nummer, bezeichnung, preis, "1 kg");
    }

    public static Date datum(LocalDate tag) {
        return tag == null ? null : Date.from(tag.atStartOfDay(ZoneId.systemDefault()).toInstant());
    }
}
