package org.example.kalkulationsprogramm.service.mahnwesen;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.Mahnstufe;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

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
        assertThat(ordner.resolve(vorbereitet.getGespeicherterDateiname())).exists();

        service.alsGedrucktMerken(id);
        neuLaden();
        ProjektGeschaeftsdokument gedruckt = (ProjektGeschaeftsdokument) dokumente.findById(id).orElseThrow();
        assertThat(gedruckt.isPerPost()).isTrue();
        assertThat(gedruckt.getGedrucktAm()).isEqualTo(HEUTE);
        assertThat(spalte("gedruckt_am", id).toString()).startsWith("2026-12-28");
    }
}
