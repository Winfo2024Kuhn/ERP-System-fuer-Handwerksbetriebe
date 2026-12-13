package org.example.kalkulationsprogramm.service.einordnung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.service.SpamFilterService;
import org.example.kalkulationsprogramm.service.SpamFilterService.Bewertung;
import org.example.kalkulationsprogramm.service.SpamFilterService.Ergebnis;
import org.example.kalkulationsprogramm.service.SpamFilterService.Grund;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Gleiche Erkennung wie vorher: Jedes Ergebnis des bisherigen Spam-Filters wird genau in die
 * Kategorie übersetzt, in der die Mail früher gelandet wäre ({@code isSpam} → SPAM,
 * {@code isNewsletter} → NEWSLETTER, sonst Posteingang), mit lesbaren Beleg-Kürzeln.
 */
@ExtendWith(MockitoExtension.class)
class UebergangsPrueferTest {

    @Mock private SpamFilterService spamFilterService;

    static Stream<Arguments> faelle() {
        return Stream.of(
                Arguments.of(new Bewertung(Ergebnis.SPAM, Grund.PUNKTE, 92), EinordnungKategorie.SPAM, "PUNKTE_92"),
                Arguments.of(new Bewertung(Ergebnis.KEIN_SPAM, Grund.PUNKTE, 40), EinordnungKategorie.POSTEINGANG,
                        "PUNKTE_40"),
                Arguments.of(new Bewertung(Ergebnis.NEWSLETTER, Grund.ABMELDE_KOPF, 12),
                        EinordnungKategorie.NEWSLETTER, "ABMELDE_KOPF,PUNKTE_12"),
                Arguments.of(new Bewertung(Ergebnis.NEWSLETTER, Grund.NEWSLETTER_MERKMAL, 0),
                        EinordnungKategorie.NEWSLETTER, "NEWSLETTER_MERKMAL,PUNKTE_0"),
                Arguments.of(new Bewertung(Ergebnis.KEIN_SPAM, Grund.ZUGEORDNET, null),
                        EinordnungKategorie.POSTEINGANG, "ZUGEORDNET"),
                Arguments.of(new Bewertung(Ergebnis.KEIN_SPAM, Grund.LIEFERANT, null),
                        EinordnungKategorie.POSTEINGANG, "LIEFERANT"),
                Arguments.of(new Bewertung(Ergebnis.KEIN_SPAM, Grund.KUNDE, null), EinordnungKategorie.POSTEINGANG,
                        "KUNDE"),
                Arguments.of(new Bewertung(Ergebnis.KEIN_SPAM, Grund.AUSGEHEND, null),
                        EinordnungKategorie.POSTEINGANG, "AUSGEHEND"));
    }

    @ParameterizedTest(name = "{0} → {1}")
    @MethodSource("faelle")
    void uebersetztDieBewertungInKategorieUndBelege(Bewertung bewertung, EinordnungKategorie kategorie,
            String belege) {
        Email email = new Email();
        given(spamFilterService.bewerte(email, true)).willReturn(bewertung);

        UebergangsPruefer.Ergebnis ergebnis = new UebergangsPruefer(spamFilterService).pruefe(email, true);

        assertThat(ergebnis.kategorie()).isEqualTo(kategorie);
        assertThat(ergebnis.belege()).isEqualTo(belege);
    }
}
