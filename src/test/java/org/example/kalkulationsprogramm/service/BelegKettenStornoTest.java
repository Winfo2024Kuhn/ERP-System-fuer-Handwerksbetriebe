package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.endsWith;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.server.ResponseStatusException;

/** Storno eines festgeschriebenen Belegs, der in der Bestellkette steht: Danach zählen nur die neuen Kosten. */
@Import(KassenbuchAbschlussService.class)
class BelegKettenStornoTest extends BelegKettenTestBasis {

    @Autowired private KassenbuchAbschlussService abschluss;
    @MockitoBean private AusgangsGeschaeftsDokumentService ausgangsrechnungen;

    @ParameterizedTest
    @EnumSource(value = BelegKategorie.class, names = { "KASSE_AUSGABE", "BANK" })
    void stornoUndNeubuchung_nurDieNeuenKostenZaehlen(BelegKategorie kategorie) {
        Long lieferantId = lieferant("Muster GmbH");
        Long fuhrpark = kostenstelle("Fuhrpark");
        Long falsch = festgeschriebenInDerKette(lieferantId, kategorie, LieferantDokumentTyp.RECHNUNG);
        ordneDokumentZu(datenZu(falsch).getId(), fuhrpark, 100, null);
        assertThat(summe(fuhrpark, 2026)).isEqualByComparingTo("100.00");

        Long gegenbuchung = abschluss.storniere(falsch, "Falsch erfasst", null, null).gegenbuchung().getId();

        assertThat(summe(fuhrpark, 2026)).isEqualByComparingTo("0");
        assertThat(dokumentRepository.count()).isZero();
        assertThat(dokumentRepository.findByBelegId(gegenbuchung)).isEmpty();
        verify(auditService).protokolliereStornierung(any(), any(),
                contains("Aus den Bestellungen entfernt, samt Zuordnung der Kosten: Fuhrpark 100,00 €."), any());

        Long neu = beleg(kategorie, LieferantDokumentTyp.RECHNUNG);
        assertThat(aendern(neu, r -> r.setLieferantId(lieferantId)).getUebernahme()).isNotEqualTo("SCHON_VORHANDEN");
        ordneDokumentZu(datenZu(neu).getId(), fuhrpark, 100, null);

        assertThat(summe(fuhrpark, 2026)).isEqualByComparingTo("100.00");
        assertThat(anzahl(fuhrpark)).isEqualTo(1);
    }

    /** Am Lieferschein zählen Kosten am Beleg; auch die sind nach dem Storno weg, an Original und Gegenbuchung. */
    @Test
    void storno_kostenAmBelegEinesLieferscheins_fallenWeg() {
        Long fuhrpark = kostenstelle("Fuhrpark");
        Long belegId = festgeschriebenInDerKette(lieferant("Muster GmbH"), BelegKategorie.KASSE_AUSGABE,
                LieferantDokumentTyp.LIEFERSCHEIN);
        tx.executeWithoutResult(s -> belegRepository.findById(belegId).orElseThrow()
                .setKostenstelle(em.find(Kostenstelle.class, fuhrpark)));

        abschluss.storniere(belegId, "Falsch erfasst", null, null);

        assertThat(summe(fuhrpark, 2026)).isEqualByComparingTo("0");
        verify(auditService).protokolliereStornierung(any(), any(), contains("Kosten: Fuhrpark 100,00 €."), any());
    }

    /** Ein Kassenbon steht in keiner Kette, seine Kosten fallen beim Storno trotzdem weg. */
    @Test
    void storno_kostenAmKassenbon_fallenWeg() {
        Long fuhrpark = kostenstelle("Fuhrpark");
        Long bon = beleg(BelegKategorie.KASSE_AUSGABE, LieferantDokumentTyp.BELEG);
        tx.executeWithoutResult(s -> {
            var b = belegRepository.findById(bon).orElseThrow();
            b.setFestgeschrieben(true);
            b.setKostenstelle(em.find(Kostenstelle.class, fuhrpark));
        });

        abschluss.storniere(bon, "Falsch erfasst", null, null);

        assertThat(summe(fuhrpark, 2026)).isEqualByComparingTo("0");
        verify(auditService).protokolliereStornierung(any(), any(), contains("Zuordnung der Kosten entfernt: Fuhrpark 100,00 €."), any());
    }

