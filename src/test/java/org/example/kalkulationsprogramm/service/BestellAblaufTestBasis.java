package org.example.kalkulationsprogramm.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentPosition;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.PositionsArt;
import org.example.kalkulationsprogramm.dto.Bestellung.BestellungsUebersichtDto;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentRef;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentenKette;
import org.example.kalkulationsprogramm.service.beleg.DoppelSuche;
import org.example.kalkulationsprogramm.service.bestelluebersicht.KettenHinweise;
import org.example.kalkulationsprogramm.service.bestelluebersicht.PositionenZaehler;
import org.example.kalkulationsprogramm.service.bestelluebersicht.VergangeneBestellungenService;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;

import jakarta.persistence.EntityManager;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/** Bestellübersicht mit allen echten Diensten auf H2: vom Beleg über den Vorschlag bis zur Antwort. Alles erfunden. */
@DataJpaTest
@Import({ BestellungsUebersichtService.class, VergangeneBestellungenService.class, PositionenZaehler.class,
        org.example.kalkulationsprogramm.service.wareneingang.LieferungsstandKennzeichen.class,
        org.example.kalkulationsprogramm.service.wareneingang.WareneingangEinstellung.class,
        org.example.kalkulationsprogramm.service.SystemSettingsService.class,
        RechnungsVorschlagService.class, KettenVorschlagService.class, LieferantDokumentAbgleich.class,
        GespeichertePositionen.class, LieferantDokumentZuordnungService.class, BestellAblaufTestBasis.Dienste.class })
public abstract class BestellAblaufTestBasis {

    /** Fassungen, Gutschriften und ihre Vorschläge; auch für andere Tests, die die Übersicht brauchen. */
    @TestConfiguration
    @ComponentScan({ "org.example.kalkulationsprogramm.service.fassung",
            "org.example.kalkulationsprogramm.service.gutschrift" })
    @Import({ KettenHinweise.class, DoppelSuche.class })
    public static class Vorschlaege {
    }

    @TestConfiguration
    @Import(Vorschlaege.class)
    static class Dienste {
        @Bean
        ObjectMapper objectMapper() {
            return JsonMapper.builderWithJackson2Defaults().build();
        }
    }

    protected static final LocalDate TAG = LocalDate.now().minusDays(20);

    @Autowired protected EntityManager em;
    @Autowired protected BestellungsUebersichtService uebersicht;

    protected Lieferanten lieferant;

    @BeforeEach
    void legeLieferantAn() {
        lieferant = lieferant();
    }

    protected Lieferanten lieferant() {
        Lieferanten l = new Lieferanten();
        l.setLieferantenname("Muster Stahl GmbH " + UUID.randomUUID());
        em.persist(l);
        return l;
    }

    protected LieferantDokument beleg(LieferantDokumentTyp typ, String nummer, LocalDate datum, String netto,
            String brutto) {
        LieferantDokument d = new LieferantDokument();
        d.setLieferant(lieferant);
        d.setTyp(typ);
        d.setOriginalDateiname("beleg.pdf");
        d.setUploadDatum(LocalDateTime.now());
        LieferantGeschaeftsdokument gd = new LieferantGeschaeftsdokument();
        gd.setDokument(d);
        gd.setDokumentNummer(nummer);
        gd.setDokumentDatum(datum);
        gd.setBetragNetto(netto == null ? null : new BigDecimal(netto));
        gd.setBetragBrutto(brutto == null ? null : new BigDecimal(brutto));
        d.setGeschaeftsdaten(gd);
        em.persist(d);
        em.flush();
        return d;
    }

    protected LieferantDokumentPosition position(LieferantDokument beleg, PositionsArt art, String bezeichnung,
            String menge, String summe) {
        LieferantDokumentPosition p = new LieferantDokumentPosition();
        p.setGeschaeftsdokument(beleg.getGeschaeftsdaten());
        p.setPositionsArt(art);
        p.setPositionNr(1);
        p.setBezeichnung(bezeichnung);
        p.setMenge(new BigDecimal(menge));
        p.setGesamtpreisNetto(new BigDecimal(summe));
        em.persist(p);
        return p;
    }

    protected void fertig() {
        em.flush();
        em.clear();
    }

    protected BestellungsUebersichtDto lade() {
        fertig();
        return uebersicht.ladeUebersicht(EnumSet.allOf(LieferantDokumentTyp.class));
    }

    protected static DokumentRef ref(BestellungsUebersichtDto dto, LieferantDokument beleg) {
        return Stream.of(dto.offeneAnfragen(), dto.laufendeBestellungen(), dto.abgeschlossen()).flatMap(List::stream)
                .map(DokumentenKette::dokumente).flatMap(List::stream).filter(d -> d.id.equals(beleg.getId()))
                .findFirst().orElseThrow();
    }
}
