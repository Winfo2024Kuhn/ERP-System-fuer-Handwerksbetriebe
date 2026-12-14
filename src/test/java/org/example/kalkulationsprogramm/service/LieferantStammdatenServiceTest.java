package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.LieferantRolle;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.dto.Lieferant.LieferantCreateRequestDto;
import org.example.kalkulationsprogramm.dto.Lieferant.LieferantUpdateRequestDto;
import org.example.kalkulationsprogramm.event.EmailAddressChangedEvent;
import org.example.kalkulationsprogramm.repository.KostenstelleRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class LieferantStammdatenServiceTest {

    @Mock
    LieferantenRepository lieferantenRepository;
    @Mock
    KostenstelleRepository kostenstelleRepository;
    @Mock
    LieferantEmailResolver emailResolver;
    @Mock
    ApplicationEventPublisher eventPublisher;
    @InjectMocks
    LieferantStammdatenService service;

    @Test
    void anlegenBereinigtEingabenUndMeldetNeueAdressen() {
        when(lieferantenRepository.findByLieferantennameIgnoreCase("Muster GmbH")).thenReturn(Optional.empty());
        when(lieferantenRepository.save(any())).thenAnswer(a -> {
            Lieferanten l = a.getArgument(0);
            l.setId(9L);
            return l;
        });
        var request = new LieferantCreateRequestDto();
        request.setLieferantenname("  Muster GmbH ");
        request.setAliasName("   ");
        request.setOrt(" Würzburg ");
        request.setRollen(Set.of(LieferantRolle.values()[0]));
        request.setIstAktiv(null);
        request.setStartZusammenarbeit(LocalDate.of(2026, 1, 1));
        request.setKundenEmails(List.of(" Info@Example.com", "info@example.com", " "));
        request.setVorauskasse(null);

        var lieferant = service.anlegen(request);

        assertThat(lieferant.getLieferantenname()).isEqualTo("Muster GmbH");
        assertThat(lieferant.getAliasName()).isNull();
        assertThat(lieferant.getOrt()).isEqualTo("Würzburg");
        assertThat(lieferant.getIstAktiv()).isTrue();
        assertThat(lieferant.getStartZusammenarbeit()).isNotNull();
        assertThat(lieferant.getKundenEmails()).containsExactly("info@example.com");
        assertThat(lieferant.getVorauskasse()).isFalse();
        assertThat(lieferant.getStandardKostenstelle()).isNull();
        var event = ArgumentCaptor.forClass(EmailAddressChangedEvent.class);
        verify(emailResolver).neuLadenNachCommit();
        verify(eventPublisher).publishEvent(event.capture());
        assertThat(event.getValue().isNewEntity()).isTrue();
        assertThat(event.getValue().getEntityId()).isEqualTo(9L);
    }

    @Test
    void anlegenMitVergebenemNamenIst409() {
        when(lieferantenRepository.findByLieferantennameIgnoreCase("Muster GmbH"))
                .thenReturn(Optional.of(new Lieferanten()));
        var request = new LieferantCreateRequestDto();
        request.setLieferantenname("Muster GmbH");

        assertThatThrownBy(() -> service.anlegen(request))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(409));
        verify(lieferantenRepository, never()).save(any());
    }

    @Test
    void aktualisierenMitGleichemNamenPrueftNichtAufDoppelUndSetztKostenstelle() {
        var lieferant = lieferant("Muster GmbH");
        var kostenstelle = new Kostenstelle();
        when(kostenstelleRepository.findById(3L)).thenReturn(Optional.of(kostenstelle));
        var request = new LieferantUpdateRequestDto();
        request.setLieferantenname("MUSTER GMBH");
        request.setStandardKostenstelleId(3L);
        request.setVorauskasse(true);

        service.aktualisiere(lieferant, request);

        verify(lieferantenRepository, never()).findByLieferantennameIgnoreCase(any());
        assertThat(lieferant.getLieferantenname()).isEqualTo("MUSTER GMBH");
        assertThat(lieferant.getStandardKostenstelle()).isSameAs(kostenstelle);
        assertThat(lieferant.getVorauskasse()).isTrue();
        verify(lieferantenRepository).save(lieferant);
    }

    @Test
    void aktualisierenMitUnbekannterKostenstelleIst400() {
        when(kostenstelleRepository.findById(Long.MAX_VALUE)).thenReturn(Optional.empty());
        var request = new LieferantUpdateRequestDto();
        request.setLieferantenname("Muster GmbH");
        request.setStandardKostenstelleId(Long.MAX_VALUE);

        assertThatThrownBy(() -> service.aktualisiere(lieferant("Muster GmbH"), request))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(400));
    }

    @Test
    void aktualisierenAufFremdenNamenIst409() {
        when(lieferantenRepository.findByLieferantennameIgnoreCase("Andere AG"))
                .thenReturn(Optional.of(new Lieferanten()));
        var request = new LieferantUpdateRequestDto();
        request.setLieferantenname("Andere AG");

        assertThatThrownBy(() -> service.aktualisiere(lieferant("Muster GmbH"), request))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void emailHinzufuegenNormalisiertUndErkenntVorhandene() {
        var lieferant = lieferant("Muster GmbH");
        lieferant.setKundenEmails(null);

        assertThat(service.fuegeEmailHinzu(lieferant, " Max.Mustermann@Example.COM ")).isTrue();
        assertThat(lieferant.getKundenEmails()).containsExactly("max.mustermann@example.com");
        assertThat(service.fuegeEmailHinzu(lieferant, "max.mustermann@example.com")).isFalse();
        verify(lieferantenRepository).save(lieferant);
    }

    @Test
    void fehlerBeimMeldenKipptDasSpeichernNicht() {
        var lieferant = lieferant("Muster GmbH");
        lieferant.setKundenEmails(new ArrayList<>());
        doThrow(new IllegalStateException("weg")).when(emailResolver).neuLadenNachCommit();

        assertThat(service.fuegeEmailHinzu(lieferant, "info@example.com")).isTrue();
        verify(eventPublisher, never()).publishEvent(any());
    }

    private static Lieferanten lieferant(String name) {
        var l = new Lieferanten();
        l.setId(5L);
        l.setLieferantenname(name);
        return l;
    }
}
