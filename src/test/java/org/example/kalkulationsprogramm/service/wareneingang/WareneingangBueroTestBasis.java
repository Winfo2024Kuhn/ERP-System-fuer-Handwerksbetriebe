package org.example.kalkulationsprogramm.service.wareneingang;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.WareneingangFoto;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.BerichtigungEingabe;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.KlaerungEingabe;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.Nachweis;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.Position;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.PositionBerichtigung;
import org.example.kalkulationsprogramm.dto.offeneposten.ZurueckgestelltDto;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.LieferantBildService;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

/** Max kontrolliert in der Werkstatt am Handy, Erika arbeitet im Büro. Nur Dummy-Daten. */
abstract class WareneingangBueroTestBasis extends WareneingangTestBasis {

    static final Set<LieferantDokumentTyp> ALLE = EnumSet.allOf(LieferantDokumentTyp.class);
    static final Authentication BUERO = new UsernamePasswordAuthenticationToken("erika", null, List.of());

    @Autowired MangelKlaerung klaerung;
    @Autowired KontrolleBerichtigung berichtigung;
    @Autowired ReklamationAenderung reklamationen;
    @Autowired WareneingangListe liste;
    @Autowired NachweisAbfrage nachweise;
    @Autowired RechnungsRueckstellung rueckstellung;
    @Autowired LieferantGeschaeftsdokumentRepository geschaeftsdaten;
    @Autowired LieferantBildService bilder;

    @BeforeEach
    void erikaIstAngemeldet() {
        doAnswer(a -> Optional.of(em.find(Mitarbeiter.class, erika))).when(angemeldet).handelnderMitarbeiter(any());
    }

    Nachweis nachweis(Long lieferung) {
        return nachweise.lade(lieferung, null, ALLE, true);
    }

    void klaere(Long lieferung, String ergebnis) {
        klaerung.klaere(lieferung, erika, new KlaerungEingabe(version(lieferung), ergebnis, null));
    }

    long version(Long lieferung) {
        return nachweis(lieferung).kontrolle().version();
    }

    Position zeile(Long lieferung, String bezeichnung) {
        return nachweis(lieferung).positionen().stream().filter(p -> p.bezeichnung().equals(bezeichnung)).findFirst()
                .orElseThrow();
    }

    void berichtige(Long lieferung, String grund, PositionBerichtigung... positionen) {
        berichtigung.berichtige(lieferung, erika,
                new BerichtigungEingabe(version(lieferung), grund, Arrays.asList(positionen)));
    }

    PositionBerichtigung neu(Long lieferung, String bezeichnung, String angekommen, String mangel, String bemerkung) {
        return new PositionBerichtigung(zeile(lieferung, bezeichnung).id(),
                angekommen == null ? null : new BigDecimal(angekommen), mangel, bemerkung);
    }

    /** @return ID des Bilds */
    Long fotografiere(Long lieferung, String bezeichnung) throws IOException {
        Long foto = fotos.speichere(max, nachweis(lieferung).kontrolle().id(), UUID.randomUUID(),
                zeile(lieferung, bezeichnung).id(), new MockMultipartFile("datei", "f.png", "image/png",
                        new byte[] {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10})).id();
        return tx.execute(s -> em.find(WareneingangFoto.class, foto).getBild().getId());
    }

    List<String> verlauf(Long lieferung) {
        return nachweis(lieferung).verlauf().stream().map(e -> e.art() + " " + e.von() + ": " + e.text()).toList();
    }

    ZurueckgestelltDto zurueckgestellt(Long rechnung) {
        return tx.execute(s -> rueckstellung.fuer(geschaeftsdaten.findAllById(List.of(rechnung)))).get(rechnung);
    }

    void bezahlt(Long rechnung) {
        aendere(rechnung, d -> d.getGeschaeftsdaten().setBezahlt(true));
    }

    void datum(Long dokument, LocalDate datum) {
        aendere(dokument, d -> d.getGeschaeftsdaten().setDokumentDatum(datum));
    }

    void hochgeladen(Long dokument, LocalDateTime wann) {
        aendere(dokument, d -> d.setUploadDatum(wann));
    }

    Long projekt(String bauvorhaben) {
        Projekt p = new Projekt();
        p.setBauvorhaben(bauvorhaben);
        p.setAuftragsnummer("T-" + bauvorhaben);
        p.setAnlegedatum(LocalDate.of(2026, 9, 1));
        p.setBruttoPreis(BigDecimal.ONE);
        return speichere(p).getId();
    }

    void ordneZu(Long dokument, Long projekt) {
        tx.executeWithoutResult(s -> {
            LieferantDokumentProjektAnteil anteil = new LieferantDokumentProjektAnteil();
            anteil.setDokument(em.find(LieferantDokument.class, dokument));
            anteil.setProjekt(em.find(Projekt.class, projekt));
            anteil.setProzent(50);
            em.persist(anteil);
        });
    }

    /** Positionsaufteilung: Diese Zeile der Rechnung gehört zum Projekt. */
    void ordneZeileZu(Long rechnung, String bezeichnung, Long projekt) {
        tx.executeWithoutResult(s -> em.createQuery("UPDATE LieferantDokumentPosition p SET p.projekt.id = :projekt "
                + "WHERE p.geschaeftsdokument.id = :rechnung AND p.bezeichnung = :text")
                .setParameter("projekt", projekt).setParameter("rechnung", rechnung)
                .setParameter("text", bezeichnung).executeUpdate());
    }

    long abfragen(Runnable was) {
        var statistik = em.getEntityManagerFactory().unwrap(org.hibernate.SessionFactory.class).getStatistics();
        statistik.setStatisticsEnabled(true);
        statistik.clear();
        was.run();
        long anzahl = statistik.getPrepareStatementCount();
        statistik.setStatisticsEnabled(false);
        return anzahl;
    }
}
