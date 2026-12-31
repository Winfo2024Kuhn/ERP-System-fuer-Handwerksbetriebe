package org.example.kalkulationsprogramm.service.benachrichtigung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungErledigtRequest;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisPruefbedarf;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisPruefbedarf.Offen;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.Authentication;

import jakarta.validation.Validation;

class ZeugnisBenachrichtigungenTest {

    private final ZeugnisPruefbedarf pruefbedarf = mock(ZeugnisPruefbedarf.class);
    private final LieferantDokumentZugriffService zugriff = mock(LieferantDokumentZugriffService.class);
    private final ZeugnisBenachrichtigungen quelle = new ZeugnisBenachrichtigungen(pruefbedarf, zugriff);

    @Test
    void nurMitRechtAufWerkstoffzeugnisse() {
        Authentication auth = mock(Authentication.class);
        when(zugriff.sichtbareTypen(null, auth)).thenReturn(Optional.empty());
        assertThat(quelle.darfSehen(auth)).isFalse();
        when(zugriff.sichtbareTypen(null, auth)).thenReturn(Optional.of(Set.of(LieferantDokumentTyp.RECHNUNG)));
        assertThat(quelle.darfSehen(auth)).isFalse();
        when(zugriff.sichtbareTypen(null, auth))
                .thenReturn(Optional.of(EnumSet.of(LieferantDokumentTyp.WERKSTOFFZEUGNIS)));
        assertThat(quelle.darfSehen(auth)).isTrue();
    }

    @Test
    void eintragOeffnetDasDokumentBeimLieferanten() {
        var offen = new Offen(42L, 5, 7L, "Muster Stahl GmbH", "WZ-1", "Bitte prüf die Aufteilung.",
                LocalDateTime.of(2026, 12, 31, 9, 0));
        when(pruefbedarf.offene(anyInt())).thenReturn(new PageImpl<>(List.of(offen), PageRequest.of(0, 1), 130));

        var ergebnis = quelle.zeugnisse();

        assertThat(ergebnis.typ()).isEqualTo("WERKSTOFFZEUGNISSE_PRUEFEN");
        assertThat(ergebnis.label()).isEqualTo("Werkstoffzeugnisse prüfen");
        assertThat(ergebnis.nichtGeladen()).isEqualTo(129);
        // Mit Version: Ein neuer Fehlschlag meldet sich auch nach „Erledigt“ wieder.
        assertThat(ergebnis.schluessel().apply(offen)).isEqualTo("WERKSTOFFZEUGNIS_PRUEFEN:42-5");
        try (var pruefer = Validation.buildDefaultValidatorFactory()) {
            assertThat(pruefer.getValidator().validate(new BenachrichtigungErledigtRequest(
                    List.of(ergebnis.schluessel().apply(offen))))).as("„Erledigt“ nimmt den Schlüssel an").isEmpty();
        }
        var eintrag = ergebnis.anzeige().apply(offen);
        assertThat(eintrag.id()).isEqualTo("WERKSTOFFZEUGNIS_PRUEFEN:42-5");
        assertThat(eintrag.type()).isEqualTo("WERKSTOFFZEUGNIS_PRUEFEN");
        assertThat(eintrag.title()).isEqualTo("Muster Stahl GmbH – WZ-1");
        assertThat(eintrag.subtitle()).isEqualTo("Bitte prüf die Aufteilung.");
        assertThat(eintrag.timestamp()).startsWith("2026-12-31T09:00");
        assertThat(eintrag.link()).isEqualTo("/lieferanten?lieferantId=7&tab=dokumente&dokument=42");
        assertThat(BenachrichtigungService.KATEGORIEN).contains(ergebnis.typ());
    }

    @Test
    void ohneNummerUndDateinameNurDerLieferant() {
        var offen = new Offen(42L, 5, 7L, "Muster Stahl GmbH", null, "Satz", null);
        when(pruefbedarf.offene(anyInt())).thenReturn(new PageImpl<>(List.of(offen)));
        var eintrag = quelle.zeugnisse().anzeige().apply(offen);
        assertThat(eintrag.title()).isEqualTo("Muster Stahl GmbH");
        assertThat(eintrag.timestamp()).isEmpty();
    }
}
