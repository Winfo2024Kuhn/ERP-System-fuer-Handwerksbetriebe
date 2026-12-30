package org.example.kalkulationsprogramm.service.erechnung;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.UUID;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantReklamation;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.WareneingangErgebnis;
import org.example.kalkulationsprogramm.domain.WareneingangKontrolle;
import org.example.kalkulationsprogramm.service.lieferantduplikat.DoppelZusammenfuehrung;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;

/** Doppelte Lieferscheine zusammenführen: Eine Wareneingangskontrolle geht dabei nie verloren. */
class DoppelMitWareneingangTest extends DoppelteBelegeTestBasis {

    private static final Authentication ADMIN = new TestingAuthenticationToken("max.mustermann", null);

    @Test
    void kontrolleZiehtZumBleibendenLieferschein() {
        var bleibt = lieferschein();
        var doppel = lieferschein();
        Long kontrolle = kontrolliere(doppel);

        assertThat(nummernDoppel().loesche(ADMIN).geloescht()).isEqualTo(1);

        assertThat(dokumentRepository.findById(doppel.getId())).isEmpty();
        assertThat(kontrollen.findeZuLieferschein(bleibt.getId())).get().extracting(WareneingangKontrolle::getId)
                .isEqualTo(kontrolle);
        assertThat(verlauf.findByKontrolle_IdOrderByAmDescIdDesc(kontrolle, Pageable.unpaged())).singleElement()
                .satisfies(v -> assertThat(v.getText()).contains("(Dokument " + bleibt.getId() + ")",
                        "(Dokument " + doppel.getId() + ")"));
    }

    @Test
    void reklamierterBleibtUndNimmtDieKontrolleDesAnderen() {
        var kontrolliert = lieferschein();
        var reklamiert = lieferschein();
        kontrolliere(kontrolliert);
        LieferantReklamation reklamation = new LieferantReklamation();
        reklamation.setLieferant(lieferant);
        reklamation.setLieferschein(reklamiert);
        reklamationRepository.saveAndFlush(reklamation);

        assertThat(nummernDoppel().loesche(ADMIN).geloescht()).isEqualTo(1);

        assertThat(kontrollen.existsByLieferscheinId(reklamiert.getId())).isTrue();
    }

    @Test
    void zweiKontrollenMussJemandVonHandPruefen() {
        kontrolliere(lieferschein());
        kontrolliere(lieferschein());

        var antwort = nummernDoppel().loesche(ADMIN);

        assertThat(antwort.geloescht()).isZero();
        assertThat(antwort.vonHandPruefen()).singleElement()
                .satisfies(g -> assertThat(g.grund()).isEqualTo(DoppelZusammenfuehrung.GRUND_MEHRERE_GEPFLEGT));
        assertThat(kontrollen.count()).isEqualTo(2);
    }

    private LieferantDokument lieferschein() {
        return beleg(LieferantDokumentTyp.LIEFERSCHEIN, "LS-1", "uuid_" + UUID.randomUUID() + ".pdf", null, false);
    }

    private Long kontrolliere(LieferantDokument lieferschein) {
        Mitarbeiter max = new Mitarbeiter();
        max.setVorname("Max");
        max.setNachname("Mustermann");
        max.setAktiv(true);
        WareneingangKontrolle kontrolle = new WareneingangKontrolle();
        kontrolle.setLieferschein(lieferschein);
        kontrolle.setMitarbeiter(mitarbeiterRepository.saveAndFlush(max));
        kontrolle.setVorgangId(UUID.randomUUID().toString());
        kontrolle.setKontrolliertAm(LocalDateTime.now());
        kontrolle.setErgebnis(WareneingangErgebnis.PASST);
        return kontrollen.saveAndFlush(kontrolle).getId();
    }
}
