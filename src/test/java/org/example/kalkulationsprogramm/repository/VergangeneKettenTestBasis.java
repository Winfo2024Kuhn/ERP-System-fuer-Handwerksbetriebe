package org.example.kalkulationsprogramm.repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailAttachment;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.KostenstellenTyp;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentPosition;
import org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentenKette;
import org.example.kalkulationsprogramm.dto.Bestellung.KettenAbschluss;
import org.example.kalkulationsprogramm.service.BestellungsUebersichtService;
import org.example.kalkulationsprogramm.service.KettenVorschlagService;
import org.example.kalkulationsprogramm.service.RechnungsVorschlagService;
import org.example.kalkulationsprogramm.service.bestelluebersicht.KettenHinweise;
import org.example.kalkulationsprogramm.service.bestelluebersicht.PositionenZaehler;
import org.example.kalkulationsprogramm.service.bestelluebersicht.VergangeneBestellungenService;
import org.example.kalkulationsprogramm.service.bestelluebersicht.VergangeneBestellungenService.Filter;
import org.example.kalkulationsprogramm.service.fassung.FassungsKennzeichen;
import org.example.kalkulationsprogramm.service.fassung.FassungsVorschlagService;
import org.example.kalkulationsprogramm.service.gutschrift.GutschriftVorschlagService;
import org.example.kalkulationsprogramm.util.SeitenAnfrage;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;

/** Grunddaten und Handgriffe für {@link VergangeneKettenTestfaelle}: Ketten anlegen, zuordnen, Reiter laden. Alles erfunden. */
@Transactional
@Import({ BestellungsUebersichtService.class, VergangeneBestellungenService.class, PositionenZaehler.class,
        org.example.kalkulationsprogramm.service.wareneingang.LieferungsstandKennzeichen.class,
        org.example.kalkulationsprogramm.service.wareneingang.WareneingangEinstellung.class,
        org.example.kalkulationsprogramm.service.SystemSettingsService.class,
        KettenHinweise.class, FassungsKennzeichen.class })
abstract class VergangeneKettenTestBasis {

    static final Set<LieferantDokumentTyp> ALLE = EnumSet.allOf(LieferantDokumentTyp.class);
    static final LieferantDokumentTyp ANGEBOT = LieferantDokumentTyp.ANGEBOT;
    static final LieferantDokumentTyp AB = LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG;
    static final LieferantDokumentTyp LIEFERSCHEIN = LieferantDokumentTyp.LIEFERSCHEIN;
    static final LieferantDokumentTyp RECHNUNG = LieferantDokumentTyp.RECHNUNG;
    static final LieferantDokumentTyp GUTSCHRIFT = LieferantDokumentTyp.GUTSCHRIFT;

    @Autowired EntityManager em;
    @Autowired LieferantDokumentRepository dokumentRepository;
    @Autowired BestellungsUebersichtService uebersicht;
    @Autowired VergangeneBestellungenService vergangene;
    @MockitoBean RechnungsVorschlagService rechnungsVorschlagService;
    @MockitoBean FassungsVorschlagService fassungsVorschlagService;
    @MockitoBean GutschriftVorschlagService gutschriftVorschlagService;
    @MockitoBean KettenVorschlagService kettenVorschlagService;

    Lieferanten stahl;
    Lieferanten erika;
    Kostenstelle kostenstelle;

    @BeforeEach
    void grunddaten() {
        stahl = lieferant("Muster Stahl GmbH");
        erika = lieferant("Erika Müster KG");
        kostenstelle = new Kostenstelle();
        kostenstelle.setBezeichnung("Werkstatt " + UUID.randomUUID());
        kostenstelle.setTyp(KostenstellenTyp.values()[0]);
        em.persist(kostenstelle);
    }

    // ---------- Hilfen ----------

    /** Alle Treffer über alle Seiten. */
    List<DokumentenKette> alle(Set<LieferantDokumentTyp> sicht, Filter filter) {
        List<DokumentenKette> alle = new ArrayList<>();
        Seite<DokumentenKette> seite;
        int nummer = 0;
        do {
            seite = seite(sicht, filter, nummer++, 100);
            alle.addAll(seite.eintraege());
        } while (alle.size() < seite.gesamt());
        return alle;
    }

    List<DokumentenKette> alle(Filter filter) {
        return alle(ALLE, filter);
    }

    Seite<DokumentenKette> seite(Set<LieferantDokumentTyp> sicht, Filter filter, int seite, int groesse) {
        return vergangene.lade(sicht, filter, SeitenAnfrage.von(seite, groesse, 100, null));
    }

    static Filter suche(String text) {
        return new Filter(text, null, null, null, null);
    }

    static Filter zeitraum(LocalDate von, LocalDate bis) {
        return new Filter(null, von, bis, null, null);
    }

    static Filter nur(KettenAbschluss abschluss) {
        return new Filter(null, null, null, null, abschluss);
    }

    static String id(LieferantDokument dokument) {
        return String.valueOf(dokument.getId());
    }

    void fertig() {
        em.flush();
        em.clear();
    }

    Lieferanten lieferant(String name) {
        Lieferanten l = new Lieferanten();
        l.setLieferantenname(name + " " + UUID.randomUUID());
        em.persist(l);
        return l;
    }

    /** @param vorgaenger Dokumente, auf die das neue verweist */
    LieferantDokument dokument(LieferantDokumentTyp typ, String nummer, LocalDate datum,
            LieferantDokument... vorgaenger) {
        LieferantDokument d = new LieferantDokument();
        d.setLieferant(stahl);
        d.setTyp(typ);
        d.setOriginalDateiname("dokument.pdf");
        d.setUploadDatum(LocalDateTime.of(2026, 1, 2, 8, 0));
        d.getVerknuepfteDokumente().addAll(Arrays.asList(vorgaenger));
        if (nummer != null) {
            LieferantGeschaeftsdokument gd = new LieferantGeschaeftsdokument();
            gd.setDokument(d);
            gd.setDokumentNummer(nummer);
            gd.setDokumentDatum(datum);
            d.setGeschaeftsdaten(gd);
        }
        em.persist(d);
        return d;
    }

    void zuordnen(LieferantDokument dokument) {
        LieferantDokumentProjektAnteil anteil = new LieferantDokumentProjektAnteil();
        anteil.setDokument(dokument);
        anteil.setKostenstelle(kostenstelle);
        em.persist(anteil);
    }

    void positionen(LieferantDokument dokument, int anzahl) {
        if (dokument.getGeschaeftsdaten().getId() == null) {
            em.flush();
        }
        for (int i = 1; i <= anzahl; i++) {
            LieferantDokumentPosition p = new LieferantDokumentPosition();
            p.setGeschaeftsdokument(dokument.getGeschaeftsdaten());
            p.setPositionNr(i);
            p.setBezeichnung("Flachstahl " + i);
            em.persist(p);
        }
    }

    EmailAttachment anhang(String name) {
        Email mail = new Email();
        mail.setMessageId(UUID.randomUUID() + "@beispiel.invalid");
        mail.setDirection(EmailDirection.IN);
        em.persist(mail);
        EmailAttachment a = new EmailAttachment();
        a.setEmail(mail);
        a.setOriginalFilename(name);
        em.persist(a);
        return a;
    }
}
