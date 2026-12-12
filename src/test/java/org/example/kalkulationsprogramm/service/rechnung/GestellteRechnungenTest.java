package org.example.kalkulationsprogramm.service.rechnung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Eine Definition „gestellte Rechnung“ für Rechnungsübersicht und Erfolgsanalyse. */
class GestellteRechnungenTest {

    private static AusgangsGeschaeftsDokument dokument(AusgangsGeschaeftsDokumentTyp typ) {
        AusgangsGeschaeftsDokument d = new AusgangsGeschaeftsDokument();
        d.setTyp(typ);
        return d;
    }

    @ParameterizedTest
    @EnumSource(value = AusgangsGeschaeftsDokumentTyp.class, names = { "RECHNUNG", "TEILRECHNUNG",
            "ABSCHLAGSRECHNUNG", "SCHLUSSRECHNUNG", "GUTSCHRIFT", "STORNO" })
    void rechnungstypenZaehlenSobaldGebucht(AusgangsGeschaeftsDokumentTyp typ) {
        AusgangsGeschaeftsDokument d = dokument(typ);
        d.setGebucht(true);

        assertThat(GestellteRechnungen.istGestellt(d)).isTrue();
    }

    @ParameterizedTest
    @EnumSource(value = AusgangsGeschaeftsDokumentTyp.class, names = { "ANGEBOT", "NACHTRAGSANGEBOT",
            "AUFTRAGSBESTAETIGUNG" })
    void angeboteUndAuftragsbestaetigungenSindKeineRechnungen(AusgangsGeschaeftsDokumentTyp typ) {
        AusgangsGeschaeftsDokument d = dokument(typ);
        d.setGebucht(true);

        assertThat(GestellteRechnungen.istGestellt(d)).isFalse();
    }

    @Test
    void entwurfZaehltNichtVersandteOderStornierteSchon() {
        AusgangsGeschaeftsDokument entwurf = dokument(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
        AusgangsGeschaeftsDokument versandt = dokument(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
        versandt.setVersandDatum(LocalDate.of(2026, 3, 1));
        AusgangsGeschaeftsDokument storniert = dokument(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
        storniert.setStorniert(true);

        assertThat(GestellteRechnungen.istGestellt(entwurf)).isFalse();
        assertThat(GestellteRechnungen.istGestellt(versandt)).isTrue();
        assertThat(GestellteRechnungen.istGestellt(storniert)).isTrue();
        assertThat(GestellteRechnungen.istGestellt(null)).isFalse();
    }

    @Test
    void imZeitraumFragtDieDatenbankMitDenRechnungstypenUndFiltertNachUnten() {
        AusgangsGeschaeftsDokumentRepository repository = mock(AusgangsGeschaeftsDokumentRepository.class);
        AusgangsGeschaeftsDokument gebucht = dokument(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
        gebucht.setGebucht(true);
        AusgangsGeschaeftsDokument angebot = dokument(AusgangsGeschaeftsDokumentTyp.ANGEBOT);
        angebot.setGebucht(true);
        LocalDate von = LocalDate.of(2025, 1, 1);
        LocalDate bis = LocalDate.of(2025, 12, 31);
        when(repository.findGestellteRechnungen(GestellteRechnungen.TYPEN, von, bis))
                .thenReturn(List.of(gebucht, angebot));

        assertThat(new GestellteRechnungen(repository).imZeitraum(von, bis)).containsExactly(gebucht);
    }

    @Test
    void projektKommtVomDokumentSonstVonDerAnfrage() {
        Projekt direkt = new Projekt();
        Projekt ueberAnfrage = new Projekt();
        Anfrage anfrage = new Anfrage();
        anfrage.setProjekt(ueberAnfrage);
        AusgangsGeschaeftsDokument mitProjekt = dokument(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
        mitProjekt.setProjekt(direkt);
        mitProjekt.setAnfrage(anfrage);
        AusgangsGeschaeftsDokument nurAnfrage = dokument(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
        nurAnfrage.setAnfrage(anfrage);

        assertThat(GestellteRechnungen.projektVon(mitProjekt)).isSameAs(direkt);
        assertThat(GestellteRechnungen.projektVon(nurAnfrage)).isSameAs(ueberAnfrage);
        assertThat(GestellteRechnungen.projektVon(dokument(AusgangsGeschaeftsDokumentTyp.RECHNUNG))).isNull();
    }
}
