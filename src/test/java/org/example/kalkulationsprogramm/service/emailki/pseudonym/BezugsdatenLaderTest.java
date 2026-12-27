package org.example.kalkulationsprogramm.service.emailki.pseudonym;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.Anrede;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.KundeAnsprechpartner;
import org.example.kalkulationsprogramm.domain.LieferantAnsprechpartner;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.dto.Email.EmailKiBezug;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.KundeAnsprechpartnerRepository;
import org.example.kalkulationsprogramm.repository.KundeRepository;
import org.example.kalkulationsprogramm.repository.LieferantAnsprechpartnerRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BezugsdatenLaderTest {

    @Mock ProjektRepository projekte;
    @Mock AnfrageRepository anfragen;
    @Mock KundeRepository kunden;
    @Mock KundeAnsprechpartnerRepository kundenAnsprechpartner;
    @Mock LieferantenRepository lieferanten;
    @Mock LieferantAnsprechpartnerRepository ansprechpartner;
    @Mock MitarbeiterRepository mitarbeiter;
    @InjectMocks BezugsdatenLader lader;

    private static Kunde kunde() {
        Kunde k = new Kunde();
        k.setId(9L);
        k.setName("Testkunde");
        k.setAnrede(Anrede.FRAU);
        k.setStrasse("Fantasieweg 7");
        k.setPlz("98765");
        k.setOrt("Erfundingen");
        k.setTelefon("0999 1234567");
        k.setKundennummer("K-4711");
        k.setKundenEmails(List.of("holzwurm77@example.org"));
        return k;
    }

    private static KundeAnsprechpartner person(String vorname, String nachname) {
        KundeAnsprechpartner a = new KundeAnsprechpartner();
        a.setAnrede(Anrede.FRAU);
        a.setVorname(vorname);
        a.setNachname(nachname);
        return a;
    }

    private static List<String> werte(Angabensammler s) {
        return s.angaben().stream().map(Angabe::echt).toList();
    }

    @Test
    @DisplayName("Projekt bringt seinen Kunden mit, dazu Adressen und Mitarbeiternamen")
    void projekt() {
        Projekt p = new Projekt();
        p.setBauvorhaben("Balkon am Fantasieweg");
        p.setAuftragsnummer("2026/10/00077");
        p.setKundenId(kunde());
        // Umgezogener Alteintrag: ganzer Name im Nachnamen
        when(kundenAnsprechpartner.findeFuerKunden(eq(Set.of(9L)), any())).thenReturn(List.of(person(null, "Karla Testkunde")));
        when(projekte.findById(1L)).thenReturn(Optional.of(p));
        when(mitarbeiter.findeNamen()).thenReturn(List.<Object[]>of(new Object[] {"Torsten", "Testmeister"}));

        Angabensammler s = lader.lade(new EmailKiBezug(1L, null, null, null, List.of("Silvia Testhuber <silvia@example.org>")));

        assertThat(werte(s)).contains("Balkon am Fantasieweg", "2026/10/00077", "Testkunde", "Karla", "Fantasieweg 7", "98765", "Erfundingen",
                "0999 1234567", "K-4711", "holzwurm77@example.org", "Torsten", "Testmeister", "Silvia", "Testhuber", "silvia@example.org");
        verify(kunden, never()).findAll();
        assertThat(Pseudonyme.fuer(s, List.of("Karla"), List.of()).maskiere("Karla")).isEqualTo("Erika");
    }

    @Test
    @DisplayName("Anfrage und Lieferant mit Ansprechpartnern")
    void anfrageUndLieferant() {
        Anfrage a = new Anfrage();
        a.setAnfragenummer("AN-2026-004");
        a.setProjektOrt("Baustellingen");
        Lieferanten l = new Lieferanten();
        l.setId(3L);
        l.setLieferantenname("Teststahl GmbH");
        LieferantAnsprechpartner partner = new LieferantAnsprechpartner();
        partner.setNachname("Verkaufmann");
        when(anfragen.findById(2L)).thenReturn(Optional.of(a));
        when(lieferanten.findById(3L)).thenReturn(Optional.of(l));
        partner.setLieferant(l);
        when(ansprechpartner.findeFuerLieferanten(List.of(3L))).thenReturn(List.of(partner));

        assertThat(werte(lader.lade(new EmailKiBezug(null, 2L, null, 3L, List.of()))))
                .contains("AN-2026-004", "Baustellingen", "Teststahl", "Verkaufmann");
    }

    @Test
    @DisplayName("F3: Lieferanten zu Empfänger-Adressen, alles in je einer Abfrage")
    void lieferantZurAdresse() {
        Lieferanten eins = new Lieferanten();
        eins.setId(3L);
        eins.setLieferantenname("Teststahl GmbH");
        Lieferanten zwei = new Lieferanten();
        zwei.setId(4L);
        zwei.setLieferantenname("Testglas GmbH");
        LieferantAnsprechpartner partner = new LieferantAnsprechpartner();
        partner.setLieferant(zwei);
        partner.setNachname("Verkaufmann");
        when(lieferanten.findeZuAdressen(List.of("a@stahl.example", "b@glas.example"))).thenReturn(List.of(eins, zwei));
        when(lieferanten.findeEmailsFuerLieferanten(List.of(3L, 4L))).thenReturn(List.<Object[]>of(new Object[] {3L, "zentrale@stahl.example"}));
        when(ansprechpartner.findeFuerLieferanten(List.of(3L, 4L))).thenReturn(List.of(partner));

        assertThat(werte(lader.lade(new EmailKiBezug(null, null, null, null, List.of("A@stahl.example", "Chef <b@glas.example>", "a@stahl.example")))))
                .contains("Teststahl", "Testglas", "Verkaufmann", "zentrale@stahl.example");
        verify(ansprechpartner, never()).findeFuerLieferant(any(), any());
    }

    @Test
    @DisplayName("Alle Ansprechpartner des Kunden zählen mit: Name, Telefon, Handy, E-Mail")
    void ansprechpartnerDesKunden() {
        KundeAnsprechpartner bauleiterin = person("Karla", "Testleiterin");
        bauleiterin.setTelefon("0999 7654321");
        bauleiterin.setMobiltelefon("0171 7654321");
        bauleiterin.setEmail("karla@example.org");
        when(kunden.findById(9L)).thenReturn(Optional.of(kunde()));
        when(kundenAnsprechpartner.findeFuerKunden(eq(Set.of(9L)), any()))
                .thenReturn(List.of(bauleiterin, person("Petra", "Testbuch")));

        assertThat(werte(lader.lade(new EmailKiBezug(null, null, 9L, null, List.of()))))
                .contains("Karla", "Testleiterin", "0999 7654321", "0171 7654321", "karla@example.org", "Petra", "Testbuch");
    }

    @Test
    @DisplayName("Unbekannte IDs werden still übergangen; der Kunde zur Empfänger-Adresse zählt mit")
    void unbekannt() {
        when(kunden.findById(9L)).thenReturn(Optional.empty());
        when(kunden.findeZuAdressen(List.of("holzwurm77@example.org"))).thenReturn(List.of(kunde()));
        assertThat(werte(lader.lade(new EmailKiBezug(null, null, 9L, null, List.of("holzwurm77@example.org"))))).contains("Testkunde");
    }
}
