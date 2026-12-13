package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.PageRequest;

/**
 * Auswahl für den Nachtrag fehlender Beträge ({@code FehlendeDokumentbetraegeNachtrag}):
 * nur nicht stornierte Dokumente der gewünschten Typen ohne Bruttobetrag, aufsteigend nach ID,
 * blockweise. Nur Dummy-Daten.
 */
@DataJpaTest
class AusgangsGeschaeftsDokumentOhneBetragRepositoryTest {

    private static final EnumSet<AusgangsGeschaeftsDokumentTyp> TYPEN = EnumSet.of(
            AusgangsGeschaeftsDokumentTyp.ANGEBOT,
            AusgangsGeschaeftsDokumentTyp.NACHTRAGSANGEBOT,
            AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG);

    private final AusgangsGeschaeftsDokumentRepository repository;

    @Autowired
    AusgangsGeschaeftsDokumentOhneBetragRepositoryTest(AusgangsGeschaeftsDokumentRepository repository) {
        this.repository = repository;
    }

    @Test
    void findetNurNichtStornierteDokumenteDerTypenOhneBruttobetrag() {
        Long abOhne = speichere("AB-1", AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, null, false);
        Long angebotOhne = speichere("AG-1", AusgangsGeschaeftsDokumentTyp.ANGEBOT, null, false);
        speichere("AB-2", AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, "119.00", false);
        speichere("AB-3", AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, null, true);
        speichere("AR-1", AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG, null, false);

        List<Long> ids = repository.findIdsOhneBruttoBetrag(TYPEN, 0L, PageRequest.of(0, 50));

        assertThat(ids).containsExactly(Math.min(abOhne, angebotOhne), Math.max(abOhne, angebotOhne));
    }

    @Test
    void liefertBlockweiseAbDerLetztenId() {
        Long erste = speichere("AB-4", AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, null, false);
        Long zweite = speichere("AB-5", AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, null, false);

        assertThat(repository.findIdsOhneBruttoBetrag(TYPEN, 0L, PageRequest.of(0, 1))).containsExactly(erste);
        assertThat(repository.findIdsOhneBruttoBetrag(TYPEN, erste, PageRequest.of(0, 1))).containsExactly(zweite);
        assertThat(repository.findIdsOhneBruttoBetrag(TYPEN, zweite, PageRequest.of(0, 1))).isEmpty();
    }

    private Long speichere(String nummer, AusgangsGeschaeftsDokumentTyp typ, String brutto, boolean storniert) {
        AusgangsGeschaeftsDokument d = new AusgangsGeschaeftsDokument();
        d.setDokumentNummer(nummer);
        d.setTyp(typ);
        d.setDatum(LocalDate.of(2026, 10, 1));
        d.setBetragBrutto(brutto != null ? new BigDecimal(brutto) : null);
        d.setStorniert(storniert);
        return repository.saveAndFlush(d).getId();
    }
}
