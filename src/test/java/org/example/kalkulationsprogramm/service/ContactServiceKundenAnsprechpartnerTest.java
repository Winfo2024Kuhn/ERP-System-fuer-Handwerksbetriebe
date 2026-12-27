package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.util.List;

import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.dto.ContactDto;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.KundeRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.example.kalkulationsprogramm.repository.SteuerberaterKontaktRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Ansprechpartner der Kunden in den Empfänger-Vorschlägen; alles Übrige prüft {@link ContactServiceTest}. */
@ExtendWith(MockitoExtension.class)
class ContactServiceKundenAnsprechpartnerTest {

    @Mock KundeRepository kunden;
    @Mock LieferantenRepository lieferanten;
    @Mock ProjektRepository projekte;
    @Mock AnfrageRepository anfragen;
    @Mock SteuerberaterKontaktRepository steuerberater;
    @Mock MitarbeiterKontakte mitarbeiter;
    @Mock AnsprechpartnerKontakte ansprechpartner;
    @InjectMocks ContactService service;

    private static ContactDto person(String id, String email) {
        return ContactDto.builder().id(id).name("Musterbau GmbH").email(email).type("KUNDE").build();
    }

    @Test
    @DisplayName("Stehen direkt nach den Kunden-Adressen und vor Lieferanten; je Adresse nur ein Treffer")
    void nachKundenVorLieferanten() {
        Kunde kunde = new Kunde();
        kunde.setId(1L);
        kunde.setName("Musterbau GmbH");
        kunde.setKundenEmails(List.of("info@musterbau.example"));
        Lieferanten lieferant = new Lieferanten();
        lieferant.setId(5L);
        lieferant.setLieferantenname("Musterstahl GmbH");
        lieferant.setKundenEmails(List.of("info@musterstahl.example"));
        when(kunden.searchByNameOrAnsprechpartnerOrEmail("muster")).thenReturn(List.of(kunde));
        when(lieferanten.searchByNameOrEmail("muster")).thenReturn(List.of(lieferant));
        when(ansprechpartner.sucheBeiKunden("muster")).thenReturn(List.of(
                person("KUNDE_PERSON_12", "erika@musterbau.example"), person("KUNDE_PERSON_13", "info@musterbau.example")));

        assertThat(service.searchContacts("muster")).extracting(ContactDto::getId)
                .containsExactly("KUNDE_1", "KUNDE_PERSON_12", "LIEFERANT_5");
    }
}
