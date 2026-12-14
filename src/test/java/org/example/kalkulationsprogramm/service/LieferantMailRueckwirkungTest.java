package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailAttachment;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.service.LieferantEmailResolver.Reichweite;
import org.example.kalkulationsprogramm.service.LieferantMailRueckwirkung.Budget;
import org.example.kalkulationsprogramm.service.LieferantMailRueckwirkung.Lauf;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Rückwirkendes Zuordnen und Einlesen, mit Budget und Fortschritt. Alle Daten sind Dummy-Daten. */
@ExtendWith(MockitoExtension.class)
class LieferantMailRueckwirkungTest {

    @Mock EmailRepository emailRepository;
    @Mock EmailAttachmentProcessingService anhaenge;
    @Mock LieferantEmailResolver resolver;
    LieferantMailRueckwirkung rueckwirkung;
    Lieferanten lieferant;

    @BeforeEach
    void setUp() {
        rueckwirkung = new LieferantMailRueckwirkung(emailRepository, anhaenge, resolver);
        lieferant = new Lieferanten();
        lieferant.setId(1L);
    }

    private static Email mail(long id, String... anhaenge) {
        Email e = new Email();
        e.setId(id);
        for (String name : anhaenge) {
            EmailAttachment a = new EmailAttachment();
            a.setOriginalFilename(name);
            a.setAiProcessed(false);
            e.addAttachment(a);
        }
        return e;
    }

    @Test
    @DisplayName("Nur zuordnen (Nachlauf): gezieltes UPDATE, kein Einlesen, kein Budget")
    void nurZuordnen() {
        when(resolver.reichweite("max@musterstahl-handel.example", 1L)).thenReturn(Reichweite.DOMAIN);
        when(emailRepository.findUnassignedByDomain("musterstahl-handel.example"))
                .thenReturn(List.of(mail(5L), mail(6L)));
        when(emailRepository.ordneLieferantZuWennFrei(5L, lieferant)).thenReturn(1);
        when(emailRepository.ordneLieferantZuWennFrei(6L, lieferant)).thenReturn(0);
        when(emailRepository.findInquiriesByDomain("musterstahl-handel.example")).thenReturn(List.of());

        Lauf lauf = rueckwirkung.ordneAdresseZu(lieferant, "max@musterstahl-handel.example", false);

        assertThat(lauf.zugeordnet()).isEqualTo(1);
        verifyNoInteractions(anhaenge);
    }

    @Test
    @DisplayName("Mehrdeutige Adresse: nichts abgefragt")
    void keineReichweite() {
        when(resolver.reichweite("max@musterstahl-handel.example", 1L)).thenReturn(Reichweite.KEINE);

        assertThat(rueckwirkung.ordneAdresseZu(lieferant, "max@musterstahl-handel.example", true))
                .isEqualTo(Lauf.LEER);
        verifyNoInteractions(emailRepository, anhaenge);
    }

    @Test
    @DisplayName("Offene Anhänge: nach Mail-ID, ab dem Fortschritt; Budget nur für Mails mit offenem PDF/XML")
    void offeneAnhaengeMitFortschritt() {
        Email schonVersucht = mail(2L, "alt.pdf");
        Email ohneAnhang = mail(3L);
        Email bild = mail(4L, "foto.jpg");
        Email xml = mail(9L, "xrechnung.xml");
        Email pdf = mail(5L, "Rechnung.pdf");
        when(emailRepository.findByLieferantIdWithAttachments(1L))
                .thenReturn(List.of(xml, pdf, bild, ohneAnhang, schonVersucht));
        int[] budgetFragen = { 0 };
        Budget budget = () -> ++budgetFragen[0] > 0;
        List<Long> versucht = new ArrayList<>();

        Lauf lauf = rueckwirkung.liesOffeneAnhaengeEin(1L, budget, 2L, versucht::add);

        assertThat(lauf.budgetErschoepft()).isFalse();
        assertThat(budgetFragen[0]).isEqualTo(2);
        assertThat(versucht).containsExactly(5L, 9L);
        verify(anhaenge, never()).processLieferantAttachments(schonVersucht);
        verify(anhaenge).processLieferantAttachments(pdf);
        verify(anhaenge).processLieferantAttachments(xml);
    }

    @Test
    @DisplayName("Offene Anhänge ohne Budget: nichts eingelesen, nichts als versucht gemerkt, Lauf meldet die Grenze")
    void offeneAnhaengeOhneBudget() {
        when(emailRepository.findByLieferantIdWithAttachments(1L)).thenReturn(List.of(mail(2L, "Rechnung.pdf")));
        List<Long> versucht = new ArrayList<>();

        Lauf lauf = rueckwirkung.liesOffeneAnhaengeEin(1L, () -> false, 0L, versucht::add);

        assertThat(lauf.budgetErschoepft()).isTrue();
        assertThat(versucht).isEmpty();
        verify(anhaenge, never()).processLieferantAttachments(any());
    }
}
