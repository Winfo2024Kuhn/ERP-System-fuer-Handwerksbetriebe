package org.example.kalkulationsprogramm.mapper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.AnfrageGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageResponseDto;
import org.example.kalkulationsprogramm.repository.AnfrageDokumentRepository;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentService;
import org.example.kalkulationsprogramm.service.steuer.Nettopreise;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Antwort-DTO einer Anfrage für Liste, Suche und Detail. Fragt je Anfrage die Anfragesnummer nach
 * (hochgeladene Dokumente, Ausgangsdokumente) – deshalb mappen Listen nur die angezeigte Seite.
 * Der einfache {@link AnfrageMapper} (ohne Datenbank, ohne Anfragesnummer) dient dem {@link ProjektMapper}.
 */
@Component
@RequiredArgsConstructor
public class AnfrageDtoMapper {

    private final AnfrageDokumentRepository anfrageDokumentRepository;
    private final AusgangsGeschaeftsDokumentService ausgangsGeschaeftsDokumentService;
    private final Nettopreise nettopreise;

    /** Antwort-DTO einer einzelnen Anfrage; für mehrere {@link #zuDtos} nehmen. */
    public AnfrageResponseDto zuDto(Anfrage anfrage) {
        return zuDtos(List.of(anfrage)).getFirst();
    }

    /** Antwort-DTOs in derselben Reihenfolge; die Nettobeträge werden gesammelt geladen. */
    public List<AnfrageResponseDto> zuDtos(List<Anfrage> anfragen) {
        List<AnfrageResponseDto> dtos = anfragen.stream().map(this::ohneNetto).toList();
        nettopreise.ergaenzeAnfragen(dtos);
        return dtos;
    }

    /**
     * Baut das Antwort-DTO. Die Anfragesnummer kommt aus dem Ausgangsdokument, sonst aus einem
     * hochgeladenen Anfrage-Dokument.
     */
    private AnfrageResponseDto ohneNetto(Anfrage a) {
        AnfrageResponseDto dto = new AnfrageResponseDto();
        dto.setId(a.getId());
        if (a.getKunde() != null) {
            dto.setKundenId(a.getKunde().getId());
            dto.setKundenName(a.getKunde().getName());
            dto.setKundennummer(a.getKunde().getKundennummer());
            dto.setKundenEmails(a.getKunde().getKundenEmails());
            // Merge Anfrage-spezifische E-Mails dazu
            if (a.getKundenEmails() != null && !a.getKundenEmails().isEmpty()) {
                Set<String> merged = new LinkedHashSet<>(
                        dto.getKundenEmails() != null ? dto.getKundenEmails() : Collections.emptyList());
                merged.addAll(a.getKundenEmails());
                dto.setKundenEmails(new ArrayList<>(merged));
            }
            // Expanded
            dto.setKundenStrasse(a.getKunde().getStrasse());
            dto.setKundenPlz(a.getKunde().getPlz());
            dto.setKundenOrt(a.getKunde().getOrt());
            dto.setKundenTelefon(a.getKunde().getTelefon());
            dto.setKundenMobiltelefon(a.getKunde().getMobiltelefon());
            dto.setKundenAnsprechpartner(a.getKunde().getAnsprechspartner());
            // Anrede als String-Name des Enum übertragen
            dto.setKundenAnrede(a.getKunde().getAnrede() != null ? a.getKunde().getAnrede().name() : null);
        }
        dto.setAnfragenummer(a.getAnfragenummer());
        dto.setBauvorhaben(a.getBauvorhaben());

        dto.setBetrag(a.getBetrag());
        dto.setEmailVersandDatum(a.getEmailVersandDatum());
        dto.setAnlegedatum(a.getAnlegedatum());
        dto.setBildUrl(a.getBildUrl());
        dto.setProjektStrasse(a.getProjektStrasse());
        dto.setProjektPlz(a.getProjektPlz());
        dto.setProjektOrt(a.getProjektOrt());
        dto.setKurzbeschreibung(a.getKurzbeschreibung());
        dto.setAbgeschlossen(a.isAbgeschlossen());
        dto.setCreatedAt(a.getCreatedAt());

        if (a.getProjekt() != null) {
            dto.setProjektId(a.getProjekt().getId());
        }
        anfrageDokumentRepository.findByAnfrageId(a.getId()).stream()
                .filter(AnfrageGeschaeftsdokument.class::isInstance)
                .map(AnfrageGeschaeftsdokument.class::cast)
                .filter(d -> d.getGeschaeftsdokumentart() != null
                        && d.getGeschaeftsdokumentart().toLowerCase().contains("anfrage"))
                .findFirst()
                .ifPresent(d -> dto.setAnfragesnummer(d.getDokumentid()));

        // Anfragesnummer aus AusgangsGeschaeftsDokument ableiten (hat Priorität)
        String anfragesnummerNeu = ausgangsGeschaeftsDokumentService.resolveAnfragesnummer(a.getId());
        if (anfragesnummerNeu != null) {
            dto.setAnfragesnummer(anfragesnummerNeu);
        }

        return dto;
    }
}
