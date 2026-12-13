package org.example.kalkulationsprogramm.service.einordnung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.service.SpamFilterService;
import org.example.kalkulationsprogramm.service.SpamFilterService.Bewertung;
import org.example.kalkulationsprogramm.service.SpamFilterService.Ergebnis;
import org.example.kalkulationsprogramm.service.SpamFilterService.Grund;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Der Prüfer setzt Regel-Bewertung, Hinweise aus dem Import und den Absendernamen der Mail zusammen
 * und lässt die {@link SpamEntscheidung} entscheiden. Nur Dummy-Daten.
 */
@ExtendWith(MockitoExtension.class)
class SpamPrueferTest {

    private static final LocalDateTime JETZT = LocalDateTime.of(2026, 12, 13, 10, 0);

    @Mock private SpamFilterService spamFilterService;

    private SpamPruefer pruefer() {
        return new SpamPruefer(spamFilterService);
    }

    private Email mail(String name, String adresse) {
        Email email = new Email();
        email.setFromAnzeigename(name);
        email.setFromAddress(adresse);
        return email;
    }

    @Test
    void reichtAbmeldeKopfUndAnbieterHinweisDurch() {
        Email email = mail("Max Mustermann", "max@example.com");
        given(spamFilterService.bewerte(email, true)).willReturn(new Bewertung(Ergebnis.NEWSLETTER,
                Grund.ABMELDE_KOPF, 12));

        SpamEntscheidung.Ergebnis newsletter = pruefer()
                .pruefe(email, new ImportHinweise(true, false, true, false));
        SpamEntscheidung.Ergebnis anbieter = pruefer()
                .pruefe(email, new ImportHinweise(true, true, true, false));

        assertThat(newsletter.kategorie()).isEqualTo(EinordnungKategorie.NEWSLETTER);
        assertThat(newsletter.belege()).isEqualTo("ABMELDE_KOPF,PUNKTE_12");
        assertThat(anbieter.kategorie()).isEqualTo(EinordnungKategorie.SPAM);
        assertThat(anbieter.belege()).isEqualTo("ANBIETER_SPAM,PUNKTE_12");
    }

    @Test
    void gefaelschterNameGibtVerdacht() {
        Email email = mail("Sparkasse", "info@xyz-shop.example");
        given(spamFilterService.bewerte(email, false)).willReturn(new Bewertung(Ergebnis.KEIN_SPAM, Grund.PUNKTE, 10));

        SpamEntscheidung.Ergebnis e = pruefer().pruefe(email, ImportHinweise.KEINE);

        assertThat(e.kategorie()).isEqualTo(EinordnungKategorie.POSTEINGANG);
        assertThat(e.verdacht()).isTrue();
        assertThat(e.belege()).isEqualTo("VERDACHT_ABSENDERNAME,PUNKTE_10");
    }

    @Test
    void ohneHinweiseWieImNachlauf() {
        Email email = mail(null, "max@example.com");
        given(spamFilterService.bewerte(email, false)).willReturn(new Bewertung(Ergebnis.KEIN_SPAM, Grund.PUNKTE, 3));

        SpamEntscheidung.Ergebnis e = pruefer().pruefe(email, null);

        assertThat(e).isEqualTo(new SpamEntscheidung.Ergebnis(EinordnungKategorie.POSTEINGANG, false, "PUNKTE_3",
                false));
    }

    @Test
    void alteDatumszeileMitFrischerEmpfangszeitBehaeltDenVerdacht() {
        // Die Date-Kopfzeile setzt der Absender selbst – sie darf nicht vor dem Verdacht schützen.
        Email phishing = mail("Sparkasse", "info@xyz-shop.example");
        phishing.setSentAt(JETZT.minusDays(4));
        given(spamFilterService.bewerte(phishing, false))
                .willReturn(new Bewertung(Ergebnis.KEIN_SPAM, Grund.PUNKTE, 10));

        SpamEntscheidung.Ergebnis e = pruefer().pruefe(phishing, new ImportHinweise(false, false, true, false));

        assertThat(e.verdacht()).isTrue();
        assertThat(e.belege()).isEqualTo("VERDACHT_ABSENDERNAME,PUNKTE_10");
    }

    @Test
    void frischeDatumszeileMitAlterEmpfangszeitIstAltbestand() {
        Email alt = mail(null, "max@example.com");
        alt.setSentAt(JETZT);
        given(spamFilterService.bewerte(alt, false)).willReturn(new Bewertung(Ergebnis.KEIN_SPAM, Grund.PUNKTE, 60));

        SpamEntscheidung.Ergebnis e = pruefer().pruefe(alt, new ImportHinweise(false, false, true, true));

        assertThat(e).isEqualTo(new SpamEntscheidung.Ergebnis(EinordnungKategorie.POSTEINGANG, false,
                "ALTBESTAND,PUNKTE_60", false));
    }

    @Test
    void altbestandNurNachEmpfangszeitAelterAlsDreiTage() {
        Instant jetzt = Instant.parse("2026-12-13T09:00:00Z");
        assertThat(SpamPruefer.ALTBESTAND_AB_TAGEN).isEqualTo(3);
        assertThat(SpamPruefer.istAltbestand(jetzt.minus(Duration.ofDays(3)).minusSeconds(60), jetzt)).isTrue();
        assertThat(SpamPruefer.istAltbestand(jetzt.minus(Duration.ofDays(3)), jetzt)).isFalse();
        assertThat(SpamPruefer.istAltbestand(null, jetzt)).isFalse();
    }

    @Test
    void regelVersionIstZwei() {
        assertThat(SpamPruefer.REGEL_VERSION).isEqualTo(2);
    }
}
