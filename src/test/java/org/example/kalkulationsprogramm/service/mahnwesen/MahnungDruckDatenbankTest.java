package org.example.kalkulationsprogramm.service.mahnwesen;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.Mahnstufe;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.core.io.ClassPathResource;

import jakarta.persistence.EntityManager;

/** Mahnung per Post gegen eine echte (H2-)Datenbank: speichern, neu laden, drucken. Nur Dummy-Daten. */
@DataJpaTest(showSql = false)
class MahnungDruckDatenbankTest
{
    private static final LocalDate HEUTE = LocalDate.of(2026, 12, 28);

    @Autowired ProjektDokumentRepository dokumente;
    @Autowired FirmeninformationRepository firmen;
    @Autowired EntityManager em;
    @TempDir Path ordner;

    private ProjektGeschaeftsdokument dokument(String nummer)
    {
        ProjektGeschaeftsdokument d = new ProjektGeschaeftsdokument();
        d.setDokumentid(nummer);
        d.setOriginalDateiname(nummer + ".pdf");
        d.setGespeicherterDateiname(nummer + ".pdf");
        d.setGeschaeftsdokumentart("Rechnung");
        d.setBruttoBetrag(new BigDecimal("119.00"));
        d.setRechnungsdatum(HEUTE.minusDays(40));
        d.setFaelligkeitsdatum(HEUTE.minusDays(30));
        return d;
    }

    private Object spalte(String name, Long id)
    {
        return em.createNativeQuery("SELECT " + name + " FROM projekt_geschaeftsdokument WHERE id = :id")
                .setParameter("id", id).getSingleResult();
    }

    private void neuLaden()
    {
        em.flush();
        em.clear();
    }

    @Test
    void perPostUndDruckdatumKommenInDerDatenbankAn()
    {
        ProjektGeschaeftsdokument rechnung = dokumente.save(dokument("RE-1"));
        ProjektGeschaeftsdokument neu = dokument("RE-1-Z");
        neu.setGeschaeftsdokumentart("Mahnung");
        neu.setMahnstufe(Mahnstufe.ZAHLUNGSERINNERUNG);
        neu.setReferenzDokument(rechnung);
        neu.setPerPost(true);
        Long id = dokumente.save(neu).getId();
        neuLaden();

        assertThat(spalte("per_post", id)).isEqualTo(true);
        assertThat(spalte("gedruckt_am", id)).isNull();
        // Alles andere ist kein Brief.
        assertThat(spalte("per_post", rechnung.getId())).isEqualTo(false);

        MahnungPdfBau pdfBau = mock(MahnungPdfBau.class);
        when(pdfBau.entwurf(any())).thenAnswer(a -> new MahnungEntwurf(a.getArgument(0), null, Map.of()));
        when(pdfBau.pdf(any())).thenReturn(new byte[] { 1, 2 });
        Clock uhr = Clock.fixed(HEUTE.atTime(8, 0).atZone(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault());
        MahnungDruckService service = new MahnungDruckService(dokumente, firmen, pdfBau, uhr, ordner.toString());

        service.druckVorbereiten(id);
        neuLaden();
        ProjektGeschaeftsdokument vorbereitet = (ProjektGeschaeftsdokument) dokumente.findById(id).orElseThrow();
        assertThat(vorbereitet.getRechnungsdatum()).isEqualTo(HEUTE);
        assertThat(vorbereitet.getGedrucktAm()).isNull();
        assertThat(spalte("faelligkeitsdatum", id)).isNull();
        assertThat(ordner.resolve(vorbereitet.getGespeicherterDateiname())).exists();

        service.alsGedrucktMerken(id);
        neuLaden();
        ProjektGeschaeftsdokument gedruckt = (ProjektGeschaeftsdokument) dokumente.findById(id).orElseThrow();
        assertThat(gedruckt.isPerPost()).isTrue();
        assertThat(gedruckt.getGedrucktAm()).isEqualTo(HEUTE);
        assertThat(spalte("gedruckt_am", id).toString()).startsWith("2026-12-28");
        assertThat(gedruckt.getFaelligkeitsdatum()).isAfter(HEUTE);
    }

    private Long mahnung(String nummer, boolean perPost, LocalDate gedrucktAm, LocalDate gemailtAm)
    {
        ProjektGeschaeftsdokument m = dokument(nummer);
        m.setMahnstufe(Mahnstufe.ZAHLUNGSERINNERUNG);
        m.setPerPost(perPost);
        m.setGedrucktAm(gedrucktAm);
        m.setEmailVersandDatum(gemailtAm);
        return dokumente.save(m).getId();
    }

    /** Nur die UPDATEs: Ein ALTER TABLE schlösse auf H2 die Transaktion des Tests, die Spalte ist schon da. */
    private int datenschritteV497() throws Exception
    {
        String sql = new ClassPathResource("db/postgresql/migration/V497__mahnfrist_ab_druck.sql")
                .getContentAsString(StandardCharsets.UTF_8);
        int geaendert = 0;
        for (String befehl : sql.substring(sql.indexOf("\nUPDATE ")).split(";"))
        {
            if (!befehl.isBlank()) geaendert += em.createNativeQuery(befehl).executeUpdate();
        }
        return geaendert;
    }

    /** V497: Nur ungedruckte Briefe verlieren ihr Fälligkeitsdatum; ein zweiter Lauf ändert nichts. */
    @Test
    void migrationLeertNurDieFristUngedruckterBriefe() throws Exception
    {
        Long rechnung = dokumente.save(dokument("RE-2")).getId();
        Long ungedruckt = mahnung("RE-2-Z", true, null, null);
        Long gedruckt = mahnung("RE-3-Z", true, HEUTE, null);
        Long vonHandGemailt = mahnung("RE-4-Z", true, null, HEUTE);
        Long perEmail = mahnung("RE-5-Z", false, null, HEUTE);
        Long vonHandErfasst = mahnung("RE-6-Z", false, null, null);
        em.flush();

        assertThat(datenschritteV497()).isEqualTo(3);
        assertThat(datenschritteV497()).isZero();

        String bisher = HEUTE.minusDays(30).toString();
        assertThat(spalte("faelligkeitsdatum", ungedruckt)).isNull();
        // Das Datum auf der PDF geht nicht verloren.
        assertThat(spalte("frist_laut_brief", ungedruckt)).hasToString(bisher);
        assertThat(spalte("frist_laut_brief", vonHandGemailt)).hasToString(bisher);
        for (Long keinOffenerBrief : List.of(rechnung, gedruckt, perEmail, vonHandErfasst))
        {
            assertThat(spalte("frist_laut_brief", keinOffenerBrief)).isNull();
        }
        for (Long bleibt : List.of(rechnung, gedruckt, vonHandGemailt, perEmail, vonHandErfasst))
        {
            assertThat(spalte("faelligkeitsdatum", bleibt)).isNotNull();
        }
    }
}
