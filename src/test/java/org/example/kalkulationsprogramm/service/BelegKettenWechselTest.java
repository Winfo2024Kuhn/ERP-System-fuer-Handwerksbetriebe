package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.function.Consumer;

import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.LieferantReklamation;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Lieferant und Art laufen am Beleg und am Lieferanten-Dokument nie auseinander, auch nicht bei Bezahltem. */
class BelegKettenWechselTest extends BelegKettenTestBasis {

    @Test
    void bezahltUndGeprueft_lieferantWechseltMit_undFindetSeineNeueKette() {
        Long[] neu = lieferantMitLieferschein();
        Long belegId = bezahltUndGeprueft(lieferant("Beispiel GmbH"));
        tx.executeWithoutResult(s -> dokument(belegId).getGeschaeftsdaten().setReferenzNummer("LS-31000555"));

        BelegDto.Response antwort = aendern(belegId, r -> r.setLieferantId(neu[0]));

        assertThat(antwort.getUebernahme()).isEqualTo("BESTELLUNGEN");
        pruefe(belegId, d -> {
            assertThat(d.getLieferant().getId()).isEqualTo(neu[0]);
            assertThat(d.getGeschaeftsdaten().getBezahlt()).isTrue();
            assertThat(d.getVerknuepfteDokumente()).extracting(LieferantDokument::getId).containsExactly(neu[1]);
        });
    }

    @Test
    void bezahltUndGeprueft_lieferantWechseltMit_abweichenderBetragBleibt() {
        Long belegId = bezahltUndGeprueft(lieferant("Muster GmbH"));
        Long anderer = lieferant("Beispiel GmbH");

        BelegDto.Response antwort = aendern(belegId, r -> {
            r.setLieferantId(anderer);
            r.setBetragBrutto(new BigDecimal("500.00"));
            r.setBelegNummer("RE-9");
        });

        assertThat(antwort.getUebernahme()).isEqualTo("UNVERAENDERT");
        pruefe(belegId, d -> {
            assertThat(d.getLieferant().getId()).isEqualTo(anderer);
            assertThat(d.getGeschaeftsdaten().getBetragBrutto()).isEqualByComparingTo("119.00");
            assertThat(d.getGeschaeftsdaten().getDokumentNummer()).isEqualTo("RE-1");
        });
    }

    @Test
    void bezahltUndGeprueft_nummerGibtEsBeimNeuenLieferantenSchon_nichtsDoppelt() {
        Long anderer = lieferant("Beispiel GmbH");
        Long vorhanden = rechnungsBeleg(b -> { });
        aendern(vorhanden, r -> r.setLieferantId(anderer));
        Long belegId = bezahltUndGeprueft(lieferant("Muster GmbH"));

        // Am Dokument bleibt RE-1 stehen, deshalb zählt diese Nummer und nicht die neue vom Beleg.
        BelegDto.Response antwort = aendern(belegId, r -> {
            r.setLieferantId(anderer);
            r.setBelegNummer("RE-9");
        });

        assertThat(antwort.getUebernahme()).isEqualTo("SCHON_VORHANDEN");
        tx.executeWithoutResult(s -> {
            assertThat(dokumentRepository.findByBelegId(belegId)).isEmpty();
            assertThat(dokumentRepository.findByBelegId(vorhanden)).isPresent();
        });
    }

    @ParameterizedTest
    @ValueSource(strings = { "ANGEBOT", "AUFTRAGSBESTAETIGUNG", "LIEFERSCHEIN" })
    void bezahltUndGeprueft_andereArt_istDanachWederBezahltNochOffen(String art) {
        Long belegId = bezahltUndGeprueft(lieferant("Muster GmbH"));

        BelegDto.Response antwort = aendern(belegId, r -> {
            r.setDokumentTyp(art);
            r.setBetragBrutto(new BigDecimal("500.00"));
        });

        // Nichts mehr bezahlt, also gibt es auch keinen Grund, den Betrag festzuhalten.
        assertThat(antwort.getUebernahme()).isEqualTo("BESTELLUNGEN");
        assertThat(offenePosten()).isEmpty();
        pruefe(belegId, d -> {
            LieferantGeschaeftsdokument g = d.getGeschaeftsdaten();
            assertThat(d.getTyp()).isEqualTo(LieferantDokumentTyp.valueOf(art));
            assertThat(g.getBezahlt()).isFalse();
            assertThat(g.getBereitsGezahlt()).isFalse();
            assertThat(g.getBezahltAm()).isNull();
            assertThat(g.getTatsaechlichGezahlt()).isNull();
            assertThat(g.getBetragBrutto()).isEqualByComparingTo("500.00");
        });
    }

    @Test
    void bezahltUndGeprueft_ausRechnungWirdGutschrift_bleibtBezahltOhneGezahltenBetrag() {
        Long belegId = bezahltUndGeprueft(lieferant("Muster GmbH"));

        assertThat(aendern(belegId, r -> r.setDokumentTyp("GUTSCHRIFT")).getUebernahme()).isEqualTo("BESTELLUNGEN");

        pruefe(belegId, d -> {
            assertThat(d.getTyp()).isEqualTo(LieferantDokumentTyp.GUTSCHRIFT);
            assertThat(d.getGeschaeftsdaten().getBezahlt()).isTrue();
            assertThat(d.getGeschaeftsdaten().getTatsaechlichGezahlt()).isNull();
        });
    }