    /** Die Zuordnung ist danach weg, deshalb steht im Verlauf, was sie war: Kostenstellen, Projekte und Beträge. */
    @Test
    void storno_verlaufZaehltJedeEntfernteZuordnungAuf() {
        Long belegId = festgeschriebenInDerKette(lieferant("Muster GmbH"), BelegKategorie.KASSE_AUSGABE,
                LieferantDokumentTyp.RECHNUNG);
        Long dokumentId = datenZu(belegId).getId();
        ordneDokumentZu(dokumentId, kostenstelle("Fuhrpark"), 60, null);
        ordneDokumentZu(dokumentId, kostenstelle("Werkstatt"), null, "15.50");
        Long projektId = tx.execute(s -> {
            Projekt projekt = new Projekt();
            projekt.setBauvorhaben("Muster-Geländer");
            projekt.setAuftragsnummer("2026/06/0001");
            projekt.setBruttoPreis(BigDecimal.ONE);
            projekt.setAnlegedatum(LocalDate.of(2026, 6, 1));
            em.persist(projekt);
            LieferantDokumentProjektAnteil anteil = new LieferantDokumentProjektAnteil();
            anteil.setDokument(dokumentRepository.findById(dokumentId).orElseThrow());
            anteil.setProjekt(projekt);
            anteil.setBerechneterBetrag(new BigDecimal("24.50"));
            em.persist(anteil);
            return projekt.getId();
        });

        abschluss.storniere(belegId, "Falsch erfasst", null, null);

        verify(auditService).protokolliereStornierung(any(), any(),
                contains("Kosten: Fuhrpark 60,00 €, Muster-Geländer 24,50 €, Werkstatt 15,50 €."), any());
        tx.executeWithoutResult(s -> em.remove(em.find(Projekt.class, projektId)));
    }

    @Test
    void storno_ohneZugeordneteKosten_nenntKeine() {
        Long belegId = festgeschriebenInDerKette(lieferant("Muster GmbH"), BelegKategorie.KASSE_AUSGABE,
                LieferantDokumentTyp.RECHNUNG);

        abschluss.storniere(belegId, "Falsch erfasst", null, null);

        verify(auditService).protokolliereStornierung(any(), any(), endsWith("Aus den Bestellungen entfernt."), any());
    }

    @Test
    void storno_kamAuchPerMail_dokumentBleibtMitKostenUndVerliertNurDenBeleg() {
        Long fuhrpark = kostenstelle("Fuhrpark");
        Long belegId = festgeschriebenInDerKette(lieferant("Muster GmbH"), BelegKategorie.KASSE_AUSGABE,
                LieferantDokumentTyp.RECHNUNG);
        Long dokumentId = datenZu(belegId).getId();
        ordneDokumentZu(dokumentId, fuhrpark, 100, null);
        tx.executeWithoutResult(s -> dokumentRepository.findById(dokumentId).orElseThrow()
                .setOriginalXmlDateiname("rechnung.xml"));

        abschluss.storniere(belegId, "Falsch erfasst", null, null);

        assertThat(dokumentRepository.findByBelegId(belegId)).isEmpty();
        assertThat(dokumentRepository.existsById(dokumentId)).isTrue();
        assertThat(summe(fuhrpark, 2026)).isEqualByComparingTo("100.00");
        verify(auditService).protokolliereStornierung(any(), any(), contains("Verbindung"), any());
    }

    @Test
    void storno_rechnungGenehmigt_409UndNichtsAendertSich() {
        Long belegId = festgeschriebenInDerKette(lieferant("Muster GmbH"), BelegKategorie.KASSE_AUSGABE,
                LieferantDokumentTyp.RECHNUNG);
        tx.executeWithoutResult(s -> dokumentRepository.findByBelegId(belegId).orElseThrow().getGeschaeftsdaten()
                .setGenehmigt(true));
        long belege = belegRepository.count();

        assertThatThrownBy(() -> abschluss.storniere(belegId, "Falsch erfasst", null, null))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode().value()).isEqualTo(409);
                    assertThat(e.getReason()).contains("genehmigt", "Offene Posten", "zurück");
                });

        assertThat(belegRepository.count()).isEqualTo(belege);
        assertThat(dokumentRepository.findByBelegId(belegId)).isPresent();
        tx.executeWithoutResult(s -> assertThat(belegRepository.findById(belegId).orElseThrow().istStorniert())
                .isFalse());
    }

    private Long festgeschriebenInDerKette(Long lieferantId, BelegKategorie kategorie, LieferantDokumentTyp art) {
        Long belegId = beleg(kategorie, art);
        aendern(belegId, r -> r.setLieferantId(lieferantId));
        tx.executeWithoutResult(s -> belegRepository.findById(belegId).orElseThrow().setFestgeschrieben(true));
        return belegId;
    }

    private Long beleg(BelegKategorie kategorie, LieferantDokumentTyp art) {
        return rechnungsBeleg(b -> {
            b.setStatus(BelegStatus.VALIDIERT);
            b.setBelegKategorie(kategorie);
            b.setDokumentTyp(art);
        });
    }
}
