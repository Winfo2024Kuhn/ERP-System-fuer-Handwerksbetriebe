package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.BelegKiAnalyseStatus;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.service.beleg.BelegKettenNachlauf;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Einmalige Übernahme alter Belege mit Lieferant in die Bestellkette, gegen eine echte (H2-)Datenbank. */
class BelegKettenNachlaufTest extends BelegKettenTestBasis {

    @Autowired private BelegKettenNachlauf nachlauf;

    @Test
    void altbelegGiltAlsBezahlt_ausserZahlungsartRechnung() {
        Long lieferantId = lieferant("Muster GmbH");
        Long bezahlt = alt(lieferantId, "RE-1", null);
        Long offen = alt(lieferantId, "RE-2", "Rechnung");
        Long bar = alt(lieferantId, "RE-3", "Bar");

        assertThat(nachlauf.laufe(nachlauf.hoechsteBelegId())).isTrue();

        assertThat(offenePosten()).containsExactly("RE-2");
        tx.executeWithoutResult(s -> {
            var dokument = dokumentRepository.findByBelegId(bezahlt).orElseThrow();
            assertThat(dokument.getTyp()).isEqualTo(LieferantDokumentTyp.RECHNUNG);
            assertThat(dokument.getGeschaeftsdaten().getBezahlt()).isTrue();
            assertThat(dokument.getGeschaeftsdaten().getBezahltAm()).isEqualTo(LocalDate.of(2026, 6, 10));
            assertThat(dokument.getGeschaeftsdaten().getBetragNetto()).isEqualByComparingTo("100.00");
            // Eingang wie gescannt, nicht heute.
            assertThat(dokument.getUploadDatum().toLocalDate()).isEqualTo(LocalDate.of(2026, 6, 12));
            assertThat(dokumentRepository.findByBelegId(offen)).isPresent();
            assertThat(dokumentRepository.findByBelegId(bar)).isPresent();
        });
    }

    @Test
    void zweiterLaufLegtNichtsNeuesAn() {
        alt(lieferant("Muster GmbH"), "RE-1", null);
        nachlauf.laufe(nachlauf.hoechsteBelegId());

        nachlauf.laufe(nachlauf.hoechsteBelegId());

        assertThat(dokumentRepository.count()).isEqualTo(1);
    }

    @Test
    void zugeordnetesOhneLieferantPrivatesUndDoppeltesBleibenWieSieSind() {
        Long lieferantId = lieferant("Muster GmbH");
        Long fuhrpark = kostenstelle("Fuhrpark");
        Long zugeordnet = alt(lieferantId, "RE-1", null);
        Long aufgeteilt = alt(lieferantId, "RE-2", null);
        Long ohneLieferant = alt(null, "RE-3", null);
        Long privat = alt(lieferantId, "RE-4", null);
        Long verworfen = alt(lieferantId, "RE-5", null);
        Long einnahme = alt(lieferantId, "RE-6", null);
        Long wirdAusgelesen = alt(lieferantId, "RE-7", null);
        tx.executeWithoutResult(s -> {
            belegRepository.findById(zugeordnet).orElseThrow().setKostenstelle(em.find(Kostenstelle.class, fuhrpark));
            em.persist(anteil(belegRepository.findById(aufgeteilt).orElseThrow(), fuhrpark, 60, null, 1));
            belegRepository.findById(privat).orElseThrow().setBelegKategorie(BelegKategorie.PRIVATENTNAHME);
            belegRepository.findById(verworfen).orElseThrow().setStatus(BelegStatus.VERWORFEN);
            belegRepository.findById(einnahme).orElseThrow().setBelegKategorie(BelegKategorie.KASSE_EINNAHME);
            belegRepository.findById(wirdAusgelesen).orElseThrow().setKiAnalyseStatus(BelegKiAnalyseStatus.LAEUFT);
        });

        nachlauf.laufe(nachlauf.hoechsteBelegId());

        assertThat(dokumentRepository.count()).isZero();
        tx.executeWithoutResult(s -> assertThat(belegRepository.findById(zugeordnet).orElseThrow().getKostenstelle()
                .getId()).isEqualTo(fuhrpark));
        assertThat(ohneLieferant).isNotNull();
    }

    @Test
    void dieselbeNummerNurEinmal_undNeuereBelegeBleibenDraussen() {
        Long lieferantId = lieferant("Muster GmbH");
        alt(lieferantId, "RE-1", null);
        alt(lieferantId, "RE-1", null);
        long bisId = nachlauf.hoechsteBelegId();
        Long neuer = alt(lieferantId, "RE-9", null);

        assertThat(nachlauf.laufe(bisId)).isTrue();

        assertThat(dokumentRepository.count()).isEqualTo(1);
        assertThat(dokumentRepository.findByBelegId(neuer)).isEmpty();
    }

    @Test
    void festgeschriebenerAltbeleg_kommtInDieKette_undBleibtSelbstUnveraendert() {
        Long id = alt(lieferant("Muster GmbH"), "RE-1", "Bar");
        Long version = tx.execute(s -> {
            var b = belegRepository.findById(id).orElseThrow();
            b.setFestgeschrieben(true);
            return belegRepository.saveAndFlush(b).getVersion();
        });

        nachlauf.laufe(nachlauf.hoechsteBelegId());

        tx.executeWithoutResult(s -> {
            assertThat(dokumentRepository.findByBelegId(id)).isPresent();
            var b = belegRepository.findById(id).orElseThrow();
            assertThat(b.getVersion()).isEqualTo(version);
            assertThat(b.getBetragBrutto()).isEqualByComparingTo(new BigDecimal("119.00"));
        });
    }

    /** Rechnungen kommen erst nach dem Prüfen in die Kette, alte Kassenbons gar nicht. */
    @Test
    void ungepruefteRechnungUndKassenbonBleibenDraussen() {
        Long lieferantId = lieferant("Muster GmbH");
        nochUngeprueft(alt(lieferantId, "RE-1", null));
        Long bon = alt(lieferantId, "RE-2", null);
        tx.executeWithoutResult(s -> belegRepository.findById(bon).orElseThrow()
                .setDokumentTyp(LieferantDokumentTyp.BELEG));

        assertThat(nachlauf.laufe(nachlauf.hoechsteBelegId())).isTrue();

        assertThat(dokumentRepository.count()).isZero();
    }

    private Long alt(Long lieferantId, String nummer, String zahlungsart) {
        return rechnungsBeleg(b -> {
            b.setBelegNummer(nummer);
            b.setZahlungsart(zahlungsart);
            b.setKiAnalyseStatus(BelegKiAnalyseStatus.DONE);
            b.setStatus(BelegStatus.VALIDIERT);
            if (lieferantId != null) {
                b.setLieferant(lieferantenRepository.findById(lieferantId).orElseThrow());
            }
        });
    }
}