    /** Bei Bar fragt das Prüf-Fenster nicht nach und schickt keinen Zahlungsstatus. */
    @Test
    void ausLieferscheinWirdRechnung_barBezahltesStehtNichtInOffenePosten() {
        Long lieferantId = lieferant("Muster GmbH");
        Long bar = rechnungsBeleg(b -> {
            b.setDokumentTyp(LieferantDokumentTyp.LIEFERSCHEIN);
            b.setZahlungsart("Bar");
        });
        Long ueberweisung = rechnungsBeleg(b -> {
            b.setDokumentTyp(LieferantDokumentTyp.LIEFERSCHEIN);
            b.setBelegNummer("RE-2");
            b.setZahlungsart("Überweisung");
        });
        aendern(bar, r -> r.setLieferantId(lieferantId));
        aendern(ueberweisung, r -> r.setLieferantId(lieferantId));

        aendern(bar, r -> r.setDokumentTyp("RECHNUNG"));
        aendern(ueberweisung, r -> r.setDokumentTyp("RECHNUNG"));

        assertThat(offenePosten()).containsExactly("RE-2");
        pruefe(bar, d -> assertThat(d.getGeschaeftsdaten().getBezahltAm()).isEqualTo(LocalDate.of(2026, 6, 10)));
    }

    @Test
    void zugeordnet_wechselVonLieferantOderArtWirdAbgelehnt_undNichtsAendertSich() {
        Long muster = lieferant("Muster GmbH");
        Long anderer = lieferant("Beispiel GmbH");
        Long belegId = bezahltUndGeprueft(muster);
        ordneZu(belegId);

        assertKonflikt(() -> aendern(belegId, r -> r.setLieferantId(anderer)), "zugeordnet");
        assertKonflikt(() -> aendern(belegId, r -> r.setDokumentTyp("LIEFERSCHEIN")), "zugeordnet");
        assertKonflikt(() -> aendern(belegId, r -> r.setDokumentTyp("GUTSCHRIFT")), "zugeordnet");

        pruefe(belegId, d -> {
            assertThat(d.getLieferant().getId()).isEqualTo(muster);
            assertThat(d.getTyp()).isEqualTo(LieferantDokumentTyp.RECHNUNG);
            assertThat(d.getBeleg().getLieferant().getId()).isEqualTo(muster);
            assertThat(d.getProjektAnteile()).hasSize(1);
        });
    }

    /** Kosten an einem Angebot sind aus einer alten Zuordnung mitgewandert; als Rechnung sind sie richtig. */
    @Test
    void zugeordnetesAngebot_darfRechnungWerden() {
        Long belegId = rechnungsBeleg(b -> b.setDokumentTyp(LieferantDokumentTyp.ANGEBOT));
        aendern(belegId, r -> r.setLieferantId(lieferant("Muster GmbH")));
        ordneZu(belegId);

        aendern(belegId, r -> r.setDokumentTyp("RECHNUNG"));

        pruefe(belegId, d -> assertThat(d.getProjektAnteile()).hasSize(1));
    }

    @Test
    void reklamierterLieferschein_wechselWirdAbgelehnt() {
        Long muster = lieferant("Muster GmbH");
        Long anderer = lieferant("Beispiel GmbH");
        Long belegId = rechnungsBeleg(b -> b.setDokumentTyp(LieferantDokumentTyp.LIEFERSCHEIN));
        aendern(belegId, r -> r.setLieferantId(muster));
        Long reklamation = tx.execute(s -> {
            LieferantReklamation r = new LieferantReklamation();
            r.setLieferant(dokument(belegId).getLieferant());
            r.setLieferschein(dokument(belegId));
            r.setErstelltAm(LocalDateTime.of(2026, 6, 13, 8, 0));
            r.setBeschreibung("Falsche Menge");
            em.persist(r);
            return r.getId();
        });
        try {
            assertKonflikt(() -> aendern(belegId, r -> r.setLieferantId(anderer)), "Reklamation");
            assertKonflikt(() -> aendern(belegId, r -> r.setDokumentTyp("RECHNUNG")), "Reklamation");
        } finally {
            tx.executeWithoutResult(s -> em.remove(em.find(LieferantReklamation.class, reklamation)));
        }
    }

    // ---------- Hilfen ----------

    private Long bezahltUndGeprueft(Long lieferantId) {
        Long id = rechnungsBeleg(b -> { });
        aendern(id, r -> {
            r.setLieferantId(lieferantId);
            r.setStatus(BelegStatus.VALIDIERT.name());
            r.setZahlungsstatus("BEZAHLT");
            r.setBezahltAm(LocalDate.of(2026, 6, 11));
        });
        return id;
    }

    private void ordneZu(Long belegId) {
        Long fuhrpark = kostenstelle("Fuhrpark");
        tx.executeWithoutResult(s -> {
            LieferantDokumentProjektAnteil a = new LieferantDokumentProjektAnteil();
            a.setDokument(dokument(belegId));
            a.setKostenstelle(em.find(Kostenstelle.class, fuhrpark));
            a.setProzent(100);
            em.persist(a);
        });
    }

    private LieferantDokument dokument(Long belegId) {
        return dokumentRepository.findByBelegId(belegId).orElseThrow();
    }

    private void pruefe(Long belegId, Consumer<LieferantDokument> pruefung) {
        tx.executeWithoutResult(s -> pruefung.accept(dokument(belegId)));
    }

    private static void assertKonflikt(org.assertj.core.api.ThrowableAssert.ThrowingCallable aufruf, String wort) {
        assertThatThrownBy(aufruf).isInstanceOfSatisfying(ResponseStatusException.class, e -> {
            assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
            assertThat(e.getReason()).contains(wort);
        });
    }
}
