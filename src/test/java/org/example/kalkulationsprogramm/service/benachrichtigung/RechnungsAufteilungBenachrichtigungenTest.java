package org.example.kalkulationsprogramm.service.benachrichtigung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungEintragDto;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungErledigtRequest;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.security.core.Authentication;

import jakarta.validation.Validation;

/** Mit echter Abfrage; nur das Recht ist nachgestellt. Nur Dummy-Daten. */
@DataJpaTest
class RechnungsAufteilungBenachrichtigungenTest {

    private static final LocalDateTime SEIT = LocalDateTime.of(2026, 12, 31, 9, 0);

    @Autowired private TestEntityManager em;
    @Autowired private LieferantGeschaeftsdokumentRepository geschaeftsdokumente;

    private final LieferantDokumentZugriffService zugriff = mock(LieferantDokumentZugriffService.class);
    private final Authentication auth = mock(Authentication.class);
    private RechnungsAufteilungBenachrichtigungen quelle;
    private Lieferanten lieferant;

    @BeforeEach
    void anlegen() {
        quelle = new RechnungsAufteilungBenachrichtigungen(geschaeftsdokumente, zugriff);
        lieferant = new Lieferanten();
        lieferant.setLieferantenname("Muster Stahl GmbH");
        em.persist(lieferant);
        darf(LieferantDokumentTyp.values());
    }

    private void darf(LieferantDokumentTyp... typen) {
        Set<LieferantDokumentTyp> sichtbar = EnumSet.noneOf(LieferantDokumentTyp.class);
        sichtbar.addAll(List.of(typen));
        when(zugriff.sichtbareTypen(null, auth)).thenReturn(Optional.of(sichtbar));
    }

    private LieferantGeschaeftsdokument beleg(LieferantDokumentTyp typ, String nummer, LocalDateTime seit) {
        LieferantDokument d = new LieferantDokument();
        d.setLieferant(lieferant);
        d.setTyp(typ);
        d.setUploadDatum(SEIT);
        d.setOriginalDateiname("scan.pdf");
        LieferantGeschaeftsdokument daten = new LieferantGeschaeftsdokument();
        daten.setDokument(d);
        daten.setDokumentNummer(nummer);
        daten.setAufteilungPruefenSeit(seit);
        d.setGeschaeftsdaten(daten);
        em.persistAndFlush(d);
        return daten;
    }

    private List<BenachrichtigungEintragDto> eintraege() {
        var q = quelle.rechnungen(auth);
        return q.eintraege().stream().map(q.anzeige()).toList();
    }

    @Test
    void nurMitRechtAufRechnungenOderGutschriften() {
        when(zugriff.sichtbareTypen(null, auth)).thenReturn(Optional.empty());
        assertThat(quelle.darfSehen(auth)).isFalse();
        darf(LieferantDokumentTyp.LIEFERSCHEIN, LieferantDokumentTyp.WERKSTOFFZEUGNIS);
        assertThat(quelle.darfSehen(auth)).isFalse();
        darf(LieferantDokumentTyp.GUTSCHRIFT);
        assertThat(quelle.darfSehen(auth)).isTrue();
        darf(LieferantDokumentTyp.RECHNUNG);
        assertThat(quelle.darfSehen(auth)).isTrue();
    }

    @Test
    void eintragOeffnetDasDokumentBeimLieferanten() {
        Long id = beleg(LieferantDokumentTyp.RECHNUNG, "RE-1", SEIT).getId();

        var ergebnis = quelle.rechnungen(auth);
        var eintrag = eintraege().getFirst();

        assertThat(ergebnis.typ()).isEqualTo("RECHNUNGEN_NEU_AUFTEILEN");
        assertThat(ergebnis.label()).isEqualTo("Rechnungen neu aufteilen");
        assertThat(ergebnis.icon()).isEqualTo("Split");
        assertThat(eintrag.id()).isEqualTo("RECHNUNG_NEU_AUFTEILEN:" + id + "-1798707600000");
        assertThat(eintrag.type()).isEqualTo("RECHNUNG_NEU_AUFTEILEN");
        assertThat(eintrag.title()).isEqualTo("Muster Stahl GmbH – RE-1");
        assertThat(eintrag.subtitle()).isEqualTo("Neu ausgelesen. Bitte teile die Positionen neu auf.");
        assertThat(eintrag.timestamp()).startsWith("2026-12-31T09:00");
        assertThat(eintrag.link()).isEqualTo("/lieferanten?lieferantId=" + lieferant.getId()
                + "&tab=dokumente&dokument=" + id);
        assertThat(BenachrichtigungService.KATEGORIEN).contains(ergebnis.typ());
        try (var pruefer = Validation.buildDefaultValidatorFactory()) {
            assertThat(pruefer.getValidator().validate(new BenachrichtigungErledigtRequest(List.of(eintrag.id()))))
                    .as("„Erledigt“ nimmt den Schlüssel an").isEmpty();
        }
    }

    @Test
    void nurSichtbareNichtAusgeblendeteNeuesteZuerst() {
        beleg(LieferantDokumentTyp.RECHNUNG, "RE-alt", SEIT.minusDays(1));
        beleg(LieferantDokumentTyp.RECHNUNG, " ", SEIT);
        beleg(LieferantDokumentTyp.GUTSCHRIFT, "GU-1", SEIT.minusHours(1));
        beleg(LieferantDokumentTyp.RECHNUNG, "RE-in-Ordnung", null);
        beleg(LieferantDokumentTyp.LIEFERSCHEIN, "LS-1", SEIT);
        beleg(LieferantDokumentTyp.RECHNUNG, "RE-weg", SEIT).getDokument().setAusgeblendet(true);
        em.flush();

        assertThat(eintraege()).extracting(BenachrichtigungEintragDto::title).containsExactly(
                "Muster Stahl GmbH – scan.pdf", "Muster Stahl GmbH – GU-1", "Muster Stahl GmbH – RE-alt");

        darf(LieferantDokumentTyp.GUTSCHRIFT);
        assertThat(eintraege()).extracting(BenachrichtigungEintragDto::title)
                .containsExactly("Muster Stahl GmbH – GU-1");
    }

    @Test
    void hoechstens100AberAlleGezaehlt() {
        IntStream.range(0, 103).forEach(i -> beleg(LieferantDokumentTyp.RECHNUNG, "RE-" + i, SEIT.plusMinutes(i)));
        var ergebnis = quelle.rechnungen(auth);
        assertThat(ergebnis.eintraege()).hasSize(100);
        assertThat(ergebnis.nichtGeladen()).isEqualTo(3);
    }
}
