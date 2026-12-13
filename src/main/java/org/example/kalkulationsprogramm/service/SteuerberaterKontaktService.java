package org.example.kalkulationsprogramm.service;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Anrede;
import org.example.kalkulationsprogramm.domain.SteuerberaterAnsprechpartner;
import org.example.kalkulationsprogramm.domain.SteuerberaterKontakt;
import org.example.kalkulationsprogramm.dto.SteuerberaterAnsprechpartnerDto;
import org.example.kalkulationsprogramm.dto.SteuerberaterKontaktDto;
import org.example.kalkulationsprogramm.event.EmailAddressChangedEvent;
import org.example.kalkulationsprogramm.repository.SteuerberaterKontaktRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SteuerberaterKontaktService {

    private final SteuerberaterKontaktRepository repository;
    private final ApplicationEventPublisher ereignisse;

    @Transactional(readOnly = true)
    public List<SteuerberaterKontaktDto> findAll() {
        return repository.findByAktivTrue()
                .stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public SteuerberaterKontaktDto findById(Long id) {
        return repository.findById(id)
                .map(this::toDto)
                .orElse(null);
    }

    /**
     * Legt den Steuerberater an oder ändert ihn. Hinzugekommene Adressen (Haupt-, weitere und
     * Ansprechpartner-Adressen) werden nach dem Commit gemeldet: Automatischer Spam von dort kommt
     * zurück in den Posteingang.
     */
    @Transactional
    public SteuerberaterKontaktDto speichern(SteuerberaterKontaktDto dto) {
        SteuerberaterKontakt sk;
        if (dto.getId() != null) {
            sk = repository.findById(dto.getId())
                    .orElseThrow(() -> new IllegalArgumentException("Steuerberater nicht gefunden: " + dto.getId()));
        } else {
            sk = new SteuerberaterKontakt();
        }
        List<String> vorher = adressen(sk);

        sk.setName(dto.getName());
        sk.setEmail(dto.getEmail());
        sk.setTelefon(dto.getTelefon());
        sk.setAnsprechpartner(dto.getAnsprechpartner());
        sk.setAutoProcessEmails(dto.getAutoProcessEmails() != null ? dto.getAutoProcessEmails() : true);
        sk.setAktiv(dto.getAktiv() != null ? dto.getAktiv() : true);
        sk.setNotizen(dto.getNotizen());
        sk.setGueltigAb(dto.getGueltigAb());
        sk.setGueltigBis(dto.getGueltigBis());
        if (dto.getWeitereEmails() != null) {
            sk.setWeitereEmails(new java.util.HashSet<>(dto.getWeitereEmails()));
        } else {
            sk.getWeitereEmails().clear();
        }

        mergeAnsprechpartner(sk, dto.getAnsprechpartnerListe());

        sk = repository.save(sk);
        meldeNeueAdressen(sk, vorher);
        return toDto(sk);
    }

    private void meldeNeueAdressen(SteuerberaterKontakt sk, List<String> vorher) {
        List<String> alle = adressen(sk);
        List<String> neu = EmailAddressChangedEvent.hinzugekommen(vorher, alle);
        if (!neu.isEmpty()) {
            ereignisse.publishEvent(EmailAddressChangedEvent.forAddressChange(
                    EmailAddressChangedEvent.EntityType.STEUERBERATER, sk.getId(), neu, alle));
        }
    }

    /** Haupt-, weitere und Ansprechpartner-Adressen. */
    private static List<String> adressen(SteuerberaterKontakt sk) {
        List<String> adressen = new java.util.ArrayList<>();
        adressen.add(sk.getEmail());
        adressen.addAll(sk.getWeitereEmails());
        sk.getAnsprechpartnerListe().forEach(ap -> adressen.add(ap.getEmail()));
        return List.copyOf(EmailAddressChangedEvent.normalisiert(adressen));
    }

    /**
     * Merge der Ansprechpartner-Liste vom DTO in die persistente Entity-Liste.
     * In-Place-Update statt Liste neu setzen, damit orphanRemoval und Cascade
     * sauber funktionieren.
     *
     * <p>Wenn die eingehende Liste mehrere oder keinen "Lohn-Ansprechpartner"
     * markiert, wird genau einer erzwungen (erster mit Flag, sonst der erste
     * Eintrag insgesamt) – damit das Stunden-Modal später deterministisch
     * einen Default-Empfänger findet.
     */
    private void mergeAnsprechpartner(SteuerberaterKontakt sk, List<SteuerberaterAnsprechpartnerDto> incoming) {
        List<SteuerberaterAnsprechpartner> bestehend = sk.getAnsprechpartnerListe();
        if (incoming == null || incoming.isEmpty()) {
            bestehend.clear();
            return;
        }

        Map<Long, SteuerberaterAnsprechpartner> byId = new HashMap<>();
        for (SteuerberaterAnsprechpartner ap : bestehend) {
            if (ap.getId() != null) byId.put(ap.getId(), ap);
        }

        // Index des ersten markierten Lohn-Ansprechpartners; -1 wenn keiner markiert.
        int lohnIndex = -1;
        for (int i = 0; i < incoming.size(); i++) {
            if (Boolean.TRUE.equals(incoming.get(i).getIstLohnAnsprechpartner())) {
                lohnIndex = i;
                break;
            }
        }
        // Fallback: keiner markiert → ersten als Default setzen.
        if (lohnIndex == -1) {
            lohnIndex = 0;
        }

        List<SteuerberaterAnsprechpartner> nachher = new java.util.ArrayList<>();
        for (int i = 0; i < incoming.size(); i++) {
            SteuerberaterAnsprechpartnerDto in = incoming.get(i);
            SteuerberaterAnsprechpartner ap = (in.getId() != null) ? byId.get(in.getId()) : null;
            if (ap == null) {
                ap = new SteuerberaterAnsprechpartner();
                ap.setSteuerberater(sk);
            }
            ap.setAnrede(Anrede.fromString(in.getAnrede()));
            ap.setVorname(in.getVorname());
            ap.setNachname(in.getNachname());
            ap.setEmail(in.getEmail());
            ap.setTelefon(in.getTelefon());
            ap.setIstLohnAnsprechpartner(i == lohnIndex);
            ap.setNotizen(in.getNotizen());
            nachher.add(ap);
        }

        bestehend.clear();
        bestehend.addAll(nachher);
    }

    @Transactional
    public void loeschen(Long id) {
        repository.findById(id).ifPresent(sk -> {
            sk.setAktiv(false);
            repository.save(sk);
        });
    }

    private SteuerberaterKontaktDto toDto(SteuerberaterKontakt sk) {
        SteuerberaterKontaktDto dto = new SteuerberaterKontaktDto();
        dto.setId(sk.getId());
        dto.setName(sk.getName());
        dto.setEmail(sk.getEmail());
        dto.setTelefon(sk.getTelefon());
        dto.setAnsprechpartner(sk.getAnsprechpartner());
        dto.setAutoProcessEmails(sk.getAutoProcessEmails());
        dto.setAktiv(sk.getAktiv());
        dto.setNotizen(sk.getNotizen());
        dto.setGueltigAb(sk.getGueltigAb());
        dto.setGueltigBis(sk.getGueltigBis());
        dto.setWeitereEmails(new java.util.ArrayList<>(sk.getWeitereEmails()));
        dto.setAnsprechpartnerListe(sk.getAnsprechpartnerListe().stream()
                .map(this::toAnsprechpartnerDto)
                .collect(Collectors.toList()));
        return dto;
    }

    private SteuerberaterAnsprechpartnerDto toAnsprechpartnerDto(SteuerberaterAnsprechpartner ap) {
        SteuerberaterAnsprechpartnerDto dto = new SteuerberaterAnsprechpartnerDto();
        dto.setId(ap.getId());
        dto.setAnrede(ap.getAnrede() != null ? ap.getAnrede().name() : null);
        dto.setVorname(ap.getVorname());
        dto.setNachname(ap.getNachname());
        dto.setEmail(ap.getEmail());
        dto.setTelefon(ap.getTelefon());
        dto.setIstLohnAnsprechpartner(ap.getIstLohnAnsprechpartner());
        dto.setNotizen(ap.getNotizen());
        return dto;
    }
}
